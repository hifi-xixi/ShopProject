package com.ecommerce.service.impl;

import com.alipay.api.AlipayClient;
import com.alipay.api.AlipayConstants;
import com.alipay.api.DefaultAlipayClient;
import com.alipay.api.domain.AlipayTradeCloseModel;
import com.alipay.api.domain.AlipayTradePagePayModel;
import com.alipay.api.domain.AlipayTradeQueryModel;
import com.alipay.api.internal.util.AlipaySignature;
import com.alipay.api.request.AlipayTradeCloseRequest;
import com.alipay.api.request.AlipayTradePagePayRequest;
import com.alipay.api.request.AlipayTradeQueryRequest;
import com.alipay.api.response.AlipayTradeCloseResponse;
import com.alipay.api.response.AlipayTradePagePayResponse;
import com.alipay.api.response.AlipayTradeQueryResponse;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ecommerce.config.AlipayProperties;
import com.ecommerce.entity.Order;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.mapper.OrderMapper;
import com.ecommerce.service.IOrderService;
import com.ecommerce.service.IPayService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 支付宝支付实现
 *
 * <p>关键设计：</p>
 * <ul>
 *   <li><b>金额以数据库为准</b>：支付金额永远读 t_order.total_amount，不信任前端/回调里带的金额。</li>
 *   <li><b>异步通知为主、主动查询兜底</b>：notify 验签 + 金额比对 + 幂等，query 防通知丢失。</li>
 *   <li><b>状态机</b>：0 未支付 → 1 支付中 → 2 已支付 / 3 已关闭；已支付订单不允许重复支付/关闭。</li>
 *   <li><b>关单 = 关支付宝交易 + 本地关单 + 补偿</b>：取消订单会联动关闭支付宝侧交易，
 *       并触发回补库存、还原优惠券（由 {@link IOrderService#cancelOrder} 完成）。</li>
 * </ul>
 */
@Slf4j
@Service
public class PayServiceImpl implements IPayService {

    private final AlipayProperties props;
    private final OrderMapper orderMapper;
    private final IOrderService orderService;
    private volatile AlipayClient alipayClient;

    public PayServiceImpl(AlipayProperties props, OrderMapper orderMapper,
                          IOrderService orderService) {
        this.props = props;
        this.orderMapper = orderMapper;
        this.orderService = orderService;
    }

    /**
     * 惰性获取支付宝客户端；未配置凭据时抛出可读的业务错误，而不是阻止服务启动。
     */
    private AlipayClient client() {
        AlipayClient current = alipayClient;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (alipayClient == null) {
                if (!props.isConfigured()) {
                    throw new BusinessException(
                            "支付宝支付未配置，请设置 ALIPAY_APP_ID、ALIPAY_PRIVATE_KEY、ALIPAY_PUBLIC_KEY 环境变量");
                }
                alipayClient = new DefaultAlipayClient(
                        props.getGateway(), props.getAppId(), props.getPrivateKey(), "json",
                        props.getCharset(), props.getAlipayPublicKey(), props.getSignType());
            }
            return alipayClient;
        }
    }

    /** 支付中宽限期：下单后这段时间内不打扰（异步通知正常几秒内到达），避免与通知竞争 */
    private static final int GRACE_MINUTES = 5;

    /** 支付超时窗口：超过此时限仍处于 WAIT_BUYER_PAY 的订单主动关单（对齐支付宝侧 timeoutExpress=30m） */
    private static final int PAY_WINDOW_MINUTES = 30;

    /** 每轮对账最多处理条数，防止积压时把支付宝查爆 */
    private static final int BATCH_SIZE = 100;

    @Override
    public String prepay(Long uid, String orderNo) {
        Order order = loadOwnOrder(uid, orderNo);

        // 可支付校验
        Integer payStatus = order.getPayStatus() == null ? 0 : order.getPayStatus();
        if (payStatus == 2) {
            throw new BusinessException("订单已支付，请勿重复支付");
        }
        if (payStatus == 3) {
            throw new BusinessException("订单已关闭，不能支付");
        }
        if (order.getStatus() != null && order.getStatus() == 3) {
            throw new BusinessException("订单已失效（库存不足），不能支付");
        }

        AlipayTradePagePayRequest request = new AlipayTradePagePayRequest();
        request.setNotifyUrl(props.getNotifyUrl());
        request.setReturnUrl(props.getReturnUrl());

        AlipayTradePagePayModel model = new AlipayTradePagePayModel();
        model.setOutTradeNo(order.getOrderNo());
        model.setTotalAmount(order.getTotalAmount() == null ? "0.00" : order.getTotalAmount().toPlainString());
        model.setSubject("电商平台订单-" + order.getOrderNo());
        model.setProductCode("FAST_INSTANT_TRADE_PAY");
        model.setTimeoutExpress("30m");
        request.setBizModel(model);

        try {
            AlipayTradePagePayResponse response = client().pageExecute(request);
            if (!response.isSuccess()) {
                log.error("发起支付宝支付失败：orderNo={}，subCode={}，subMsg={}",
                        orderNo, response.getSubCode(), response.getSubMsg());
                throw new BusinessException("发起支付失败：" + (response.getSubMsg() == null ? "请稍后再试" : response.getSubMsg()));
            }
            // 标记支付中（表单已生成，用户即将跳转收银台）
            int rows = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                    .eq(Order::getId, order.getId())
                    .and(w -> w.isNull(Order::getPayStatus).or().in(Order::getPayStatus, 0, 1))
                    .set(Order::getPayStatus, 1)
                    .set(Order::getUpdateTime, new Date()));
            if (rows == 0) {
                throw new BusinessException("订单状态已变化，请刷新后重试");
            }
            return response.getBody();
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("发起支付宝支付异常：orderNo={}", orderNo, e);
            throw new BusinessException("发起支付失败，请稍后再试");
        }
    }

    @Override
    public String handleNotify(Map<String, String> params) {
        if (params == null || params.isEmpty()) {
            return "failure";
        }
        if (!props.isConfigured()) {
            log.warn("支付宝支付未配置，忽略异步通知");
            return "failure";
        }
        try {
            // ① 验签：回调参数 + 支付宝公钥，防伪造
            boolean signOk = AlipaySignature.rsaCheckV1(params, props.getAlipayPublicKey(),
                    props.getCharset(), props.getSignType());
            if (!signOk) {
                log.warn("支付宝异步通知验签失败，丢弃该通知");
                return "failure";
            }

            // ② app_id 必须匹配本应用
            String appId = params.get(AlipayConstants.APP_ID);
            if (appId == null || !appId.equals(props.getAppId())) {
                log.warn("支付宝异步通知 app_id 不匹配：{}", appId);
                return "failure";
            }

            String outTradeNo = params.get("out_trade_no");
            String tradeStatus = params.get("trade_status");
            String tradeNo = params.get("trade_no");
            String totalAmount = params.get("total_amount");

            Order order = orderMapper.selectOne(new LambdaQueryWrapper<Order>()
                    .eq(Order::getOrderNo, outTradeNo));
            if (order == null) {
                log.warn("支付宝异步通知订单不存在：{}", outTradeNo);
                return "failure";
            }

            // ③ 本地已关闭的订单：忽略后续任何成功通知，防止"已关闭"被翻回"已支付"
            if (order.getPayStatus() != null && order.getPayStatus() == 3) {
                log.warn("订单已关闭，忽略支付宝成功通知：orderNo={}，tradeStatus={}", outTradeNo, tradeStatus);
                return "success";
            }

            // ④ 金额比对：防止商户号被篡改 / 通知与订单金额不一致
            if (totalAmount == null || order.getTotalAmount() == null
                    || order.getTotalAmount().compareTo(new BigDecimal(totalAmount)) != 0) {
                log.error("支付宝异步通知金额不一致：orderNo={}，本地={}，回调={}",
                        outTradeNo, order.getTotalAmount(), totalAmount);
                return "failure";
            }

            // ⑤ 非终态（如 WAIT_BUYER_PAY）也返回 success，避免支付宝反复重发
            if (!"TRADE_SUCCESS".equals(tradeStatus) && !"TRADE_FINISHED".equals(tradeStatus)) {
                log.info("支付宝异步通知非成功状态：orderNo={}，tradeStatus={}", outTradeNo, tradeStatus);
                return "success";
            }

            // ⑥ 幂等：已支付且交易号相同说明处理过了，重复通知直接返回 success
            if (order.getPayStatus() != null && order.getPayStatus() == 2
                    && order.getTradeNo() != null && order.getTradeNo().equals(tradeNo)) {
                return "success";
            }

            // ⑦ 落库支付成功
            int rows = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                    .eq(Order::getId, order.getId())
                    .and(w -> w.isNull(Order::getPayStatus).or().ne(Order::getPayStatus, 3))
                    .set(Order::getPayStatus, 2)
                    .set(Order::getTradeNo, tradeNo)
                    .set(Order::getPayTime, new Date())
                    .set(Order::getUpdateTime, new Date()));
            if (rows == 0) {
                log.warn("支付宝支付成功但订单已关闭或状态已变化，忽略更新：orderNo={}", outTradeNo);
                return "success";
            }
            log.info("支付宝支付成功回调：orderNo={}，tradeNo={}，amount={}", outTradeNo, tradeNo, totalAmount);
            return "success";
        } catch (Exception e) {
            log.error("支付宝异步通知处理异常", e);
            return "failure";
        }
    }

    @Override
    public Map<String, Object> query(Long uid, String orderNo) {
        Order order = loadOwnOrder(uid, orderNo);
        Map<String, Object> result = new HashMap<>();
        result.put("orderNo", order.getOrderNo());
        result.put("payStatus", order.getPayStatus() == null ? 0 : order.getPayStatus());
        result.put("payStatusText", payStatusText(order.getPayStatus()));

        // 本地已是终态（已支付/已关闭）直接返回，不再请求支付宝
        Integer payStatus = order.getPayStatus() == null ? 0 : order.getPayStatus();
        if (payStatus == 2 || payStatus == 3) {
            return result;
        }

        // 主动查支付宝兜底（防异步通知丢失）
        AlipayTradeQueryRequest request = new AlipayTradeQueryRequest();
        AlipayTradeQueryModel model = new AlipayTradeQueryModel();
        model.setOutTradeNo(order.getOrderNo());
        request.setBizModel(model);
        try {
            AlipayTradeQueryResponse response = client().execute(request);
            if (response.isSuccess() && "TRADE_SUCCESS".equals(response.getTradeStatus())) {
                orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                        .eq(Order::getId, order.getId())
                        .and(w -> w.isNull(Order::getPayStatus).or().ne(Order::getPayStatus, 3))
                        .set(Order::getPayStatus, 2)
                        .set(Order::getTradeNo, response.getTradeNo())
                        .set(Order::getPayTime, new Date())
                        .set(Order::getUpdateTime, new Date()));
                Order latest = orderMapper.selectById(order.getId());
                int latestStatus = latest == null || latest.getPayStatus() == null ? 0 : latest.getPayStatus();
                result.put("payStatus", latestStatus);
                result.put("payStatusText", payStatusText(latestStatus));
            } else if (response.isSuccess() && "TRADE_CLOSED".equals(response.getTradeStatus())) {
                orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                        .eq(Order::getId, order.getId())
                        .and(w -> w.isNull(Order::getPayStatus).or().in(Order::getPayStatus, 0, 1))
                        .set(Order::getPayStatus, 3)
                        .set(Order::getUpdateTime, new Date()));
                Order latest = orderMapper.selectById(order.getId());
                int latestStatus = latest == null || latest.getPayStatus() == null ? 0 : latest.getPayStatus();
                result.put("payStatus", latestStatus);
                result.put("payStatusText", payStatusText(latestStatus));
            }
            // WAIT_BUYER_PAY 等保持"支付中"
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("支付宝主动查询失败 orderNo={}", orderNo, e);
            throw new BusinessException("支付状态查询失败，请稍后再试");
        }
        return result;
    }

    @Override
    public void close(Long uid, String orderNo) {
        Order order = loadOwnOrder(uid, orderNo);
        if (order.getPayStatus() != null && order.getPayStatus() == 2) {
            throw new BusinessException("订单已支付，不能关闭");
        }
        // 处于"支付中"的订单，先尽力关闭支付宝侧交易，避免用户之后付款成功
        if (order.getPayStatus() != null && order.getPayStatus() == 1) {
            closeAlipayTrade(order.getOrderNo());
        }
        // 本地关单 + 补偿（回补库存 / 还原优惠券）
        orderService.cancelOrder(order.getId(), true);
    }

    @Override
    public void reconcilePayingOrders() {
        // 只捞"支付中"超过宽限期的订单：通知正常几秒就到，宽限期能避开与 notify 的竞争
        Date grace = Date.from(Instant.now().minus(GRACE_MINUTES, ChronoUnit.MINUTES));
        List<Order> pending = orderMapper.selectList(new LambdaQueryWrapper<Order>()
                .eq(Order::getPayStatus, 1)
                .lt(Order::getUpdateTime, grace)
                .orderByAsc(Order::getUpdateTime)
                .last("limit " + BATCH_SIZE));
        if (pending.isEmpty()) {
            return;
        }
        log.info("支付对账：发现 {} 个卡在支付中的订单，开始主动查询支付宝", pending.size());
        for (Order order : pending) {
            settleByQuery(order);
        }
    }

    // ==================== 私有方法 ====================

    /**
     * 单个订单对账：主动调 alipay.trade.query 拿真实交易状态并落库。
     * 幂等：支付成功用「仍处于支付中」作为条件更新，并发 notify 先置为已支付则自然跳过。
     */
    private void settleByQuery(Order order) {
        try {
            AlipayTradeQueryRequest request = new AlipayTradeQueryRequest();
            AlipayTradeQueryModel model = new AlipayTradeQueryModel();
            model.setOutTradeNo(order.getOrderNo());
            request.setBizModel(model);
            AlipayTradeQueryResponse response = client().execute(request);

            // 交易不存在（prepay 生成了表单但支付宝侧没有实际交易）→ 本地关单
            if (!response.isSuccess()) {
                log.warn("对账：订单 {} 在支付宝侧无有效交易（code={}），本地关单",
                        order.getOrderNo(), response.getCode());
                orderService.cancelOrder(order.getId(), true);
                return;
            }

            String tradeStatus = response.getTradeStatus();
            if ("TRADE_SUCCESS".equals(tradeStatus) || "TRADE_FINISHED".equals(tradeStatus)) {
                // 金额校验：防止把金额不符的交易记到订单上
                if (order.getTotalAmount() == null || response.getTotalAmount() == null
                        || order.getTotalAmount().compareTo(new BigDecimal(response.getTotalAmount())) != 0) {
                    log.error("对账：订单 {} 金额不一致，本地={}，支付宝={}，跳过标记支付",
                            order.getOrderNo(), order.getTotalAmount(), response.getTotalAmount());
                    return;
                }
                int rows = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                        .eq(Order::getId, order.getId())
                        .eq(Order::getPayStatus, 1)
                        .set(Order::getPayStatus, 2)
                        .set(Order::getTradeNo, response.getTradeNo())
                        .set(Order::getPayTime, new Date())
                        .set(Order::getUpdateTime, new Date()));
                if (rows > 0) {
                    log.info("对账：订单 {} 已支付（支付宝交易 {}），补记成功", order.getOrderNo(), response.getTradeNo());
                }
            } else if ("TRADE_CLOSED".equals(tradeStatus)) {
                log.info("对账：订单 {} 支付宝交易已关闭，本地关单并补偿", order.getOrderNo());
                orderService.cancelOrder(order.getId(), true);
            } else if ("WAIT_BUYER_PAY".equals(tradeStatus)) {
                // 仍未付款：超过支付时限主动关单（关支付宝交易 + 本地关单补偿），否则保持支付中等下轮
                if (order.getUpdateTime() != null
                        && order.getUpdateTime().before(Date.from(Instant.now().minus(PAY_WINDOW_MINUTES, ChronoUnit.MINUTES)))) {
                    log.info("对账：订单 {} 超过支付时限仍未付款，主动关单", order.getOrderNo());
                    closeAlipayTrade(order.getOrderNo());
                    orderService.cancelOrder(order.getId(), true);
                }
            } else {
                log.info("对账：订单 {} 支付宝交易状态 {}，保持支付中", order.getOrderNo(), tradeStatus);
            }
        } catch (Exception e) {
            log.error("对账：订单 {} 主动查询异常，下轮再试", order.getOrderNo(), e);
        }
    }

    /**
     * 调用支付宝"关闭交易"接口（alipay.trade.close），尽力而为：
     * 关闭失败只记日志不阻断本地关单（支付宝侧 30 分钟超时也会自动关闭）。
     */
    private void closeAlipayTrade(String orderNo) {
        try {
            AlipayTradeCloseRequest request = new AlipayTradeCloseRequest();
            AlipayTradeCloseModel model = new AlipayTradeCloseModel();
            model.setOutTradeNo(orderNo);
            request.setBizModel(model);
            AlipayTradeCloseResponse response = client().execute(request);
            if (response.isSuccess()) {
                log.info("支付宝交易已关闭 orderNo={}", orderNo);
            } else {
                log.warn("支付宝交易关闭未成功 orderNo={}，subMsg={}", orderNo, response.getSubMsg());
            }
        } catch (Exception e) {
            log.warn("关闭支付宝交易异常 orderNo={}", orderNo, e);
        }
    }

    private Order loadOwnOrder(Long uid, String orderNo) {
        Order order = orderMapper.selectOne(new LambdaQueryWrapper<Order>()
                .eq(Order::getOrderNo, orderNo));
        if (order == null) {
            throw new BusinessException("订单不存在");
        }
        if (!uid.equals(order.getUid())) {
            throw new BusinessException("无权操作该订单");
        }
        return order;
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
