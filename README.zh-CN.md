# 电商平台

[![CI](https://github.com/hifi-xixi/ShopProject/actions/workflows/ci.yml/badge.svg?branch=master)](https://github.com/hifi-xixi/ShopProject/actions/workflows/ci.yml)

> 一个基于 **Spring Cloud Alibaba + Vue 2** 的学习型全栈电商项目。
>
> GitHub 仓库：<https://github.com/hifi-xixi/ShopProject>

[English README](README.md) | 简体中文

## 项目简介

电商平台是一个微服务电商演示项目，覆盖了较完整的购物主流程：注册登录、商品浏览与搜索、购物车、优惠券、下单、沙箱支付、秒杀，以及可选的 AI 能力（智能客服、图片生成商品详情草稿、语义推荐）。

项目规模刻意保持精简，便于阅读和学习，同时演示了网关统一鉴权、JWT 双 token 与 refresh token 轮换、Redis 分布式锁、RabbitMQ 事务性发件箱、Elasticsearch 检索（不可用时降级数据库）、环境变量化配置等常见工程实践。

本次从 Gitee 迁移到 GitHub 时，项目在不改变核心业务逻辑的前提下进行了以下规范化处理：

- 将数据库、Redis、RabbitMQ、JWT、邮箱、七牛、支付宝、内部调用凭证等敏感配置全部改为环境变量注入，并补充 `.env.example` 模板。
- 密码存储由 MD5 升级为 BCrypt，同时兼容历史 MD5 哈希并在登录成功时自动升级。
- 内部服务接口凭证校验改为常量时间比较，并在未配置凭证时拒绝所有请求（fail closed）。
- 补充了用户/收货地址、优惠券模板/用户持券的数据库建表脚本与示例券数据。
- 补充了后端单元测试、中英文 README 以及架构、数据库、开发、接口、排错文档。
- 重写了 Git 历史，清除旧提交中曾经写入的真实凭据。

## 功能特性

- **用户账号**：图形验证码 + 邮箱验证码注册、JWT access token 登录、HttpOnly Cookie 中的 refresh token（7 天、每次刷新轮换）、找回/修改密码、个人资料、收货地址。
- **商品中心**：类目树、商品分页/详情、商品与 SKU 管理、购物车、商品图片兜底生成、Elasticsearch 全文检索（ES 不可用时自动降级为 MySQL `LIKE` 查询）。
- **优惠券**：优惠券模板、优惠券中心、领取（Redis 分布式锁 + 数据库原子扣减 + 唯一键兜底）、新人券/连续登录奖励、订单取消后的优惠券还原。
- **订单**：服务端重新计算价格、地址与优惠券归属校验、事务性发件箱消息（扣库存/超时监控）、订单列表/详情/取消。
- **支付**：支付宝沙箱（预下单、异步通知、同步回跳、主动查询、关闭），验签在订单服务内完成。
- **秒杀**：秒杀活动与秒杀订单。
- **AI（可选）**：DeepSeek 智能客服（支持工具调用）、智谱视觉模型根据图片生成商品详情草稿、本地 ONNX 向量模型 + Elasticsearch 向量索引实现语义推荐。
- **前端**：Vue 2 单页应用，共 15 个页面（首页、登录/注册、商品详情、购物车、结算、支付结果、我的订单、优惠券、秒杀、地址、个人中心、发布/编辑商品等）。

## 技术栈

| 层次 | 技术 |
| --- | --- |
| 后端语言/运行时 | Java 17 |
| 后端框架 | Spring Boot 3.5.14、Spring Cloud 2025.0.0、Spring Cloud Alibaba 2025.0.0.0 |
| 持久层 | MyBatis-Plus 3.5.10.1、MySQL 8 |
| 缓存/消息 | Redis、RabbitMQ |
| 服务注册发现 | Nacos |
| 搜索引擎 | Elasticsearch 8.x（可选，不可用时降级 MySQL） |
| AI | Spring AI 1.1.8、DeepSeek、智谱 GLM-4V、ONNX `bge-small-zh-v1.5` 向量模型 |
| 支付/对象存储 | 支付宝 Java SDK（沙箱）、七牛云 Java SDK |
| 前端 | Vue 2.6、Vue Router 3、Element UI 2.15、Axios、Vue CLI 5 |
| 构建工具 | Maven 3.9+、npm |
| 许可证 | 木兰宽松许可证，第 2 版（Mulan PSL v2） |

## 系统架构

```mermaid
flowchart LR
    SPA[浏览器 / Vue 2 单页应用] --> GW[shop-gateway :80]
    GW --> USER[shop-user :8081]
    GW --> COUPON[shop-coupon :8082]
    GW --> PRODUCT[shop-product :8083]
    GW --> ORDER[shop-order :8084]
    GW --> KILL[shop-kill :8085]

    USER <--> MQ[(RabbitMQ)]
    ORDER <--> MQ
    COUPON <--> MQ
    PRODUCT <--> MQ

    USER --> DB[(MySQL)]
    COUPON --> DB
    PRODUCT --> DB
    ORDER --> DB
    KILL --> DB

    USER --> REDIS[(Redis)]
    COUPON --> REDIS
    PRODUCT --> REDIS
    ORDER --> REDIS

    PRODUCT -. 可选 .-> ES[(Elasticsearch 8)]
    PRODUCT -. 可选 .-> AI[DeepSeek / 智谱 / ONNX]
    USER -. 可选 .-> QINIU[七牛云 OSS]
    ORDER -. 可选 .-> ALIPAY[支付宝沙箱]
    GW -. 服务发现 .-> NACOS[Nacos]
```

### 模块说明

| 模块 | 端口 | 主要职责 |
| --- | --- | --- |
| `shop-gateway` | 80 | 统一入口；JWT 鉴权；路由转发；CORS；白名单放行 |
| `shop-user` | 8081 | 注册登录、双 token、个人资料、收货地址、邮箱验证码、七牛上传凭证 |
| `shop-coupon` | 8082 | 优惠券模板、领券中心、领取/发放、连续登录奖励、优惠券还原 |
| `shop-product` | 8083 | 商品/类目/购物车、搜索、热度排行、AI 能力 |
| `shop-order` | 8084 | 下单、支付宝支付、超时关单与库存/优惠券补偿 |
| `shop-kill` | 8085 | 秒杀活动与秒杀订单 |
| `shop-common` | – | JWT、密码哈希、统一响应体 `R` 等公共工具 |
| `shop-entity` | – | 公共实体类 |
| `shop-store` / `shop-admin` | – | 占位模块，目前仅有一个示例 `Main` 类 |

更详细的请求链路和设计说明见 [docs/architecture.md](docs/architecture.md)。

## 项目结构

```text
.
├── README.md / README.zh-CN.md
├── LICENSE                    # 木兰宽松许可证 v2
├── CONTRIBUTING.md
├── .github/                   # CI 工作流、Issue/PR 模板
├── docs/                      # 架构、数据库、开发、接口、排错、本地验证文档
├── shop-backend/
│   ├── pom.xml                # Maven 聚合根
│   ├── .env.example           # 后端环境变量示例
│   ├── shop-common/           # 公共工具（JWT、密码哈希、R）
│   ├── shop-entity/           # 公共实体
│   ├── shop-parent/
│   │   ├── shop-gateway/
│   │   ├── shop-user/
│   │   ├── shop-coupon/
│   │   ├── shop-product/
│   │   ├── shop-order/
│   │   ├── shop-kill/
│   │   ├── shop-store/        # 占位
│   │   └── shop-admin/        # 占位
│   ├── sql/                   # 建表脚本与示例数据
│   └── PAY_ES_SETUP.md        # ES 搜索与支付宝沙箱接入说明
└── shop-frontend/
    ├── .env.example           # 前端环境变量示例
    ├── package.json
    └── src/                   # views、components、router、store、utils
```

## 环境要求

- **JDK 17**（项目编译目标为 Java 17）
- **Maven 3.9+**
- **Node.js 18+** 与 npm（本次验证使用 Node.js 22.22.0、npm 10.9.4）
- **MySQL 8.0**
- **Redis**（建议 6+；本次验证使用 8.12.2）
- **RabbitMQ** 3.x/4.x（本次验证使用 4.4.2；管理插件可选）
- **Nacos**（单机模式即可，用于服务发现；本次验证使用 3.0.3）
- **Elasticsearch 8.x**（可选；不可用时商品搜索自动降级为数据库 `LIKE` 查询）
- 可选外部服务：支付宝沙箱、七牛云存储、DeepSeek API Key、智谱 API Key

## 安装

```bash
git clone https://github.com/hifi-xixi/ShopProject.git
cd ShopProject
```

后端构建：

```bash
cd shop-backend
mvn -DskipTests clean install
```

前端安装与构建：

```bash
cd shop-frontend
npm ci
npm run build
```

本地开发启动前端：

```bash
npm run serve        # http://localhost:8888
```

## 配置说明

**不要把真实凭据提交到仓库。** 所有敏感值都通过环境变量注入，仓库中的 `application.yml` 只保留空占位符或安全的本地默认值。

- 后端：复制 [`shop-backend/.env.example`](shop-backend/.env.example) 中的变量到你的终端、IDE 运行配置或部署环境中。
- 前端：把 [`shop-frontend/.env.example`](shop-frontend/.env.example) 复制为 `.env` 后修改。

### 后端环境变量

| 变量 | 使用模块 | 说明 |
| --- | --- | --- |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | user、coupon、product、order、kill | MySQL 连接；默认地址为 `localhost:3306/shop_platform` |
| `REDIS_HOST`, `REDIS_PORT` | 各业务服务 | 默认 `localhost:6379` |
| `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_VHOST`, `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD` | user、coupon、product、order、kill | 用户名/密码默认为空，必须自行配置 |
| `NACOS_SERVER_ADDR` | 全部服务 | 默认 `localhost:8848` |
| `JWT_SECRET` | 全部服务 | 所有服务共用；**至少 32 字节**，启动时会校验 |
| `JWT_EXPIRE` | 全部服务 | access token 有效期（毫秒），默认 `900000`（15 分钟） |
| `SERVICE_INTERNAL_TOKEN` | user、coupon | 内部发券接口凭证，需保持一致；未配置时内部接口一律拒绝 |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` | user | 邮箱 SMTP 配置，用于发送验证码 |
| `QINIU_ACCESS_KEY`, `QINIU_SECRET_KEY`, `QINIU_BUCKET` | user | 七牛云上传凭证；未配置时上传凭证接口返回明确错误 |
| `OSS_DOMAIN` | user、product（AI）、前端 | 七牛空间的公开 CDN 域名 |
| `ES_URIS` | product | 默认 `http://localhost:9200` |
| `DEEPSEEK_API_KEY` | product | 可选；未配置时智能客服接口返回明确提示 |
| `ZHIPU_API_KEY` | product | 可选；未配置时图片生成详情接口返回明确提示 |
| `ALIPAY_GATEWAY`, `ALIPAY_APP_ID`, `ALIPAY_PRIVATE_KEY`, `ALIPAY_PUBLIC_KEY` | order | 可选；`shop-order` 缺少这些配置也能启动，支付接口会返回明确的业务错误 |
| `ALIPAY_BASE_URL`, `ALIPAY_FRONT_BASE_URL` | order | 公网网关/前端地址，用于派生异步通知与回跳地址 |
| `ALIPAY_NOTIFY_URL`, `ALIPAY_RETURN_URL`, `ALIPAY_FRONT_RETURN_URL` | order | 可选，显式覆盖派生地址 |

### 前端环境变量

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `VUE_APP_BACKEND_BASE_URL` | `http://localhost:80` | 后端网关地址 |
| `VUE_APP_FRONTEND_BASE_URL` | 空 | 前端公网地址，用于支付完成后的回跳 |
| `VUE_APP_OSS_DOMAIN` | 空 | 七牛云 CDN 域名，用于拼接已上传图片的访问地址 |

`VUE_APP_*` 变量由 Vue CLI 在构建时内联，修改 `.env` 后需要重新执行 `npm run serve` 或 `npm run build`。

## 数据库初始化

先创建数据库，然后按顺序执行脚本（执行时请指定 `utf8mb4`）：

```bash
mysql --default-character-set=utf8mb4 -u root -p -e \
  "CREATE DATABASE IF NOT EXISTS shop_platform DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"

cd shop-backend/sql
mysql --default-character-set=utf8mb4 -u root -p shop_platform < shop_user.sql
mysql --default-character-set=utf8mb4 -u root -p shop_platform < shop_coupon.sql
mysql --default-character-set=utf8mb4 -u root -p shop_platform < shop_product.sql
mysql --default-character-set=utf8mb4 -u root -p shop_platform < shop_category.sql
mysql --default-character-set=utf8mb4 -u root -p shop_platform < shop_order.sql
mysql --default-character-set=utf8mb4 -u root -p shop_platform < shop_kill.sql
```

> **注意：** `shop_product.sql`、`shop_category.sql`、`shop_order.sql`、`shop_kill.sql` 中包含 `DROP TABLE`，只适用于全新/演示数据库。不要对需要保留数据的数据库重复执行。

- `shop_user.sql`：创建 `t_user`、`t_address`（`IF NOT EXISTS`，可重复执行）。
- `shop_coupon.sql`：创建 `t_coupon`、`t_user_coupon` 并写入示例券模板（id 1–6，`INSERT IGNORE`，可重复执行）。
- `shop_category.sql`：重建类目树，并给 `uid=3` 发示例用户券；若 uid=3 不存在，这些券只是无主演示数据。
- 老库升级请使用 `order_add_pay.sql`（补支付字段）和 `shop_order_upgrade.sql`（补优惠券/回补字段与本地消息表），不要重新执行会 DROP 表的初始化脚本。
- `shop_product.sql` 已包含完整的 SKU 组合；`add_missing_skus.sql` 是旧库补丁，全新初始化时**不要**执行，否则会插入重复 SKU。

各表字段和脚本说明见 [docs/database.md](docs/database.md)。

## 启动运行

1. 以单机模式启动 **Nacos**，并启动 **MySQL**、**Redis**、**RabbitMQ**（需要全文检索时再启动 **Elasticsearch**）。
2. 设置 `shop-backend/.env.example` 中的环境变量（DB、RabbitMQ、JWT secret、内部 token 等）。支付宝、七牛、AI、SMTP 凭据在本地运行时均可选；相关接口会返回明确错误，验证码测试可以临时写入 Redis。
3. 启动各服务。可以在 IDE 中运行各启动类，也可以在 `shop-backend/` 下使用 Maven：

   ```bash
   mvn -pl shop-parent/shop-user    spring-boot:run
   mvn -pl shop-parent/shop-coupon  spring-boot:run
   mvn -pl shop-parent/shop-product spring-boot:run
   mvn -pl shop-parent/shop-order   spring-boot:run
   mvn -pl shop-parent/shop-kill    spring-boot:run
   mvn -pl shop-parent/shop-gateway spring-boot:run
   ```

   或运行打包后的 jar：

   ```bash
   java -jar shop-parent/shop-user/target/shop-user-1.0-SNAPSHOT.jar
   # 其余服务同理：coupon、product、order、kill、gateway
   ```

   （上面安装步骤中的 `mvn install` 会把公共模块 `shop-common` / `shop-entity` 安装到本地 Maven 仓库，
   使用 `-pl` 单独启动某个模块时必须先执行。）

4. 启动前端（`npm run serve`），浏览器访问 <http://localhost:8888/#/>。

网关默认监听 80 端口。如果本机 80 端口被占用，请修改 `shop-gateway/src/main/resources/application.yml` 中的 `server.port`，并同步修改 `VUE_APP_BACKEND_BASE_URL`。

## 测试

```bash
cd shop-backend
mvn test          # 后端测试，不依赖 MySQL/Redis/RabbitMQ/Nacos
```

测试覆盖：JWT 签发/过期/错误密钥、BCrypt 与历史 MD5 密码校验、网关鉴权与请求头注入、用户登录/注册/刷新/改密流程、优惠券内部凭证校验与优惠券中心分页、订单计价/优惠券/归属校验与参数校验、未配置支付宝时的支付行为、商品底价重算/SKU 归属/上下架、购物车数量截断、库存扣减/回补幂等，以及商品/订单查询、参数校验和错误处理的 MockMvc 测试。

前端验证：

```bash
cd shop-frontend
npm ci
npm run build
```

> **验证结果：** 后端编译/打包和全部测试通过（13 个测试类共 56 个测试）；前端在生产构建通过。使用 MySQL 8.0.26、Redis 8.12.2、RabbitMQ 4.4.2 + Erlang/OTP 29.2、Nacos 3.0.3 进行本地运行验证：六个服务全部启动并注册到 Nacos，前端首页/登录页正常渲染，网关 API 冒烟链路通过，包括注册/登录/刷新/登出、通过 RabbitMQ 发放新人券、领券、商品分页/详情、Elasticsearch 不可用时的搜索降级、地址、购物车、下单及 MQ 库存扣减、订单分页和 400/401 处理。支付宝沙箱、SMTP、七牛、AI 和 Elasticsearch 本身因环境限制未做端到端验证；详见 [docs/local-verification.md](docs/local-verification.md) 和“已知限制”。

## 接口文档

接口列表与响应约定见 [docs/api.md](docs/api.md)。所有接口通过网关以 `/api/shop/**` 形式暴露。

- `shop-user`：成功时直接返回业务数据，业务失败返回 HTTP 400 + `{"message":"..."}`。
- `shop-coupon` / `shop-product` / `shop-order` / `shop-kill`：统一返回 `{"code":200,"msg":"ok","data":...}`，业务失败为 HTTP 400 + `code=400`。

## 已知限制

- MySQL、Redis、RabbitMQ、Nacos、Elasticsearch 需要单独部署；仓库不包含 Docker Compose 或内嵌中间件。
- 支付宝沙箱只验证到“未配置”路径。配置 `ALIPAY_APP_ID`、`ALIPAY_PRIVATE_KEY`、`ALIPAY_PUBLIC_KEY` 后才启用真实支付流程；未配置时 `shop-order` 仍可启动，支付接口会返回明确的业务错误。
- 账号体系没有管理员/商家角色：商品管理、新增优惠券、秒杀活动管理接口只要求登录。不要在未增加角色校验的情况下对这些接口开放不可信用户。登录/注册没有限流，下单没有幂等令牌，CORS 当前允许任意来源，refresh cookie 为 HttpOnly 但未显式配置生产环境的 `Secure`/`SameSite`；这些都属于上线前需要加固的点。
- 本地 ONNX 向量模型（`bge-small-zh-v1.5`）**不随仓库分发**。请将 `onnx/model.onnx` 与 `tokenizer.json` 放到 `shop-product/src/main/resources/onnx/`，或将 `shop.ai.embedding.provider` 改为 `zhipuai`。
- `shop-store`、`shop-admin` 是占位模块，仅有一个示例 `Main` 类。
- 数据库脚本不是 Flyway/Liquibase 迁移；包含 `DROP TABLE` 的脚本请谨慎使用。
- 前端在 `public/index.html` 中从 jsDelivr 加载七牛 JS SDK，头像/商品图上传需要能访问该 CDN。
- 代码中仍保留部分演示性质的设计（如账号体系较简单、无后台管理端实现、商城业务未覆盖真实生产所需的全部风控与审计）。

## 参与贡献

欢迎提交 Issue 和 Pull Request。请先阅读 [CONTRIBUTING.md](CONTRIBUTING.md)。基本要求：不要提交任何真实凭据；改动保持聚焦；提交前运行后端测试和前端构建；提交信息清晰。

## 许可证

本项目采用 **木兰宽松许可证，第 2 版（Mulan PSL v2）**。完整条款见 [LICENSE](LICENSE)。
