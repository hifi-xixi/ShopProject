package com.ecommerce.mq;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ecommerce.entity.MessageRecord;
import com.ecommerce.mapper.MessageRecordMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Date;
import java.util.List;

/**
 * 本地消息表重发任务（企业级可靠性兜底）
 *
 * <p>每隔 5s 扫一次"待发送且到重试时间"的消息重新投递。因为重投可能导致下游重复消费，
 * 所以下游消费逻辑都做了幂等（订单状态闸、回补标记、优惠券使用状态），重复投递是安全的。</p>
 */
@Slf4j
@Component
public class MessageResendTask {

    private static final int MAX_RETRY = 8;

    private final MessageRecordMapper recordMapper;
    private final MqMessageSender sender;

    public MessageResendTask(MessageRecordMapper recordMapper, MqMessageSender sender) {
        this.recordMapper = recordMapper;
        this.sender = sender;
    }

    @Scheduled(fixedDelay = 5000)
    public void resendPending() {
        List<MessageRecord> list = recordMapper.selectList(new LambdaQueryWrapper<MessageRecord>()
                .eq(MessageRecord::getStatus, 0)
                .le(MessageRecord::getNextRetryTime, new Date())
                .lt(MessageRecord::getRetryCount, MAX_RETRY)
                .orderByAsc(MessageRecord::getId)
                .last("LIMIT 50"));
        for (MessageRecord rec : list) {
            try {
                sender.doSend(rec.getId());
            } catch (Exception e) {
                log.error("定时重发消息异常 id={}", rec.getId(), e);
            }
        }
    }
}
