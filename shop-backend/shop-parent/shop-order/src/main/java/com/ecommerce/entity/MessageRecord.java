package com.ecommerce.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;

/**
 * MQ 消息本地记录（事务性发件箱），对应表 t_message_record
 *
 * <p>业务数据与消息记录在同一数据库事务里落库，事务提交后再投递消息，
 * 消息的确认/失败状态回写这张表，由定时任务兜底重发，保证"业务成功则消息必达"。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_message_record")
public class MessageRecord {

    /** 主键，同时作为 RabbitMQ 的 CorrelationData id，确认回调靠它回写状态 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 目标交换机 */
    private String exchangeName;

    /** 路由键 */
    private String routingKey;

    /** 消息体（订单 id / 用户券 id 等） */
    private String payload;

    /** 状态：0 待发送/待确认 1 已确认 2 重试超限失败 */
    private Integer status;

    /** 已重试次数 */
    private Integer retryCount;

    /** 下次可重试时间（退避，避免定时任务死循环重发） */
    private Date nextRetryTime;

    /** 创建时间 */
    private Date createTime;

    /** 更新时间 */
    private Date updateTime;
}
