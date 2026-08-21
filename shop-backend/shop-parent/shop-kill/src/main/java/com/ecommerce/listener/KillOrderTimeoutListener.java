package com.ecommerce.listener;

import com.ecommerce.config.RabbitConfig;
import com.ecommerce.service.IKillService;
import com.rabbitmq.client.Channel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 秒杀订单超时未支付处理（延迟队列消费端）
 *
 * <p>下单时把订单 id 投进延迟队列（TTL 5 分钟），消息过期后变成死信进入
 * {@code queue.kill.timeout}，由这里消费。此时距下单已满 5 分钟：</p>
 * <ul>
 *   <li><b>已支付 / 已关闭</b>（order_status=1/2/3）→ 什么都不做（原子闸幂等）。</li>
 *   <li><b>仍待支付</b>（order_status=0）→ 关单（=2）并回补秒杀库存、释放幂等标记。</li>
 * </ul>
 * 手动确认：消费成功才 ack；失败首次重投一次，已重投过则丢弃，防死循环。
 */
@Slf4j
@Component
public class KillOrderTimeoutListener {

    private final IKillService killService;

    public KillOrderTimeoutListener(IKillService killService) {
        this.killService = killService;
    }

    @RabbitListener(queues = RabbitConfig.QUEUE_TIMEOUT)
    public void onTimeout(String message, Message msg, Channel channel,
                          @Header(AmqpHeaders.DELIVERY_TAG) long tag) throws IOException {
        Long orderId = null;
        try {
            orderId = Long.valueOf(message.trim());
            killService.closeTimeoutOrder(orderId);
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
            log.error("秒杀超时关单消息消费失败且已重投过，丢弃消息。message={}", raw, e);
            channel.basicNack(tag, false, false);
        } else {
            log.warn("秒杀超时关单消息消费失败，重投一次。message={}", raw, e);
            channel.basicNack(tag, false, true);
        }
    }
}
