package com.ecommerce.config;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.core.RabbitTemplate.ConfirmCallback;
import org.springframework.amqp.rabbit.core.RabbitTemplate.ReturnsCallback;
import org.springframework.stereotype.Component;

/**
 * 生产消息的可靠性投递（通用回调）
 *
 * <p>把确认回调、return 回调挂到全局 RabbitTemplate 上，之后每次发消息：
 * <ul>
 *   <li><b>confirm</b>：MQ 交换机收到消息后回执。ack=true 表示已经进交换机；ack=false 表示交换机拒收，要记日志/补偿。</li>
 *   <li><b>return</b>：交换机找不到能匹配路由键的队列时回执（mandatory=true 才触发），消息被退回，要记日志/补偿。</li>
 * </ul>
 * 注意：交换机 ack 只代表"到了交换机"，不代表"进了队列"；要保证队列级投递靠 return + 消费端手动确认兜底。</p>
 */
@Slf4j
@Component
public class RabbitConfirmConfig implements ConfirmCallback, ReturnsCallback {

    private final RabbitTemplate rabbitTemplate;

    public RabbitConfirmConfig(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    /** 启动后把本类挂成 RabbitTemplate 的全局回调 */
    @PostConstruct
    public void init() {
        rabbitTemplate.setConfirmCallback(this);
        rabbitTemplate.setReturnsCallback(this);
    }

    /**
     * 交换机确认回调：每发一条消息，MQ 都会回一次
     */
    @Override
    public void confirm(CorrelationData correlationData, boolean ack, String cause) {
        String id = correlationData == null ? "null" : correlationData.getId();
        if (ack) {
            log.info("MQ 已确认收到消息，messageId={}", id);
        } else {
            // 交换机拒收（如路由键不存在）：需要人工介入/补偿重发
            log.error("MQ 确认失败，messageId={}，cause={}", id, cause);
        }
    }

    /**
     * 队列级 return 回调：交换机没找到任何匹配的队列
     */
    @Override
    public void returnedMessage(ReturnedMessage returned) {
        log.error("消息无法路由到队列，exchange={}，routingKey={}，replyCode={}，replyText={}",
                returned.getExchange(), returned.getRoutingKey(),
                returned.getReplyCode(), returned.getReplyText());
    }
}
