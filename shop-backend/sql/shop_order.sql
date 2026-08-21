-- =====================================================================
-- 电商平台 · 订单 建表
-- 在已有库 shop_platform 中执行（整个文件一次跑完即可）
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
    receiver_phone   CHAR(11)      DEFAULT NULL COMMENT '收货人电话(快照)',
    receiver_address VARCHAR(256)  DEFAULT NULL COMMENT '完整收货地址(快照)',
    total_amount     DECIMAL(10,2) DEFAULT 0 COMMENT '订单总金额',
    status           INT           DEFAULT 1 COMMENT '1 待处理 2 已确认(库存扣减完成) 3 下单失败(库存不足)',
    pay_status       INT           DEFAULT 0 COMMENT '支付状态：0 未支付 1 支付中 2 已支付 3 已关闭',
    trade_no         VARCHAR(64)   DEFAULT NULL COMMENT '支付宝交易号',
    pay_time         DATETIME      DEFAULT NULL COMMENT '支付完成时间',
    create_time      DATETIME      DEFAULT NULL,
    update_time      DATETIME      DEFAULT NULL,
    yl1              VARCHAR(32),
    yl2              VARCHAR(32),
    UNIQUE KEY uk_order_no (order_no),
    KEY idx_uid (uid)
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
