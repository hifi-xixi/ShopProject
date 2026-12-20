-- =====================================================================
-- 电商平台 · 用户与收货地址 建表脚本
-- 在已有库 shop_platform 中执行（幂等，不会删除已有数据）
-- 执行时建议指定 utf8mb4：mysql --default-character-set=utf8mb4 ...
-- =====================================================================

-- ---------------------------------------------------------------
-- 用户表（对应实体 com.ecommerce.entity.User）
-- 字段与 shop-user 模块的 UserMapper.xml 保持一致
-- ---------------------------------------------------------------
CREATE TABLE IF NOT EXISTS t_user (
    uid         BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '用户id',
    uname       VARCHAR(64)  NOT NULL COMMENT '用户名',
    upass       VARCHAR(255) NOT NULL COMMENT '密码哈希（BCrypt，兼容历史 MD5）',
    phone       VARCHAR(20)  DEFAULT NULL COMMENT '手机号',
    email       VARCHAR(128) DEFAULT NULL COMMENT '邮箱',
    photo       VARCHAR(512) DEFAULT NULL COMMENT '头像（七牛 key 或完整 URL）',
    sex         VARCHAR(8)   DEFAULT NULL COMMENT '性别',
    create_time DATETIME     DEFAULT NULL COMMENT '创建时间',
    yl1         VARCHAR(255) DEFAULT NULL,
    yl2         VARCHAR(255) DEFAULT NULL,
    yl3         VARCHAR(255) DEFAULT NULL,
    yl4         VARCHAR(255) DEFAULT NULL,
    UNIQUE KEY uk_uname (uname),
    UNIQUE KEY uk_phone (phone),
    UNIQUE KEY uk_email (email)
) COMMENT '用户';

-- ---------------------------------------------------------------
-- 收货地址表（对应实体 com.ecommerce.entity.Address）
-- ---------------------------------------------------------------
CREATE TABLE IF NOT EXISTS t_address (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    uid         BIGINT       NOT NULL COMMENT '归属用户id',
    receiver    VARCHAR(32)  NOT NULL COMMENT '收货人',
    phone       VARCHAR(20)  NOT NULL COMMENT '联系电话',
    province    VARCHAR(32)  DEFAULT NULL COMMENT '省',
    city        VARCHAR(32)  DEFAULT NULL COMMENT '市',
    district    VARCHAR(32)  DEFAULT NULL COMMENT '区/县',
    detail      VARCHAR(255) DEFAULT NULL COMMENT '详细地址',
    is_default  TINYINT      DEFAULT 0 COMMENT '是否默认地址：0 否 1 是',
    create_time DATETIME     DEFAULT NULL COMMENT '创建时间',
    update_time DATETIME     DEFAULT NULL COMMENT '更新时间',
    KEY idx_uid (uid),
    CONSTRAINT fk_address_user FOREIGN KEY (uid) REFERENCES t_user (uid) ON DELETE CASCADE
) COMMENT '收货地址';
