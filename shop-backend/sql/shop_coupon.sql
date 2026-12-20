-- =====================================================================
-- 电商平台 · 优惠券模板 + 用户持券 建表脚本
-- 在已有库 shop_platform 中执行（幂等，不会删除已有数据）
-- 执行时建议指定 utf8mb4：mysql --default-character-set=utf8mb4 ...
-- =====================================================================

-- ---------------------------------------------------------------
-- 优惠券模板表（对应实体 com.ecommerce.entity.Coupon）
-- total = -1 表示不限量
-- ---------------------------------------------------------------
CREATE TABLE IF NOT EXISTS t_coupon (
    cid              BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '优惠券模板id',
    name             VARCHAR(64)   NOT NULL COMMENT '券名称',
    coupon_photo     VARCHAR(512)  DEFAULT NULL COMMENT '券图片（七牛 key）',
    coupon_type      INT           DEFAULT 1 COMMENT '1 无门槛 2 满减 3 折扣',
    publish_type     INT           DEFAULT 1 COMMENT '发放主体：1 平台 2 商铺',
    publish_id       BIGINT        DEFAULT 0 COMMENT '发放单位编号',
    grant_type       INT           DEFAULT 2 COMMENT '领取方式：1 自动发放 2 手动获取',
    grant_scene      INT           DEFAULT 0 COMMENT '发放场景：0 无 1 新人注册 2 连续登录奖励',
    condition_price  DECIMAL(10,2) DEFAULT 0 COMMENT '满减门槛',
    discount_value   DECIMAL(10,2) DEFAULT 0 COMMENT '优惠值：满减=金额，折扣=折数(95=9.5折)',
    valid_type       INT           DEFAULT 1 COMMENT '有效期类型：1 固定时间段 2 领取后N天',
    valid_start      DATETIME      DEFAULT NULL COMMENT '固定时间段-开始',
    valid_end        DATETIME      DEFAULT NULL COMMENT '固定时间段-结束',
    valid_days       INT           DEFAULT NULL COMMENT '领取后有效天数',
    total            INT           DEFAULT -1 COMMENT '发放总数，-1 表示无限',
    send_count       INT           DEFAULT 0 COMMENT '已发放数量',
    limit_count      INT           DEFAULT 1 COMMENT '每人限领数量',
    status           INT           DEFAULT 1 COMMENT '1 上架 2 下架',
    create_time      DATETIME      DEFAULT NULL,
    update_time      DATETIME      DEFAULT NULL,
    yl1              VARCHAR(32),
    yl2              VARCHAR(32),
    yl3              VARCHAR(32),
    yl4              VARCHAR(32),
    KEY idx_grant (grant_type, grant_scene, status)
) COMMENT '优惠券模板';

-- ---------------------------------------------------------------
-- 用户持券表（对应实体 com.ecommerce.entity.UserCoupon）
-- 唯一键 (uid, cid) 是"同一用户同一张券只能领一次"的数据库兜底
-- ---------------------------------------------------------------
CREATE TABLE IF NOT EXISTS t_user_coupon (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    uid         BIGINT      NOT NULL COMMENT '归属用户id',
    cid         BIGINT      NOT NULL COMMENT '优惠券模板id',
    get_time    DATETIME    DEFAULT NULL COMMENT '领取时间',
    valid_start DATETIME    DEFAULT NULL COMMENT '生效时间',
    valid_end   DATETIME    DEFAULT NULL COMMENT '失效时间',
    use_status  INT         DEFAULT 1 COMMENT '使用状态：1 未使用 2 已使用 3 作废',
    order_id    VARCHAR(64) DEFAULT NULL COMMENT '使用该券的订单号',
    create_time DATETIME    DEFAULT NULL,
    update_time DATETIME    DEFAULT NULL,
    yl1         VARCHAR(32),
    yl2         VARCHAR(32),
    UNIQUE KEY uk_uid_cid (uid, cid),
    KEY idx_status_end (use_status, valid_end)
) COMMENT '用户持有的优惠券';

-- ---------------------------------------------------------------
-- 示例券模板（与 shop_category.sql 中给 uid=3 发券的 cid 3~6 对应）
-- 使用 INSERT IGNORE + 固定 cid，重复执行不会产生重复数据
-- ---------------------------------------------------------------
INSERT IGNORE INTO t_coupon
(cid, name, coupon_photo, coupon_type, publish_type, publish_id, grant_type, grant_scene,
 condition_price, discount_value, valid_type, valid_start, valid_end, valid_days,
 total, send_count, limit_count, status, create_time, update_time) VALUES
(1, '新人专享券（满100减20）', NULL, 2, 1, 0, 1, 1,
 100.00, 20.00, 1, DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_ADD(NOW(), INTERVAL 365 DAY), NULL,
 -1, 0, 1, 1, NOW(), NOW()),
(2, '连续登录7天奖励券（满200减50）', NULL, 2, 1, 0, 1, 2,
 200.00, 50.00, 1, DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_ADD(NOW(), INTERVAL 365 DAY), NULL,
 -1, 0, 1, 1, NOW(), NOW()),
(3, '无门槛5元券', NULL, 1, 1, 0, 2, 0,
 0.00, 5.00, 1, DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_ADD(NOW(), INTERVAL 365 DAY), NULL,
 1000, 0, 1, 1, NOW(), NOW()),
(4, '满100减15券', NULL, 2, 1, 0, 2, 0,
 100.00, 15.00, 1, DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_ADD(NOW(), INTERVAL 365 DAY), NULL,
 1000, 0, 1, 1, NOW(), NOW()),
(5, '全场9折券', NULL, 3, 1, 0, 2, 0,
 0.00, 90.00, 1, DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_ADD(NOW(), INTERVAL 365 DAY), NULL,
 1000, 0, 1, 1, NOW(), NOW()),
(6, '满200减30券', NULL, 2, 1, 0, 2, 0,
 200.00, 30.00, 1, DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_ADD(NOW(), INTERVAL 365 DAY), NULL,
 500, 0, 1, 1, NOW(), NOW());
