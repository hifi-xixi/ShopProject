package com.ecommerce.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ecommerce.config.RabbitConfig;
import com.ecommerce.dto.CreateKillOrderDto;
import com.ecommerce.entity.Address;
import com.ecommerce.entity.KillActivity;
import com.ecommerce.entity.KillOrder;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.mapper.AddressMapper;
import com.ecommerce.mapper.KillActivityMapper;
import com.ecommerce.mapper.KillOrderMapper;
import com.ecommerce.mapper.KillStockMapper;
import com.ecommerce.mq.MqMessageSender;
import com.ecommerce.service.IKillService;
import com.ecommerce.vo.KillOrderVo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 秒杀订单服务实现
 *
 * <p>高并发抢购核心：</p>
 * <ul>
 *   <li><b>防超卖</b>：Redis Lua 原子「幂等判断 + 库存检查 + 扣减」，DB 侧再条件扣减兜底。</li>
 *   <li><b>防重复购买</b>：Redis `kill:user:{activityId}:{uid}` 幂等标记（Lua 内设置）+ DB 唯一索引兜底。</li>
 *   <li><b>超时监控</b>：下单即投递延迟队列（5 分钟 TTL），超时进死信队列由监听关单回补库存。</li>
 * </ul>
 */
@Slf4j
@Service
public class KillServiceImpl implements IKillService {

    /**
     * Lua：幂等 + 库存检查 + 扣减，一次原子完成。
     *
     * <pre>
     * KEYS[1] = kill:stock:{activityId}
     * KEYS[2] = kill:user:{activityId}:{uid}
     * ARGV[1] = 幂等标记 TTL（秒）
     * ARGV[2] = 本次购买数量
     * 返回：0 已抢购过；-1 库存不足；1 预留成功
     * </pre>
     */
//    private static final DefaultRedisScript<Long> KILL_SCRIPT = new DefaultRedisScript<>(
//            "if redis.call('exists', KEYS[2]) == 1 then return 0 end\n"
//                    + "local s = redis.call('get', KEYS[1])\n"
//                    + "if not s or tonumber(s) < tonumber(ARGV[2]) then return -1 end\n"
//                    + "redis.call('decrby', KEYS[1], ARGV[2])\n"
//                    + "redis.call('setex', KEYS[2], ARGV[1], '1')\n"
//                    + "return 1", Long.class);

    private static final DefaultRedisScript<Long> KILL_SCRIPT = new DefaultRedisScript<>(
            """
            if redis.call('exists', KEYS[2]) == 1 then return 0 end
            local s = redis.call('get', KEYS[1])
            if not s or tonumber(s) < tonumber(ARGV[2]) then return -1 end
            redis.call('decrby', KEYS[1], ARGV[2])
            redis.call('setex', KEYS[2], ARGV[1], '1')
            return 1
            """, Long.class);

    private final KillActivityMapper activityMapper;
    private final KillStockMapper killStockMapper;
    private final KillOrderMapper orderMapper;
    private final AddressMapper addressMapper;
    private final MqMessageSender mqSender;
    private final StringRedisTemplate redisTemplate;

