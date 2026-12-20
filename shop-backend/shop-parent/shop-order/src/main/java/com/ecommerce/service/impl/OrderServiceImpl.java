package com.ecommerce.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.IdUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ecommerce.config.RabbitConfig;
import com.ecommerce.dto.CreateOrderDto;
import com.ecommerce.dto.CreateOrderItemDto;
import com.ecommerce.entity.Address;
import com.ecommerce.entity.Coupon;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderItem;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductStock;
import com.ecommerce.entity.UserCoupon;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.mapper.AddressMapper;
import com.ecommerce.mapper.CouponMapper;
import com.ecommerce.mapper.OrderItemMapper;
import com.ecommerce.mapper.OrderMapper;
import com.ecommerce.mapper.ProductMapper;
import com.ecommerce.mapper.ProductStockMapper;
import com.ecommerce.mapper.UserCouponMapper;
import com.ecommerce.mq.MqMessageSender;
import com.ecommerce.service.IOrderService;
import com.ecommerce.vo.OrderDetailVo;
import com.ecommerce.vo.OrderItemVo;
import com.ecommerce.vo.OrderListVo;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 订单服务实现
 *
 * <p>createOrder 只做轻活：从数据库取真实价格、校验地址归属、可选优惠券抵扣、
 * 落待处理订单、把「扣库存 + 超时监控」两条消息写入事务性发件箱后立即返回订单号。
 * 库存扣减完全交给 shop-product 消费端，请求线程不被重活拖住（削峰填谷）。</p>
 */
@Slf4j
@Service
public class OrderServiceImpl implements IOrderService {

    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final ProductMapper productMapper;
    private final ProductStockMapper stockMapper;
    private final AddressMapper addressMapper;
    private final CouponMapper couponMapper;
    private final UserCouponMapper userCouponMapper;
    private final MqMessageSender mqSender;
    private final ObjectMapper objectMapper;

