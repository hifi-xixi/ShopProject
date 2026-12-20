# ES 商品搜索 + 支付宝沙箱接入说明

本文档说明本次新增的两块能力的部署与验证方式。代码已完成并编译通过。

---

## 一、ES 商品搜索（shop-product 模块）

### 1. 前置条件

- 一台可访问的 Elasticsearch **8.x** 服务（默认连接 `localhost:9200`，可通过 `ES_URIS` 环境变量
  或 `shop-product/src/main/resources/application.yml` 的 `spring.elasticsearch.uris` 修改）。
- 生产环境强烈建议给 ES 安装 **ik 中文分词插件**，并把
  `ProductDocument` 里 `pname / subName / detail` 字段的 `@Field` 增加
  `analyzer = "ik_max_word"`，中文搜索更准（无插件时用默认 standard 分词也能跑）。
- 无需手动建索引：`ProductIndexServiceImpl` 在服务启动时自动建索引（幂等），
  索引为空时自动把数据库「上架」商品全量灌入（开关 `shop.es.auto-sync-on-start`）。

### 2. 接口

| 方法 | 路径 | 说明 |
| ---- | ---- | ---- |
| GET | `/api/shop/product/search?keyword=&categoryId=&page=&size=&sort=` | 全文搜索。`sort` 取值 `default`(相关度) / `salesDesc` / `priceAsc` / `priceDesc` / `ratingDesc`；命中关键词带 `<em>` 高亮字段 `highlightPname` / `highlightSubName` |
| GET | `/api/shop/product/page?keyword=` | 首页分页，带关键词时内部自动走 ES（降级 DB），无高亮字段 |
| POST | `/api/shop/product/search/sync` | 全量重建索引（需登录，排查/首次接入用），返回同步条数 |

搜索覆盖字段：商品名、副标题、品牌、类目名、详情，权重 `pname^3 > subName/brandName^2`。

### 3. 容错

ES 服务不可用时 **不会影响服务启动**，搜索接口自动降级数据库 `LIKE` 查询（无高亮），
日志打印 `ES 搜索异常，降级数据库搜索`。恢复后可用 `/search/sync` 或重启触发全量同步。

---

## 二、支付宝沙箱（shop-order 模块）

### 1. 前置：沙箱账号与密钥

1. 打开支付宝开放平台 → 控制台 → **沙箱** → 沙箱应用，拿到 **APPID**。
2. 在「沙箱密钥工具」用 **RSA2** 生成一对密钥（应用公钥/应用私钥，PKCS8 无头尾），
   把 **应用公钥** 上传到沙箱应用，并把平台给的 **支付宝公钥** 和你的 **应用私钥** 保存好。
3. 配置环境变量（**不要**把密钥写进配置文件/仓库）：

```
ALIPAY_APP_ID=2021xxxxxxxx
ALIPAY_PRIVATE_KEY=MIICdgIBAjANBgkqhkiG9w0BAQEF...
ALIPAY_PUBLIC_KEY=MIIBIjANBgkqhkiG9w0BAQEF...
```

> 不配置以上环境变量时，`shop-order` 仍可启动；支付宝客户端在首次支付调用时才创建，
> 支付接口会返回明确的业务错误，避免启动被可选的支付能力阻塞。

### 2. 数据库迁移

执行 `shop-backend/sql/order_add_pay.sql`（旧库只需执行一次；列已存在时会报 `Duplicate column`，可忽略）：
给 `t_order` 增加 `pay_status`(0未支付/1支付中/2已支付/3已关闭)、`trade_no`、`pay_time`。

### 3. 可选配置（application.yml 的 `alipay.*`）

| 配置 | 默认值 | 说明 |
| ---- | ---- | ---- |
| `alipay.gateway` | 沙箱网关 | 生产换成 `https://openapi.alipay.com/gateway.do` |
| `alipay.notify-url` | `${ALIPAY_BASE_URL}/api/shop/order/pay/notify`（默认 `http://localhost:80/...`） | 异步通知地址，**必须公网可达**；可用 `ALIPAY_NOTIFY_URL` 覆盖 |
| `alipay.return-url` | `${ALIPAY_BASE_URL}/api/shop/order/pay/return` | 同步回跳（走网关 80）；可用 `ALIPAY_RETURN_URL` 覆盖 |
| `alipay.front-return-url` | `${ALIPAY_FRONT_BASE_URL}`（默认 `http://localhost:8888`） | return 验签后重定向的前端地址；可用 `ALIPAY_FRONT_RETURN_URL` 覆盖 |

- **异步通知收不到**：支付宝服务器回调是服务端到服务端，`localhost` 收不到。
  开发联调用内网穿透（natapp/ngrok）把公网域名映射到本机网关 80 端口，
  并相应改 `ALIPAY_NOTIFY_URL`。即使通知丢失，前端支付结果页会调 `/pay/query`
  主动查询兜底。

### 4. 接口

| 方法 | 路径 | 说明 |
| ---- | ---- | ---- |
| POST | `/api/shop/order/pay/prepay` | 发起电脑网站支付，返回支付宝收银台 form HTML（前端自动提交跳转） |
| POST | `/api/shop/order/pay/notify` | 支付宝异步通知：验签 + 金额比对 + 幂等落库，返回 `success/failure` 纯文本 |
| GET | `/api/shop/order/pay/return` | 支付完成同步回跳：验签后重定向到 `front-return-url/#/payResult?orderNo=` |
| GET | `/api/shop/order/pay/query` | 主动查询支付结果（前端轮询/兜底） |
| POST | `/api/shop/order/pay/close` | 关闭未支付订单 |

- `notify` / `return` 已在网关 `AuthGlobalFilter` 白名单放行（支付宝回调无登录态）。
- 订单详情接口 `/api/shop/order/detail/{orderNo}` 已返回 `payStatus` / `payStatusText`。

### 5. 前端对接

- `Checkout.vue` 提交订单成功后出现「立即支付」按钮 → 调 `/pay/prepay` 拿 form 自动提交跳转收银台。
- 新增 `/payResult` 页面：支付宝回跳后展示支付结果（调 `/pay/query`）。
- `Home.vue` 搜索框命中关键词时走 `/product/search`，结果标题命中词标红高亮。

---

## 三、验证路径

1. 启动依赖：MySQL、Redis、RabbitMQ、Nacos、ES。
2. 执行迁移脚本 `shop-backend/sql/order_add_pay.sql`。
3. 启动 shop-product（自动建 ES 索引并同步）、shop-order、shop-gateway。
4. 前端 `npm run serve`。
5. 搜索：首页搜索「手机」→ 应走 ES 且标题命中词标红。
6. 支付：登录 → 加购/立即购买 → 结算下单 → 立即支付 → 沙箱登录页支付 → 回跳支付结果页。