    public KillServiceImpl(KillActivityMapper activityMapper,
                           KillStockMapper killStockMapper,
                           KillOrderMapper orderMapper,
                           AddressMapper addressMapper,
                           MqMessageSender mqSender,
                           StringRedisTemplate redisTemplate) {
        this.activityMapper = activityMapper;
        this.killStockMapper = killStockMapper;
        this.orderMapper = orderMapper;
        this.addressMapper = addressMapper;
        this.mqSender = mqSender;
        this.redisTemplate = redisTemplate;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createOrder(Long uid, CreateKillOrderDto dto) {
        Date now = new Date();
        Long activityId = dto.getActivityId();
        int cnt = dto.getProductCount() == null ? 1 : dto.getProductCount();

        // ① 活动校验（进行中 + 时间窗口内）
        KillActivity activity = activityMapper.selectById(activityId);
        if (activity == null) {
            throw new BusinessException("秒杀活动不存在");
        }
        if (activity.getActivityStatus() == null || activity.getActivityStatus() != 1
                || now.before(activity.getStartTime()) || now.after(activity.getEndTime())) {
            throw new BusinessException("秒杀未开始或已结束");
        }
        int limit = activity.getLimitCount() == null ? 1 : activity.getLimitCount();
        if (cnt < 1 || cnt > limit) {
            throw new BusinessException("购买数量超出每人限购 " + limit + " 件");
        }

        // ② 收货地址校验（在扣库存前，避免无效请求白白扣库存）
        Address addr = addressMapper.selectById(dto.getAddressId());
        if (addr == null || !uid.equals(addr.getUid())) {
            throw new BusinessException("收货地址不存在");
        }

        // ③ Redis Lua 预检：0=重复抢购 -1=库存不足 1=预留成功
        long ttlSeconds = Math.max((activity.getEndTime().getTime() - now.getTime()) / 1000 + 3600, 60);
        Long ret = redisTemplate.execute(KILL_SCRIPT,
                List.of(stockKey(activityId), userKey(activityId, uid)),
                String.valueOf(ttlSeconds), String.valueOf(cnt));
        if (ret != null && ret == 0) {
            throw new BusinessException("每人限购一件，请勿重复抢购");
        }
        if (ret == null || ret < 0) {
            throw new BusinessException("手慢了，秒杀库存已抢完");
        }

        // ④ DB 落单（事务内）
        try {
            if (killStockMapper.decStock(activityId, cnt) == 0) {
                rollbackRedisStock(activityId, uid, cnt);
                throw new BusinessException("手慢了，秒杀库存已抢完");
            }

            KillOrder order = new KillOrder();
            order.setActivityId(activityId);
            order.setProductCount(cnt);
            order.setUserId(uid);
            order.setTotalPrice(activity.getKillPrice().multiply(BigDecimal.valueOf(cnt)));
            order.setDiscount(BigDecimal.ZERO);
            order.setOrderStatus(0); // 待支付
            order.setReceiveName(addr.getReceiver());
            order.setReceivePhone(addr.getPhone());
            order.setReceiveAddress(fullAddress(addr));
            order.setCreateTime(now);
            order.setUpdateTime(now);
            orderMapper.insert(order);

            // ⑤ 延迟队列监控超时未支付（事务提交后投递，消息必达）
            mqSender.send(RabbitConfig.EXCHANGE_DELAY, RabbitConfig.ROUTING_DELAY,
                    String.valueOf(order.getOrderId()));

            log.info("秒杀抢购成功 activityId={} uid={} orderId={} price={}",
                    activityId, uid, order.getOrderId(), order.getTotalPrice());
            Map<String, Object> result = new HashMap<>();
            result.put("orderId", order.getOrderId());
            result.put("totalPrice", order.getTotalPrice());
            return result;
        } catch (DuplicateKeyException e) {
            // 极端竞态：Redis 幂等标记缺失但 DB 已有订单 → 还 Redis 库存，标记保留
            log.info("秒杀重复抢购被唯一键拦截 activityId={}, uid={}", activityId, uid);
            redisTemplate.opsForValue().increment(stockKey(activityId), cnt);
            throw new BusinessException("每人限购一件，请勿重复抢购");
        } catch (Exception e) {
            // 其它异常：事务已回滚，把 Redis 库存还回去并释放幂等标记，允许重试
            rollbackRedisStock(activityId, uid, cnt);
            throw e;
        }
    }

    @Override
    public KillOrderVo detail(Long uid, Long orderId) {
        KillOrder order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new BusinessException("订单不存在");
        }
        if (!uid.equals(order.getUserId())) {
            throw new BusinessException("无权查看该订单");
        }
        KillOrderVo vo = new KillOrderVo();
        BeanUtil.copyProperties(order, vo);
        vo.setStatusText(orderStatusText(order.getOrderStatus()));
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void closeTimeoutOrder(Long orderId) {
        KillOrder order = orderMapper.selectById(orderId);
        if (order == null) {
            return;
        }
        // 原子闸：只有"待支付"能关，防止重复关单 / 关闭已支付订单
        int rows = orderMapper.update(null, new LambdaUpdateWrapper<KillOrder>()
                .eq(KillOrder::getOrderId, orderId)
                .eq(KillOrder::getOrderStatus, 0)
                .set(KillOrder::getOrderStatus, 2)
                .set(KillOrder::getUpdateTime, new Date()));
        if (rows == 0) {
            return;
        }
        int cnt = order.getProductCount() == null ? 1 : order.getProductCount();
        // 回补秒杀库存（DB + Redis）
        killStockMapper.incStock(order.getActivityId(), cnt);
        redisTemplate.opsForValue().increment(stockKey(order.getActivityId()), cnt);
        // 释放幂等标记，允许该用户重新抢购
        redisTemplate.delete(userKey(order.getActivityId(), order.getUserId()));
        log.info("秒杀订单 {} 超时未支付已关闭，回补库存 {}", orderId, cnt);
    }

    // ==================== 私有方法 ====================

    private void rollbackRedisStock(Long activityId, Long uid, int cnt) {
        redisTemplate.opsForValue().increment(stockKey(activityId), cnt);
        redisTemplate.delete(userKey(activityId, uid));
    }

    private String stockKey(Long activityId) {
        return "kill:stock:" + activityId;
    }

    private String userKey(Long activityId, Long uid) {
        return "kill:user:" + activityId + ":" + uid;
    }

    private String fullAddress(Address addr) {
        StringBuilder sb = new StringBuilder();
        if (addr.getProvince() != null) sb.append(addr.getProvince());
        if (addr.getCity() != null) sb.append(addr.getCity());
        if (addr.getDistrict() != null) sb.append(addr.getDistrict());
        if (addr.getDetail() != null) sb.append(addr.getDetail());
        return sb.toString();
    }

    private String orderStatusText(Integer status) {
        if (status == null) return "未知";
        return switch (status) {
            case 0 -> "待支付";
            case 1 -> "已支付";
            case 2 -> "已关闭";
            case 3 -> "已取消";
            default -> "未知";
        };
    }
}
