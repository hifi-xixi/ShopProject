-- =====================================================================
-- 电商平台 · 用户表升级脚本（仅用于老数据库）
-- 新密码使用 BCrypt（60 字符哈希），旧表若 upass 长度不足（如 VARCHAR(32)），
-- 注册/升级密码时会报 "Data too long for column 'upass'"。
-- 本脚本把 upass 扩宽到 VARCHAR(255)，不会修改已有数据；
-- 历史 MD5 密码仍可登录，并会在下次登录成功后自动升级为 BCrypt。
-- 全新初始化直接执行 shop_user.sql 即可，无需本脚本。
-- =====================================================================

ALTER TABLE t_user
    MODIFY COLUMN upass VARCHAR(255) NOT NULL COMMENT '密码哈希（BCrypt，兼容历史 MD5）';
