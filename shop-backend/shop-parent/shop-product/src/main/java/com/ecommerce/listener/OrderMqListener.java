package com.ecommerce.listener;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ecommerce.config.RabbitConfig;
import com.ecommerce.entity.Order;
import com.ecommerce.mapper.OrderMapper;
import com.ecommerce.service.IOrderConsumeService;
import com.rabbitmq.client.Channel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Date;

/**
 * 下单消息消费者（下游 shop-product，拥有库存表）
 *
 * <p>消费 shop-order 投递的 order.create 消息，异步扣库存 + 确认订单。
 * 开启手动确认（acknowledge-mode=manual）：</p>
 * <ul>
 *   <li><b>扣库存成功</b> → {@code basicAck}：消息出队。</li>
 *   <li><b>失败且首次失败</b> → {@code basicNack(requeue=true)}：放回队列稍后重试。
 *       （扣库存的事务已回滚，订单还是 status=1，重试安全）</li>
 *   <li><b>失败且已重投过</b>（redelivered=true）→ 尽力把订单标记为 status=3，再 {@code basicNack(requeue=false)} 丢弃，防死循环。</li>
 * </ul>
 */
@Slf4j
@Component
public class OrderMqListener {

    private final IOrderConsumeService orderConsumeService;
    private final OrderMapper orderMapper;

    public OrderMqListener(IOrderConsumeService orderConsumeService, OrderMapper orderMapper) {
        this.orderConsumeService = orderConsumeService;
        this.orderMapper = orderMapper;
    }

    /**
     * 监听"下单"消息：payload 是订单 id
     */
    @RabbitListener(queues = RabbitConfig.QUEUE_CREATE)
    public void onCreate(String message, Message msg, Channel channel,
                         @Header(AmqpHeaders.DELIVERY_TAG) long tag) throws IOException {
        Long orderId = null;
        try {
            orderId = Long.valueOf(message.trim());
            orderConsumeService.deductAndConfirm(orderId);
            channel.basicAck(tag, false);
            log.info("MQ 消费成功 [order.create] orderId={}", orderId);
        } catch (Exception e) {
            handleError(message, orderId, msg, channel, tag, e);
        }
    }

    /**
     * 统一的失败处理：首次失败重投一次，已重投过则丢弃并尽力把订单置为失败
     */
    private void handleError(String raw, Long orderId, Message msg, Channel channel,
                             long tag, Exception e) throws IOException {
        boolean redelivered = msg.getMessageProperties().getRedelivered();
        if (redelivered) {
            log.error("下单消息消费失败且已重投过，丢弃消息。message={}", raw, e);
            // 尽力把订单标为失败（独立于扣库存事务，避免被回滚吞掉）
            if (orderId != null) {
                try {
                    orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                            .eq(Order::getId, orderId)
                            .set(Order::getStatus, 3)
                            .set(Order::getUpdateTime, new Date()));
                } catch (Exception ignored) {
                    log.warn("标记订单失败状态异常 orderId={}", orderId, ignored);
                }
            }
            channel.basicNack(tag, false, false);
        } else {
            log.warn("下单消息消费失败，重投一次。message={}", raw, e);
            channel.basicNack(tag, false, true);
        }
    }
}
