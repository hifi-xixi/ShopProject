-- =====================================================================
-- 电商平台 · 订单模块补齐（在已有库 shop_platform 中执行，一次跑完）
-- 1. t_order 增加：优惠券抵扣、库存回补标记
-- 2. 新建本地消息表 t_message_record（事务性发件箱，企业级 MQ 可靠性）
-- 说明：必须在重启 shop-order / shop-product 之前执行，
--       否则实体新增字段对应不到列，MyBatis-Plus 查询会报错。
-- =====================================================================

-- 1) 下单使用的优惠券：记录用户券 id（t_user_coupon.id），NULL = 未用券
ALTER TABLE t_order
    ADD COLUMN coupon_id BIGINT DEFAULT NULL COMMENT '下单使用的用户券id(t_user_coupon.id)，NULL=未用券' AFTER pay_time;

-- 2) 优惠券抵扣金额
ALTER TABLE t_order
    ADD COLUMN discount_amount DECIMAL(10,2) DEFAULT 0 COMMENT '优惠券抵扣金额' AFTER coupon_id;

-- 3) 库存回补标记：0 未回补 1 已回补（配合 order.restock 消息做幂等，防止重复加库存）
ALTER TABLE t_order
    ADD COLUMN restock_status INT DEFAULT 0 COMMENT '库存回补标记：0 未回补 1 已回补' AFTER discount_amount;

-- 4) 本地消息表（事务性发件箱）：业务数据与消息记录同事务落库，事务提交后再投递
CREATE TABLE IF NOT EXISTS t_message_record (
    id              BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键(同时作为 MQ CorrelationData id)',
    exchange_name   VARCHAR(64)  NOT NULL COMMENT '交换机名',
    routing_key     VARCHAR(64)  NOT NULL COMMENT '路由键',
    payload         VARCHAR(512) NOT NULL COMMENT '消息体',
    status          INT          DEFAULT 0 COMMENT '0 待发送/待确认 1 已确认 2 重试超限失败',
    retry_count     INT          DEFAULT 0 COMMENT '已重试次数',
    next_retry_time DATETIME     DEFAULT NULL COMMENT '下次可重试时间',
    create_time     DATETIME     DEFAULT NULL,
    update_time     DATETIME     DEFAULT NULL,
    KEY idx_status_time (status, next_retry_time)
) COMMENT 'MQ消息本地记录表(事务性发件箱)';