    public OrderServiceImpl(OrderMapper orderMapper,
                            OrderItemMapper orderItemMapper,
                            ProductMapper productMapper,
                            ProductStockMapper stockMapper,
                            AddressMapper addressMapper,
                            CouponMapper couponMapper,
                            UserCouponMapper userCouponMapper,
                            MqMessageSender mqSender,
                            ObjectMapper objectMapper) {
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.productMapper = productMapper;
        this.stockMapper = stockMapper;
        this.addressMapper = addressMapper;
        this.couponMapper = couponMapper;
        this.userCouponMapper = userCouponMapper;
        this.mqSender = mqSender;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createOrder(Long uid, CreateOrderDto dto) {
        Date now = new Date();

        // ① 校验商品并算真实价（不信任前端传价）
        List<OrderItem> items = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (CreateOrderItemDto itemDto : dto.getItems()) {
            ProductStock stock = stockMapper.selectById(itemDto.getPsid());
            if (stock == null) {
                throw new BusinessException("商品规格不存在");
            }
            Product product = productMapper.selectById(stock.getProductId());
            if (product == null) {
                throw new BusinessException("商品不存在");
            }
            BigDecimal price = stock.getPrice() == null ? BigDecimal.ZERO : stock.getPrice();
            BigDecimal subtotal = price.multiply(BigDecimal.valueOf(itemDto.getCnt()));
            total = total.add(subtotal);

            OrderItem item = new OrderItem();
            item.setPsid(stock.getPsid());
            item.setProductId(product.getPid());
            item.setProductName(product.getPname());
            item.setProductImg(product.getImg());
            item.setAttrsText(attrsText(stock.getAttrs()));
            item.setPrice(price);
            item.setCnt(itemDto.getCnt());
            item.setSubtotal(subtotal);
            item.setCreateTime(now);
            items.add(item);
        }

        // ② 校验收货地址归属 + 快照收货信息
        Address addr = addressMapper.selectById(dto.getAddressId());
        if (addr == null || !uid.equals(addr.getUid())) {
            throw new BusinessException("收货地址不存在");
        }

        String orderNo = IdUtil.getSnowflakeNextIdStr();

        // ③ 优惠券：校验 + 算折扣 + 标记已用（与订单同事务，失败自动回滚）
        BigDecimal discount = BigDecimal.ZERO;
        Long usedUserCouponId = null;
        if (dto.getCouponId() != null) {
            UserCoupon uc = userCouponMapper.selectById(dto.getCouponId());
            if (uc == null || !uid.equals(uc.getUid())) {
                throw new BusinessException("优惠券不存在");
            }
            if (uc.getUseStatus() == null || uc.getUseStatus() != 1) {
                throw new BusinessException("优惠券不可用（可能已使用）");
            }
            if (uc.getValidStart() != null && now.before(uc.getValidStart())) {
                throw new BusinessException("优惠券未到生效时间");
            }
            if (uc.getValidEnd() != null && now.after(uc.getValidEnd())) {
                throw new BusinessException("优惠券已过期");
            }
            Coupon coupon = couponMapper.selectById(uc.getCid());
            if (coupon == null || (coupon.getStatus() != null && coupon.getStatus() == 2)) {
                throw new BusinessException("优惠券不存在或已下架");
            }
            // 满减门槛
            if (coupon.getCouponType() != null && coupon.getCouponType() == 2
                    && coupon.getConditionPrice() != null
                    && total.compareTo(coupon.getConditionPrice()) < 0) {
                throw new BusinessException("未达到满减门槛 ¥" + coupon.getConditionPrice());
            }
            discount = calcDiscount(coupon, total);
            usedUserCouponId = uc.getId();
            // 标记已用（写 t_user_coupon，与订单同事务，下单失败自动回滚）
            int couponRows = userCouponMapper.update(null, new LambdaUpdateWrapper<UserCoupon>()
                    .eq(UserCoupon::getId, uc.getId())
                    .eq(UserCoupon::getUid, uid)
                    .eq(UserCoupon::getUseStatus, 1)
                    .set(UserCoupon::getUseStatus, 2)
                    .set(UserCoupon::getOrderId, orderNo)
                    .set(UserCoupon::getUpdateTime, now));
            if (couponRows == 0) {
                throw new BusinessException("优惠券不可用（可能已被其他订单使用）");
            }
        }
        BigDecimal payable = total.subtract(discount).max(new BigDecimal("0.01"));

        // ④ 落待处理订单 + 明细
        Order order = new Order();
        order.setOrderNo(orderNo);
        order.setUid(uid);
        order.setAddressId(addr.getId());
        order.setReceiverName(addr.getReceiver());
        order.setReceiverPhone(addr.getPhone());
        order.setReceiverAddress(fullAddress(addr));
        order.setTotalAmount(payable);
        order.setCouponId(usedUserCouponId);
        order.setDiscountAmount(discount);
        order.setStatus(1);   // 待处理
        order.setCreateTime(now);
        order.setUpdateTime(now);
        orderMapper.insert(order);

        for (OrderItem item : items) {
            item.setOrderId(order.getId());
            orderItemMapper.insert(item);
        }

        // ⑤ 事务性发件箱：记录「扣库存 + 超时监控」两条消息，事务提交后再投递
        sendOrderMessages(order.getId());

        Map<String, Object> result = new HashMap<>();
        result.put("orderNo", orderNo);
        result.put("totalAmount", payable);
        return result;
    }

    @Override
    public OrderDetailVo detail(Long uid, String orderNo) {
        Order order = orderMapper.selectOne(new LambdaQueryWrapper<Order>().eq(Order::getOrderNo, orderNo));
        if (order == null) {
            throw new BusinessException("订单不存在");
        }
        if (!uid.equals(order.getUid())) {
            throw new BusinessException("无权查看该订单");
        }

        List<OrderItem> rows = orderItemMapper.selectList(
                new LambdaQueryWrapper<OrderItem>().eq(OrderItem::getOrderId, order.getId()));
        List<OrderItemVo> itemVos = rows.stream().map(r -> {
            OrderItemVo vo = new OrderItemVo();
            BeanUtil.copyProperties(r, vo);
            return vo;
        }).toList();

        OrderDetailVo vo = new OrderDetailVo();
        vo.setOrderNo(order.getOrderNo());
        vo.setStatus(order.getStatus());
        vo.setStatusText(statusText(order.getStatus()));
        vo.setPayStatus(order.getPayStatus() == null ? 0 : order.getPayStatus());
        vo.setPayStatusText(payStatusText(order.getPayStatus()));
        vo.setTotalAmount(order.getTotalAmount());
        vo.setDiscountAmount(order.getDiscountAmount());
        vo.setReceiverName(order.getReceiverName());
        vo.setReceiverPhone(order.getReceiverPhone());
        vo.setReceiverAddress(order.getReceiverAddress());
        vo.setItems(itemVos);
        return vo;
    }

    @Override
    public IPage<OrderListVo> pageList(Long uid, int page, int size, Integer payStatus) {
        if (page < 1) {
            page = 1;
        }
        if (size < 1 || size > 100) {
            size = 10;
        }
        LambdaQueryWrapper<Order> qw = new LambdaQueryWrapper<Order>()
                .eq(Order::getUid, uid);
        if (payStatus != null) {
            qw.eq(Order::getPayStatus, payStatus);
        }
        qw.orderByDesc(Order::getId);

        Page<Order> p = orderMapper.selectPage(new Page<>(page, size), qw);
        List<OrderListVo> vos = p.getRecords().stream().map(o -> {
            OrderListVo vo = new OrderListVo();
            BeanUtil.copyProperties(o, vo);
            vo.setStatusText(statusText(o.getStatus()));
            vo.setPayStatusText(payStatusText(o.getPayStatus()));
            List<OrderItem> rows = orderItemMapper.selectList(
                    new LambdaQueryWrapper<OrderItem>().eq(OrderItem::getOrderId, o.getId()));
            vo.setItems(rows.stream().map(r -> {
                OrderItemVo iv = new OrderItemVo();
                BeanUtil.copyProperties(r, iv);
                return iv;
            }).toList());
            return vo;
        }).toList();

        Page<OrderListVo> result = new Page<>(p.getCurrent(), p.getSize(), p.getTotal());
        result.setRecords(vos);
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelOrder(Long orderId, boolean allowPaying) {
        Order order = orderMapper.selectById(orderId);
        if (order == null) {
            return;
        }

        // 原子闸：只有满足支付状态的订单才允许关闭，防止并发下重复关闭/关闭已支付订单
        LambdaUpdateWrapper<Order> uw = new LambdaUpdateWrapper<Order>()
                .eq(Order::getId, orderId)
                .set(Order::getPayStatus, 3)
                .set(Order::getUpdateTime, new Date());
        if (allowPaying) {
            uw.and(w -> w.isNull(Order::getPayStatus).or().in(Order::getPayStatus, 0, 1));
        } else {
            uw.and(w -> w.isNull(Order::getPayStatus).or().eq(Order::getPayStatus, 0));
        }
        int rows = orderMapper.update(null, uw);
        if (rows == 0) {
            log.info("订单 {} 不可取消（可能已支付/已关闭），跳过", orderId);
            return;
        }
        log.info("订单 {} 已关闭（allowPaying={}），开始补偿", orderId, allowPaying);

        // 补偿①：库存回补。非"下单失败(status=3)"的订单都发回补消息，
        // 由 shop-product 消费端用 restock_status + status=2 双闸兜底：
        // 只有确实扣过库存(status=2)的订单才真正加回，未扣过(仍待处理)的自动跳过。
        if (order.getStatus() == null || order.getStatus() != 3) {
            mqSender.send(RabbitConfig.EXCHANGE, RabbitConfig.ROUTING_RESTOCK, String.valueOf(orderId));
        }
        // 补偿②：优惠券还原（用过券的订单）
        if (order.getCouponId() != null) {
            mqSender.send(RabbitConfig.COUPON_EXCHANGE, RabbitConfig.ROUTING_COUPON_RESTORE,
                    String.valueOf(order.getCouponId()));
        }
    }

    // ==================== 私有方法 ====================

    /**
     * 把「扣库存 + 超时监控」两条消息写入事务性发件箱（与订单同事务），提交后自动投递。
     * 超时监控消息进延迟队列，30 分钟后变成死信进 queue.order.timeout，由超时关单监听消费。
     */
    private void sendOrderMessages(Long orderId) {
        mqSender.send(RabbitConfig.EXCHANGE, RabbitConfig.ROUTING_CREATE, String.valueOf(orderId));
        mqSender.send(RabbitConfig.EXCHANGE_DELAY, RabbitConfig.ROUTING_DELAY, String.valueOf(orderId));
    }

    /**
     * 按券类型算抵扣金额：
     * 1 无门槛 → 立减 discount_value；
     * 2 满减 → 立减 discount_value（已在上层校验过满减门槛）；
     * 3 折扣 → discount_value 是折数（95 = 9.5 折，付 95%），抵扣 = 总额 * (1 - 折数/100)。
     * 抵扣金额不超过商品总额。
     */
    private BigDecimal calcDiscount(Coupon c, BigDecimal total) {
        if (c.getCouponType() == null || c.getDiscountValue() == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal value = c.getDiscountValue();
        if (c.getCouponType() == 3) {
            BigDecimal rate = value.divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP);
            return total.multiply(BigDecimal.ONE.subtract(rate))
                    .setScale(2, RoundingMode.HALF_UP)
                    .min(total);
        }
        // 无门槛 / 满减：直接减
        return value.min(total);
    }

    /**
     * attrs JSON → 可读文案，如 {"颜色":"曜石黑","内存":"8+128G"} → "颜色:曜石黑 内存:8+128G"
     */
    private String attrsText(String attrsJson) {
        if (attrsJson == null || attrsJson.isBlank() || "{}".equals(attrsJson)) {
            return "默认";
        }
        try {
            Map<String, Object> map = objectMapper.readValue(attrsJson, Map.class);
            return map.entrySet().stream()
                    .map(e -> e.getKey() + ":" + e.getValue())
                    .collect(java.util.stream.Collectors.joining(" "));
        } catch (Exception e) {
            return attrsJson;
        }
    }

    /**
     * 省市区 + 详细地址拼成完整收货地址
     */
    private String fullAddress(Address addr) {
        StringBuilder sb = new StringBuilder();
        if (addr.getProvince() != null) sb.append(addr.getProvince());
        if (addr.getCity() != null) sb.append(addr.getCity());
        if (addr.getDistrict() != null) sb.append(addr.getDistrict());
        if (addr.getDetail() != null) sb.append(addr.getDetail());
        return sb.toString();
    }

    private String statusText(Integer status) {
        if (status == null) return "未知";
        return switch (status) {
            case 1 -> "待处理";
            case 2 -> "已确认";
            case 3 -> "下单失败";
            default -> "未知";
        };
    }

    private String payStatusText(Integer payStatus) {
        if (payStatus == null) return "未支付";
        return switch (payStatus) {
            case 1 -> "支付中";
            case 2 -> "已支付";
            case 3 -> "已关闭";
            default -> "未支付";
        };
    }
}
