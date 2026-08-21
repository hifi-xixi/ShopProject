package com.ecommerce.listener;

import com.ecommerce.config.RabbitConfig;
import com.ecommerce.service.IOrderConsumeService;
import com.rabbitmq.client.Channel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 回补库存消息消费者（shop-product 拥有库存表）
 *
 * <p>消费 shop-order 在订单取消/超时关单时投递的 order.restock 消息，按订单明细把库存加回。
 * 幂等由 {@link IOrderConsumeService#restock} 里的 restock_status 标记保证，重复投递不会重复加库存。</p>
 */
@Slf4j
@Component
public class RestockMqListener {

    private final IOrderConsumeService orderConsumeService;

    public RestockMqListener(IOrderConsumeService orderConsumeService) {
        this.orderConsumeService = orderConsumeService;
    }

    @RabbitListener(queues = RabbitConfig.QUEUE_RESTOCK)
    public void onRestock(String message, Message msg, Channel channel,
                          @Header(AmqpHeaders.DELIVERY_TAG) long tag) throws IOException {
        Long orderId = null;
        try {
            orderId = Long.valueOf(message.trim());
            orderConsumeService.restock(orderId);
            channel.basicAck(tag, false);
            log.info("MQ 消费成功 [order.restock] orderId={}", orderId);
        } catch (Exception e) {
            // 首次失败重投一次，已重投过则丢弃（回补逻辑幂等，重投安全）
            boolean redelivered = msg.getMessageProperties().getRedelivered();
            if (redelivered) {
                log.error("回补库存消息消费失败且已重投过，丢弃消息。message={}", message, e);
                channel.basicNack(tag, false, false);
            } else {
                log.warn("回补库存消息消费失败，重投一次。message={}", message, e);
                channel.basicNack(tag, false, true);
            }
        }
    }
}
