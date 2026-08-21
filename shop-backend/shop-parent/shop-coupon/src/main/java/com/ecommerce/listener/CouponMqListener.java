package com.ecommerce.listener;

import com.ecommerce.config.RabbitConfig;
import com.ecommerce.service.ICouponService;
import com.rabbitmq.client.Channel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 优惠券消息消费者（下游）
 *
 * <p>监听 shop-user 投递的"登录/注册"消息，消费成功后调用发券服务。
 * 开启手动确认（acknowledge-mode=manual）：</p>
 * <ul>
 *   <li><b>消费成功</b> → {@code basicAck}：通知 MQ 删除消息。</li>
 *   <li><b>消费失败且首次失败</b> → {@code basicNack(requeue=true)}：放回队列，稍后重试。</li>
 *   <li><b>消费失败且已重投过</b>（redelivered=true）→ {@code basicNack(requeue=false)}：丢弃并记日志，防止死循环。</li>
 * </ul>
 *
 * <p>业务方法本身是幂等的（连续登录按天去重、新人券唯一键+库存原子扣减兜底），
 * 即使消息重复消费也不会多发。</p>
 */
@Slf4j
@Component
public class CouponMqListener {

    private final ICouponService couponService;

    public CouponMqListener(ICouponService couponService) {
        this.couponService = couponService;
    }

    /**
     * 登录成功：记录连续登录，达标自动发奖励券
     */
    @RabbitListener(queues = RabbitConfig.QUEUE_LOGIN)
    public void onLogin(String message, Message msg, Channel channel,
                        @Header(AmqpHeaders.DELIVERY_TAG) long tag) throws IOException {
        try {
            Long uid = Long.valueOf(message.trim());
            couponService.loginReward(uid);
            channel.basicAck(tag, false);
            log.info("MQ 消费成功 [{}] uid={}", RabbitConfig.ROUTING_LOGIN, uid);
        } catch (Exception e) {
            handleError("登录奖励", message, msg, channel, tag, e);
        }
    }

    /**
     * 注册成功：自动发放新人券
     */
    @RabbitListener(queues = RabbitConfig.QUEUE_REGISTER)
    public void onRegister(String message, Message msg, Channel channel,
                           @Header(AmqpHeaders.DELIVERY_TAG) long tag) throws IOException {
        try {
            Long uid = Long.valueOf(message.trim());
            couponService.grantNewUserCoupon(uid);
            channel.basicAck(tag, false);
            log.info("MQ 消费成功 [{}] uid={}", RabbitConfig.ROUTING_REGISTER, uid);
        } catch (Exception e) {
            handleError("新人券", message, msg, channel, tag, e);
        }
    }

    /**
     * 订单取消/超时关单：还原已使用的优惠券（幂等：只有使用中的券才会被还原）
     */
    @RabbitListener(queues = RabbitConfig.QUEUE_RESTORE)
    public void onRestore(String message, Message msg, Channel channel,
                          @Header(AmqpHeaders.DELIVERY_TAG) long tag) throws IOException {
        try {
            Long userCouponId = Long.valueOf(message.trim());
            couponService.restoreCoupon(userCouponId);
            channel.basicAck(tag, false);
            log.info("MQ 消费成功 [{}] userCouponId={}", RabbitConfig.ROUTING_RESTORE, userCouponId);
        } catch (Exception e) {
            handleError("优惠券还原", message, msg, channel, tag, e);
        }
    }

    /**
     * 统一的失败处理：首次失败重投一次，已重投过则丢弃
     */
    private void handleError(String biz, String message, Message msg, Channel channel,
                             long tag, Exception e) throws IOException {
        // 是否已经被重投过（MQ 标记 redelivered=true 表示这次是重试）
        boolean redelivered = msg.getMessageProperties().getRedelivered();
        if (redelivered) {
            log.error("MQ 消费失败且已重投过，丢弃消息。biz={}，message={}", biz, message, e);
            // 不再入队，直接丢弃，避免无限死循环
            channel.basicNack(tag, false, false);
        } else {
            log.warn("MQ 消费失败，重投一次。biz={}，message={}", biz, message, e);
            // 放回队列，稍后重试
            channel.basicNack(tag, false, true);
        }
    }
}
