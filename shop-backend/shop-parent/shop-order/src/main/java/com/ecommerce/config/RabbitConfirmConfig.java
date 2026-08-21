package com.ecommerce.config;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ecommerce.entity.MessageRecord;
import com.ecommerce.mapper.MessageRecordMapper;
import com.ecommerce.mq.MqMessageSender;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.core.RabbitTemplate.ConfirmCallback;
import org.springframework.amqp.rabbit.core.RabbitTemplate.ReturnsCallback;
import org.springframework.stereotype.Component;

import java.util.Date;

/**
 * 生产消息的可靠性投递（通用回调）
 *
 * <p>把确认回调、return 回调挂到全局 RabbitTemplate 上。所有业务消息都走事务性发件箱
 * （CorrelationData id = t_message_record 主键），收到 ack 就把消息置为"已确认"，
 * 收到 nack 就交给发件箱退避重发；return（路由不到队列）同样记日志并交由重发兜底。</p>
 */
@Slf4j
@Component
public class RabbitConfirmConfig implements ConfirmCallback, ReturnsCallback {

    private final RabbitTemplate rabbitTemplate;
    private final MessageRecordMapper recordMapper;
    private final MqMessageSender messageSender;

    public RabbitConfirmConfig(RabbitTemplate rabbitTemplate,
                               MessageRecordMapper recordMapper,
                               MqMessageSender messageSender) {
        this.rabbitTemplate = rabbitTemplate;
        this.recordMapper = recordMapper;
        this.messageSender = messageSender;
    }

    /** 启动后把本类挂成 RabbitTemplate 的全局回调 */
    @PostConstruct
    public void init() {
        rabbitTemplate.setConfirmCallback(this);
        rabbitTemplate.setReturnsCallback(this);
    }

    @Override
    public void confirm(CorrelationData correlationData, boolean ack, String cause) {
        String id = correlationData == null ? null : correlationData.getId();
        // 非本地消息表 id（纯数字之外的 id，理论上本服务不会出现），只记日志
        if (id == null || !id.matches("\\d+")) {
            if (ack) {
                log.info("MQ 已确认收到消息，messageId={}", id);
            } else {
                log.error("MQ 确认失败，messageId={}，cause={}", id, cause);
            }
            return;
        }
        Long recId = Long.valueOf(id);
        MessageRecord rec = recordMapper.selectById(recId);
        if (rec == null) {
            return;
        }
        if (ack) {
            recordMapper.update(null, new LambdaUpdateWrapper<MessageRecord>()
                    .eq(MessageRecord::getId, recId)
                    .eq(MessageRecord::getStatus, 0)
                    .set(MessageRecord::getStatus, 1)
                    .set(MessageRecord::getUpdateTime, new Date()));
            log.info("MQ 消息确认成功 id={}，exchange={}，routingKey={}",
                    recId, rec.getExchangeName(), rec.getRoutingKey());
        } else {
            log.error("MQ 确认失败 id={}，cause={}，进入退避重试", recId, cause);
            messageSender.retryLater(recId, "nack:" + cause);
        }
    }

    @Override
    public void returnedMessage(ReturnedMessage returned) {
        log.error("MQ 消息无法路由到队列，exchange={}，routingKey={}，replyCode={}，replyText={}",
                returned.getExchange(), returned.getRoutingKey(),
                returned.getReplyCode(), returned.getReplyText());
    }
}
