-- =====================================================================
-- 电商平台 · 秒杀模块 建表脚本（在已有库 shop_platform 中执行一次即可）
-- 含 t_kill_activity / t_kill_stock / t_kill_order / t_message_record(幂等复用)
-- 命名统一用 kill（非 skill）
-- =====================================================================

DROP TABLE IF EXISTS t_kill_activity;
CREATE TABLE t_kill_activity (
    activity_id      BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '秒杀活动id',
    activity_name    VARCHAR(64)   NOT NULL COMMENT '活动名称',
    product_stock_id BIGINT        NOT NULL COMMENT '关联SKU(t_product_stock.psid)',
    kill_price       DECIMAL(10,2) NOT NULL COMMENT '秒杀价(单价)',
    kill_count       INT           NOT NULL COMMENT '秒杀库存总数',
    limit_count      INT           DEFAULT 1 COMMENT '每人限购数',
    start_time       DATETIME      NOT NULL COMMENT '活动开始时间',
    end_time         DATETIME      NOT NULL COMMENT '活动结束时间',
    activity_status  INT           DEFAULT 0 COMMENT '0未开始 1进行中 2已结束 3已完结',
    create_time      DATETIME      DEFAULT NULL,
    update_time      DATETIME      DEFAULT NULL,
    yl1              VARCHAR(32),
    yl2              VARCHAR(32),
    KEY idx_status_time (activity_status, start_time, end_time)
) COMMENT '秒杀活动';

DROP TABLE IF EXISTS t_kill_stock;
CREATE TABLE t_kill_stock (
    id           BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    activity_id  BIGINT NOT NULL COMMENT '活动id',
    stock_total  INT    DEFAULT 0 COMMENT '秒杀剩余库存',
    create_time  DATETIME DEFAULT NULL,
    update_time  DATETIME DEFAULT NULL,
    yl1          VARCHAR(32),
    yl2          VARCHAR(32),
    UNIQUE KEY uk_activity (activity_id)
) COMMENT '秒杀库存';

DROP TABLE IF EXISTS t_kill_order;
CREATE TABLE t_kill_order (
    order_id        BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '订单id(即对外展示的秒杀订单号)',
    activity_id     BIGINT        NOT NULL COMMENT '活动id',
    product_count   INT           DEFAULT 1 COMMENT '购买数量',
    user_id         BIGINT        NOT NULL COMMENT '用户id',
    total_price     DECIMAL(10,2) DEFAULT 0 COMMENT '实付金额',
    discount        DECIMAL(10,2) DEFAULT 0 COMMENT '优惠抵扣',
    order_status    INT           DEFAULT 0 COMMENT '0待支付 1已支付 2已关闭 3已取消',
    pay_type        INT           DEFAULT NULL COMMENT '支付方式(预留)',
    pay_no          VARCHAR(64)   DEFAULT NULL COMMENT '支付流水号(预留)',
    receive_name    VARCHAR(32)   DEFAULT NULL COMMENT '收货人(快照)',
    receive_phone   CHAR(11)      DEFAULT NULL COMMENT '收货电话(快照)',
    receive_address VARCHAR(256)  DEFAULT NULL COMMENT '收货地址(快照)',
    coupon_id       BIGINT        DEFAULT NULL COMMENT '使用的用户券id(t_user_coupon.id，预留)',
    create_time     DATETIME      DEFAULT NULL,
    update_time     DATETIME      DEFAULT NULL,
    yl1             VARCHAR(32),
    yl2             VARCHAR(32),
    UNIQUE KEY uk_activity_user (activity_id, user_id),
    KEY idx_user (user_id),
    KEY idx_status (order_status)
) COMMENT '秒杀订单';

-- 事务性发件箱（shop-order 若已建则幂等跳过）
CREATE TABLE IF NOT EXISTS t_message_record (
    id              BIGINT PRIMARY KEY AUTO_INCREMENT,
    exchange_name   VARCHAR(64)  NOT NULL,
    routing_key     VARCHAR(64)  NOT NULL,
    payload         VARCHAR(512) NOT NULL,
    status          INT          DEFAULT 0 COMMENT '0待发送/待确认 1已确认 2重试超限',
    retry_count     INT          DEFAULT 0,
    next_retry_time DATETIME     DEFAULT NULL,
    create_time     DATETIME     DEFAULT NULL,
    update_time     DATETIME     DEFAULT NULL,
    KEY idx_status_time (status, next_retry_time)
) COMMENT 'MQ消息本地记录表(事务性发件箱)';
