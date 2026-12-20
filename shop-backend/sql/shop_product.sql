-- =====================================================================
-- 电商平台 · 商品 + 购物车 建表 & 测试数据
-- 在已有库 shop_platform 中执行（整个文件一次跑完即可）
-- =====================================================================

-- ---------------------------------------------------------------
-- 1. 类目表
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
-- 2. SPU 商品表
-- ---------------------------------------------------------------
DROP TABLE IF EXISTS t_product;
CREATE TABLE t_product (
    pid           BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '商品id(SPU)',
    pname         VARCHAR(64)     NOT NULL COMMENT '商品名称',
    sub_name      VARCHAR(128)    DEFAULT NULL COMMENT '副标题/卖点',
    store_id      BIGINT          DEFAULT 0 COMMENT '商铺id(暂时0)',
    brand_name    VARCHAR(32)     DEFAULT NULL COMMENT '品牌',
    category_id   BIGINT          DEFAULT NULL COMMENT '类目id(叶子)',
    category_name VARCHAR(32)     DEFAULT NULL COMMENT '类目名称(冗余)',
    price         DECIMAL(10, 2)  DEFAULT 0 COMMENT '底价(最低SKU价)',
    img           VARCHAR(256)    DEFAULT NULL COMMENT '商品图(七牛key或完整URL)',
    detail        TEXT            COMMENT '商品详情(AI生成)',
    sales         INT             DEFAULT 0 COMMENT '销量',
    rating        DECIMAL(3, 1)   DEFAULT 5.0 COMMENT '评分 0.0~5.0',
    status        INT             DEFAULT 1 COMMENT '1 上架 2 下架',
    create_time   DATETIME        DEFAULT NULL,
    update_time   DATETIME        DEFAULT NULL,
    yl1           VARCHAR(32),
    yl2           VARCHAR(32),
    KEY idx_status_category_sales (status, category_id, sales, rating)
) COMMENT '商品SPU';

-- ---------------------------------------------------------------
-- 3. SKU 库存表
-- ---------------------------------------------------------------
DROP TABLE IF EXISTS t_product_stock;
CREATE TABLE t_product_stock (
    psid        BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT 'SKU id',
    product_id  BIGINT         NOT NULL COMMENT '所属商品SPU id',
    stock       INT            DEFAULT 0 COMMENT '库存量',
    price       DECIMAL(10, 2) DEFAULT 0 COMMENT '真实价格',
    attrs       JSON           DEFAULT NULL COMMENT '规格组合 {"颜色":"红","配置":"低配"}',
    create_time DATETIME       DEFAULT NULL,
    update_time DATETIME       DEFAULT NULL,
    yl1         VARCHAR(32),
    yl2         VARCHAR(32),
    KEY idx_product_id (product_id)
) COMMENT '商品SKU';

-- ---------------------------------------------------------------
-- 4. 购物车表（redis 为主，本表定时同步兜底）
-- ---------------------------------------------------------------
DROP TABLE IF EXISTS t_car;
CREATE TABLE t_car (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    user_id     BIGINT       NOT NULL COMMENT '用户id',
    psid        BIGINT       NOT NULL COMMENT 'SKU id',
    cnt         INT          DEFAULT 1 COMMENT '数量',
    selected    INT          DEFAULT 1 COMMENT '是否勾选结算 0 否 1 是',
    create_time DATETIME     DEFAULT NULL,
    update_time DATETIME     DEFAULT NULL,
    yl1         VARCHAR(32),
    yl2         VARCHAR(32),
    UNIQUE KEY uk_user_psid (user_id, psid)
) COMMENT '购物车';

-- =====================================================================
-- 测试数据
-- =====================================================================

-- ---------- 类目 ----------
INSERT INTO t_category (cid, cname, clevel, pid, create_time, update_time) VALUES
(1,  '手机', 1, 0, NOW(), NOW()),
(2,  '数码', 1, 0, NOW(), NOW()),
(3,  '服饰', 1, 0, NOW(), NOW()),
(10, '智能手机', 2, 1, NOW(), NOW()),
(11, '平板电脑', 2, 1, NOW(), NOW()),
(20, '耳机音箱', 2, 2, NOW(), NOW()),
(30, '男装',    2, 3, NOW(), NOW());

