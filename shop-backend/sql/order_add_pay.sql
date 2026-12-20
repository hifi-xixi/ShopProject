-- =====================================================================
-- 电商平台 · 订单表新增支付宝支付字段
-- 在已有库 shop_platform 中执行，只需执行一次（非幂等：列已存在时会报 Duplicate column，可忽略）
-- =====================================================================

-- 支付状态：0 未支付 1 支付中 2 已支付 3 已关闭
ALTER TABLE t_order
    ADD COLUMN pay_status INT DEFAULT 0 COMMENT '支付状态：0 未支付 1 支付中 2 已支付 3 已关闭' AFTER status;

-- 支付宝交易号：异步通知/主动查询写入，用于对账
ALTER TABLE t_order
    ADD COLUMN trade_no VARCHAR(64) DEFAULT NULL COMMENT '支付宝交易号' AFTER pay_status;

-- 支付完成时间
ALTER TABLE t_order
    ADD COLUMN pay_time DATETIME DEFAULT NULL COMMENT '支付完成时间' AFTER trade_no;

-- 已有订单默认视为未支付（存量数据安全）
UPDATE t_order SET pay_status = 0 WHERE pay_status IS NULL;
