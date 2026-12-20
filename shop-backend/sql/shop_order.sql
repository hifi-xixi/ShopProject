-- =====================================================================
-- 电商平台 · 订单 建表
-- 在已有库 shop_platform 中执行（整个文件一次跑完即可）
-- 说明：本脚本包含当前全部字段，适合全新初始化；老库升级请执行
--       shop_order_upgrade.sql（优惠券/回补字段）与 order_add_pay.sql（支付字段）。
-- =====================================================================

-- ---------------------------------------------------------------
-- 1. 订单表
--    下单先落「待处理」订单，库存扣减由 MQ 消费端异步做。
--    收货人字段是下单时刻的快照，地址后续修改不影响历史订单。
-- ---------------------------------------------------------------
DROP TABLE IF EXISTS t_order;
CREATE TABLE t_order (
    id               BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    order_no         VARCHAR(32)   NOT NULL COMMENT '订单号(对外展示/查询)',
    uid              BIGINT        NOT NULL COMMENT '下单用户id',
    address_id       BIGINT        DEFAULT NULL COMMENT '收货地址id',
    receiver_name    VARCHAR(32)   DEFAULT NULL COMMENT '收货人姓名(快照)',
    receiver_phone   VARCHAR(20)   DEFAULT NULL COMMENT '收货人电话(快照)',
    receiver_address VARCHAR(256)  DEFAULT NULL COMMENT '完整收货地址(快照)',
    total_amount     DECIMAL(10,2) DEFAULT 0 COMMENT '订单总金额',
    status           INT           DEFAULT 1 COMMENT '1 待处理 2 已确认(库存扣减完成) 3 下单失败(库存不足)',
    pay_status       INT           DEFAULT 0 COMMENT '支付状态：0 未支付 1 支付中 2 已支付 3 已关闭',
    trade_no         VARCHAR(64)   DEFAULT NULL COMMENT '支付宝交易号',
    pay_time         DATETIME      DEFAULT NULL COMMENT '支付完成时间',
    coupon_id        BIGINT        DEFAULT NULL COMMENT '下单使用的用户券id(t_user_coupon.id)，NULL=未用券',
    discount_amount  DECIMAL(10,2) DEFAULT 0 COMMENT '优惠券抵扣金额',
    restock_status   INT           DEFAULT 0 COMMENT '库存回补标记：0 未回补 1 已回补',
    create_time      DATETIME      DEFAULT NULL,
    update_time      DATETIME      DEFAULT NULL,
    yl1              VARCHAR(32),
    yl2              VARCHAR(32),
    UNIQUE KEY uk_order_no (order_no),
    KEY idx_uid (uid),
    KEY idx_uid_pay (uid, pay_status, id),
    KEY idx_pay_update (pay_status, update_time)
) COMMENT '订单';

-- ---------------------------------------------------------------
-- 2. 订单明细表（商品信息快照）
-- ---------------------------------------------------------------
DROP TABLE IF EXISTS t_order_item;
CREATE TABLE t_order_item (
    id           BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    order_id     BIGINT        NOT NULL COMMENT '所属订单id',
    psid         BIGINT        NOT NULL COMMENT 'SKU id(扣库存用)',
    product_id   BIGINT        DEFAULT NULL COMMENT '商品SPU id',
    product_name VARCHAR(64)   DEFAULT NULL COMMENT '商品名称(快照)',
    product_img  VARCHAR(256)  DEFAULT NULL COMMENT '商品图片(快照)',
    attrs_text   VARCHAR(256)  DEFAULT NULL COMMENT '规格文案(快照)',
    price        DECIMAL(10,2) DEFAULT 0 COMMENT '成交单价(快照)',
    cnt          INT           DEFAULT 1 COMMENT '数量',
    subtotal     DECIMAL(10,2) DEFAULT 0 COMMENT '小计',
    create_time  DATETIME      DEFAULT NULL,
    yl1          VARCHAR(32),
    KEY idx_order (order_id)
) COMMENT '订单明细';

-- ---------------------------------------------------------------
-- 3. 事务性发件箱（本地消息表）
-- ---------------------------------------------------------------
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
