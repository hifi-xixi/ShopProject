package com.ecommerce.listener;

import com.ecommerce.config.RabbitConfig;
import com.ecommerce.entity.Order;
import com.ecommerce.mapper.OrderMapper;
import com.ecommerce.service.IOrderService;
import com.rabbitmq.client.Channel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 超时未支付订单处理（30 分钟延迟队列消费端）
 *
 * <p>下单成功时会把订单 id 投进延迟队列（TTL 30 分钟），消息过期后变成死信进入
 * {@code queue.order.timeout}，由这里消费。此时距下单已满 30 分钟：</p>
 * <ul>
 *   <li><b>已支付 / 已关闭</b>（pay_status=2/3）→ 什么都不做。</li>
 *   <li><b>严格未支付</b>（pay_status=0）→ 关单（pay_status=3）并触发补偿：
 *       回补库存、还原优惠券（补偿逻辑在 {@link IOrderService#cancelOrder}）。</li>
 * </ul>
 * 手动确认：消费成功才 ack；失败首次重投一次，已重投过则丢弃，防死循环。
 */
@Slf4j
@Component
public class OrderTimeoutListener {

    private final IOrderService orderService;
    private final OrderMapper orderMapper;

    public OrderTimeoutListener(IOrderService orderService, OrderMapper orderMapper) {
        this.orderService = orderService;
        this.orderMapper = orderMapper;
    }

    @RabbitListener(queues = RabbitConfig.QUEUE_TIMEOUT)
    public void onTimeout(String message, Message msg, Channel channel,
                          @Header(AmqpHeaders.DELIVERY_TAG) long tag) throws IOException {
        Long orderId = null;
        try {
            orderId = Long.valueOf(message.trim());
            Order order = orderMapper.selectById(orderId);
            if (order == null) {
                log.warn("超时消息对应的订单不存在 orderId={}", orderId);
                channel.basicAck(tag, false);
                return;
            }
            int payStatus = order.getPayStatus() == null ? 0 : order.getPayStatus();
            // 只有"严格未支付"且不是"下单失败"的订单才超时关单
            if (payStatus == 0 && (order.getStatus() == null || order.getStatus() != 3)) {
                orderService.cancelOrder(orderId, false);
            } else {
                log.info("订单 {} 不满足超时关单条件（payStatus={}, status={}），跳过",
                        orderId, payStatus, order.getStatus());
            }
            channel.basicAck(tag, false);
        } catch (Exception e) {
            handleError(message, orderId, msg, channel, tag, e);
        }
    }

    /**
     * 统一的失败处理：首次失败重投一次，已重投过则丢弃
     */
    private void handleError(String raw, Long orderId, Message msg, Channel channel,
                             long tag, Exception e) throws IOException {
        boolean redelivered = msg.getMessageProperties().getRedelivered();
        if (redelivered) {
            log.error("超时关单消息消费失败且已重投过，丢弃消息。message={}", raw, e);
            channel.basicNack(tag, false, false);
        } else {
            log.warn("超时关单消息消费失败，重投一次。message={}", raw, e);
            channel.basicNack(tag, false, true);
        }
    }
}
