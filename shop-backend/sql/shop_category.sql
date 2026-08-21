-- =====================================================================
-- 电商平台 · 补全缺失表 + 测试数据
-- 背景：shop_product.sql 里有一段 `create database` 语法碎片，导致 t_category
--       当时没建出来（首页类目树接口直接 500）。本脚本一次补全：
--   1. 补建 t_category（与实体 Category 完全对应）
--   2. 类目测试数据：三级树（手机→智能手机→国产手机…）
--   3. 把商品 4/5 从一级类目"数码"改挂到叶子类目（文档要求商品属于叶子类目）
--   4. 给现有用户 uid=3 发放几张当前可用的手动券（t_user_coupon 为空，方便测"我的优惠券/结算用券"）
-- 在 shop_platform 库执行一次即可；重复执行安全（类目 DROP 重建、用户券按唯一键跳过）。
-- 执行时务必指定 utf8mb4：mysql --default-character-set=utf8mb4 ...
-- =====================================================================

-- ---------------------------------------------------------------
-- 1. 类目表（补建缺失的表）
-- ---------------------------------------------------------------
DROP TABLE IF EXISTS t_category;
CREATE TABLE t_category (
    cid         BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '类目id',
    cname       VARCHAR(32)  NOT NULL COMMENT '类目名称',
    clevel      INT          DEFAULT 1 COMMENT '层级：1 一级 2 二级 3 三级',
    pid         BIGINT       DEFAULT 0 COMMENT '父级类目id，根类目=0',
    create_time DATETIME     DEFAULT NULL,
    update_time DATETIME     DEFAULT NULL,
    yl1         VARCHAR(32),
    yl2         VARCHAR(32)
) COMMENT '商品类目';

-- ---------------------------------------------------------------
-- 2. 类目测试数据（三级树）
-- ---------------------------------------------------------------
INSERT INTO t_category (cid, cname, clevel, pid, create_time, update_time) VALUES
-- 一级
(1,   '手机',     1, 0,  NOW(), NOW()),
(2,   '数码',     1, 0,  NOW(), NOW()),
(3,   '服饰',     1, 0,  NOW(), NOW()),
-- 二级
(10,  '智能手机', 2, 1,  NOW(), NOW()),
(11,  '平板电脑', 2, 1,  NOW(), NOW()),
(20,  '耳机音箱', 2, 2,  NOW(), NOW()),
(21,  '键盘外设', 2, 2,  NOW(), NOW()),
(22,  '智能穿戴', 2, 2,  NOW(), NOW()),
(30,  '男装',     2, 3,  NOW(), NOW()),
-- 三级（演示三级树递归：手机→智能手机→国产手机 / 学习平板）
(100, '国产手机', 3, 10, NOW(), NOW()),
(110, '学习平板', 3, 11, NOW(), NOW());

-- ---------------------------------------------------------------
-- 3. 商品改挂到叶子类目（文档要求商品属于叶子类目）
--    机械键盘 K87 → 键盘外设(21)；智能手环 6 → 智能穿戴(22)
-- ---------------------------------------------------------------
UPDATE t_product SET category_id = 21, category_name = '键盘外设', update_time = NOW() WHERE pid = 4;
UPDATE t_product SET category_id = 22, category_name = '智能穿戴', update_time = NOW() WHERE pid = 5;

-- ---------------------------------------------------------------
-- 4. 给现有用户(uid=3)发放几张可用券（t_user_coupon 目前为空）
--    有效期快照从券模板取（3/4/5/6 都是固定时间段、当前均在有效期内）。
--    用 NOT EXISTS 按唯一键(uid,cid)去重，重复执行不会重复发。
-- ---------------------------------------------------------------
INSERT INTO t_user_coupon (uid, cid, get_time, valid_start, valid_end, use_status, create_time, update_time)
SELECT 3, cid, NOW(),
       COALESCE(valid_start, NOW()),
       COALESCE(valid_end, DATE_ADD(NOW(), INTERVAL IFNULL(valid_days, 0) DAY)),
       1, NOW(), NOW()
FROM t_coupon
WHERE cid IN (3, 4, 5, 6)
  AND NOT EXISTS (SELECT 1 FROM t_user_coupon uc WHERE uc.uid = 3 AND uc.cid = t_coupon.cid);

-- 校验：uid=3 应能查到 4 张券
-- SELECT uc.id, uc.cid, c.name, uc.valid_start, uc.valid_end, uc.use_status
-- FROM t_user_coupon uc JOIN t_coupon c ON uc.cid = c.cid WHERE uc.uid = 3;