-- ---------- 商品(SPU) ----------
INSERT INTO t_product (pid, pname, sub_name, store_id, brand_name, category_id, category_name, price, img, detail, sales, rating, status, create_time, update_time) VALUES
(1, '智能手机 X30', '6.7英寸 1亿像素 超长续航', 0, '平台', 10, '智能手机', 3999.00, 'product/x30.png', '搭载旗舰处理器，5000mAh大电池，全天候高清影像。', 560, 4.7, 1, NOW(), NOW()),
(2, '平板电脑 Pad 12', '12.4英寸 2.5K屏 影音办公', 0, '平台', 11, '平板电脑', 2599.00, 'product/pad12.png', '高刷全面屏，支持手写笔，轻薄金属机身。', 320, 4.6, 1, NOW(), NOW()),
(3, '无线蓝牙耳机 Pro', '主动降噪 超长续航 佩戴舒适', 0, '平台', 20, '耳机音箱', 199.00, 'product/earpro.png', '自适应降噪，30小时综合续航，低延迟游戏模式。', 1800, 4.8, 1, NOW(), NOW()),
(4, '机械键盘 K87', '87键 热插拔 全键无冲', 0, '平台', 2, '数码', 399.00, 'product/k87.png', 'Gasket结构，客制化轴体，三模连接。', 760, 4.9, 1, NOW(), NOW()),
(5, '智能手环 6', '血氧心率 运动监测 14天续航', 0, '平台', 2, '数码', 259.00, 'product/band6.png', '1.62英寸AMOLED屏，百种运动模式，5ATM防水。', 980, 4.5, 1, NOW(), NOW()),
(6, '纯棉T恤 男士', '新疆棉 宽松版型 不易变形', 0, '平台', 30, '男装', 89.00, 'product/tshirt.png', '100%新疆长绒棉，亲肤透气，多色可选。', 2100, 4.6, 1, NOW(), NOW());

-- ---------- SKU ----------
-- 注意：每个商品把「颜色/版本等维度 × 规格」的组合配齐，避免前端出现"某组合被置灰选不了"
INSERT INTO t_product_stock (psid, product_id, stock, price, attrs, create_time, update_time) VALUES
-- 产品1 智能手机 X30：颜色 × 内存 = 2×2
(1,  1, 100, 3999.00, JSON_OBJECT('颜色','曜石黑','内存','8+128G'),  NOW(), NOW()),
(2,  1, 80,  4299.00, JSON_OBJECT('颜色','月光白','内存','12+256G'), NOW(), NOW()),
(13, 1, 60,  4299.00, JSON_OBJECT('颜色','曜石黑','内存','12+256G'), NOW(), NOW()),
(14, 1, 90,  3999.00, JSON_OBJECT('颜色','月光白','内存','8+128G'),  NOW(), NOW()),
-- 产品2 平板电脑 Pad 12：颜色 × 存储 = 2×2
(3,  2, 60,  2599.00, JSON_OBJECT('颜色','深空灰','存储','128G'),     NOW(), NOW()),
(4,  2, 40,  2999.00, JSON_OBJECT('颜色','香槟金','存储','256G'),     NOW(), NOW()),
(15, 2, 35,  2999.00, JSON_OBJECT('颜色','深空灰','存储','256G'),     NOW(), NOW()),
(16, 2, 55,  2599.00, JSON_OBJECT('颜色','香槟金','存储','128G'),     NOW(), NOW()),
-- 产品3 无线蓝牙耳机 Pro：颜色 × 版本 = 2×2
(5,  3, 500, 199.00,  JSON_OBJECT('颜色','黑色','版本','标准版'),     NOW(), NOW()),
(6,  3, 300, 299.00,  JSON_OBJECT('颜色','白色','版本','降噪版'),     NOW(), NOW()),
(17, 3, 200, 299.00,  JSON_OBJECT('颜色','黑色','版本','降噪版'),     NOW(), NOW()),
(18, 3, 300, 199.00,  JSON_OBJECT('颜色','白色','版本','标准版'),     NOW(), NOW()),
-- 产品4 机械键盘 K87：轴体 × 配列，配列只有 87键，2 个组合已齐
(7,  4, 200, 399.00,  JSON_OBJECT('轴体','红轴','配列','87键'),       NOW(), NOW()),
(8,  4, 150, 419.00,  JSON_OBJECT('轴体','茶轴','配列','87键'),       NOW(), NOW()),
-- 产品5 智能手环 6：颜色 × 表带 = 2×2
(9,  5, 800, 259.00,  JSON_OBJECT('颜色','黑色','表带','标准款'),     NOW(), NOW()),
(10, 5, 600, 269.00,  JSON_OBJECT('颜色','粉色','表带','运动款'),     NOW(), NOW()),
(19, 5, 500, 269.00,  JSON_OBJECT('颜色','黑色','表带','运动款'),     NOW(), NOW()),
(20, 5, 700, 259.00,  JSON_OBJECT('颜色','粉色','表带','标准款'),     NOW(), NOW()),
-- 产品6 纯棉T恤 男士：颜色 × 尺码 = 2×2
(11, 6, 2000, 89.00,  JSON_OBJECT('颜色','白色','尺码','L'),          NOW(), NOW()),
(12, 6, 1800, 89.00,  JSON_OBJECT('颜色','黑色','尺码','XL'),         NOW(), NOW()),
(21, 6, 1600, 89.00,  JSON_OBJECT('颜色','白色','尺码','XL'),         NOW(), NOW()),
(22, 6, 1900, 89.00,  JSON_OBJECT('颜色','黑色','尺码','L'),           NOW(), NOW());
