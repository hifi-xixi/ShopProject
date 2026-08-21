package com.ecommerce.mq;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ecommerce.entity.MessageRecord;
import com.ecommerce.mapper.MessageRecordMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Date;

/**
 * 事务性发件箱发送器
 *
 * <p><b>可靠性投递 - 上游确保消息到 MQ</b>：发消息不再"发出即忘"，而是
 * 先与业务数据同事务落一条 {@link MessageRecord}，事务提交后再投递；</p>
 * <ul>
 *   <li><b>发送成功</b>：等 RabbitMQ 的 publisher-confirm 回调（ack）把状态置为"已确认"。</li>
 *   <li><b>发送异常 / 收到 nack / 一直没确认</b>：记录保持"待发送"，由 {@link MessageResendTask}
 *       定时扫描重发，重试超限才标记失败，避免消息丢失。</li>
 * </ul>
 */
@Slf4j
@Component
public class MqMessageSender {

    /** 最大重试次数，超过则标记失败，交由人工/日志排查 */
    private static final int MAX_RETRY = 8;

    /** 重试基础间隔：30s，按次数线性退避（30s、60s、90s…） */
    private static final long RETRY_DELAY_MS = 30_000;

    private final MessageRecordMapper recordMapper;
    private final RabbitTemplate rabbitTemplate;

    public MqMessageSender(MessageRecordMapper recordMapper, RabbitTemplate rabbitTemplate) {
        this.recordMapper = recordMapper;
        this.rabbitTemplate = rabbitTemplate;
    }

    /**
     * 记录消息并投递：必须在业务事务内调用（与业务数据同事务落库）。
     * 事务提交后才会真正发送，避免"消息先到、数据未提交"的问题。
     */
    public void send(String exchange, String routingKey, String payload) {
        Date now = new Date();
        MessageRecord rec = new MessageRecord();
        rec.setExchangeName(exchange);
        rec.setRoutingKey(routingKey);
        rec.setPayload(payload);
        rec.setStatus(0);
        rec.setRetryCount(0);
        // 首投后给 30s 确认窗口，确认正常到达前不让定时任务立刻重发
        rec.setNextRetryTime(new Date(now.getTime() + RETRY_DELAY_MS));
        rec.setCreateTime(now);
        rec.setUpdateTime(now);
        recordMapper.insert(rec);

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    doSend(rec.getId());
                }
            });
        } else {
            // 无事务上下文（如补偿逻辑里非事务调用），直接投递
            doSend(rec.getId());
        }
    }

    /**
     * 投递一条消息：发送成功则把下次重试时间推到 30s 后（等确认回调）；
     * 发送抛异常（如连接问题）则走退避重试，由定时任务兜底。
     */
    public void doSend(Long id) {
        MessageRecord rec = recordMapper.selectById(id);
        if (rec == null || rec.getStatus() == null || rec.getStatus() != 0) {
            return;
        }
        try {
            CorrelationData cd = new CorrelationData(String.valueOf(id));
            rabbitTemplate.convertAndSend(rec.getExchangeName(), rec.getRoutingKey(), rec.getPayload(), cd);
            // 发送成功不等确认；先把下次重试时间推到 30s 后，避免定时任务紧跟着重复投递
            recordMapper.update(null, new LambdaUpdateWrapper<MessageRecord>()
                    .eq(MessageRecord::getId, id)
                    .eq(MessageRecord::getStatus, 0)
                    .set(MessageRecord::getNextRetryTime, new Date(System.currentTimeMillis() + RETRY_DELAY_MS))
                    .set(MessageRecord::getUpdateTime, new Date()));
        } catch (Exception e) {
            log.error("MQ 消息投递异常 id={}, exchange={}, routingKey={}",
                    id, rec.getExchangeName(), rec.getRoutingKey(), e);
            retryLater(id, "投递异常");
        }
    }

    /**
     * 确认回调(nack)或投递异常时调用：超过最大重试标记失败，否则退避后等定时任务重发。
     */
    public void retryLater(Long id, String reason) {
        MessageRecord rec = recordMapper.selectById(id);
        if (rec == null || rec.getStatus() == null || rec.getStatus() != 0) {
            return;
        }
        int retry = (rec.getRetryCount() == null ? 0 : rec.getRetryCount()) + 1;
        if (retry >= MAX_RETRY) {
            recordMapper.update(null, new LambdaUpdateWrapper<MessageRecord>()
                    .eq(MessageRecord::getId, id)
                    .eq(MessageRecord::getStatus, 0)
                    .set(MessageRecord::getStatus, 2)
                    .set(MessageRecord::getRetryCount, retry)
                    .set(MessageRecord::getUpdateTime, new Date()));
            log.error("MQ 消息重试超限，标记失败 id={}, reason={}", id, reason);
        } else {
            recordMapper.update(null, new LambdaUpdateWrapper<MessageRecord>()
                    .eq(MessageRecord::getId, id)
                    .eq(MessageRecord::getStatus, 0)
                    .set(MessageRecord::getRetryCount, retry)
                    .set(MessageRecord::getNextRetryTime, new Date(System.currentTimeMillis() + RETRY_DELAY_MS * retry))
                    .set(MessageRecord::getUpdateTime, new Date()));
        }
    }
}
