# 电商平台 (E-commerce Platform)

[![CI](https://github.com/hifi-xixi/ShopProject/actions/workflows/ci.yml/badge.svg?branch=master)](https://github.com/hifi-xixi/ShopProject/actions/workflows/ci.yml)

> A learning-oriented, full-stack e-commerce project built with **Spring Cloud Alibaba** and **Vue 2**.
>
> GitHub repository: <https://github.com/hifi-xixi/ShopProject>

## Introduction

电商平台 (E-commerce Platform) is a microservice e-commerce demo that covers the main shopping journey:
account registration and login, product browsing and search, shopping cart, coupons, order
placement, sandbox payments, flash sales, and optional AI features (customer-service chat,
image-to-product-draft, and semantic recommendations).

The project is intentionally kept small enough to read and learn from, while still demonstrating
practical patterns such as API gateway authentication, JWT refresh-token rotation, Redis-based
locks, transactional outbox messaging with RabbitMQ, Elasticsearch search with a database
fallback, and environment-based configuration.

## Features

- **User accounts** – registration with captcha + email verification code, login with a short-lived
  JWT access token and a rotating refresh token stored as an HttpOnly cookie, password reset/change,
  profile editing, shipping addresses.
- **Product catalog** – category tree, product list and detail pages, product/SKU management,
  shopping cart, image generation fallback, and Elasticsearch full-text search with automatic
  database fallback when Elasticsearch is unavailable.
- **Coupons** – coupon templates, coupon center, claim flow protected by a Redis lock and database
  constraints, new-user and consecutive-login rewards, coupon restoration on cancelled orders.
- **Orders** – server-side price calculation, address/coupon ownership validation, transactional
  outbox messages for stock deduction and timeout handling, order list/detail, cancellation.
- **Payments** – Alipay sandbox integration (prepay, asynchronous notify, synchronous return,
  active query, close) with signature verification inside the order service.
- **Flash sales** – seckill activities and seckill orders.
- **AI (optional)** – DeepSeek-powered customer-service chat with tool calling, Zhipu vision model
  for generating product-detail drafts from images, and local ONNX embeddings with an
  Elasticsearch vector index for semantic recommendations.
- **Frontend** – Vue 2 single-page application with 15 views (home, login/register, product detail,
  cart, checkout, pay result, orders, coupons, seckill, address, profile, publish product, ...).

## Technology Stack

| Layer | Technology |
| --- | --- |
| Backend language / runtime | Java 17 |
| Backend framework | Spring Boot 3.5.14, Spring Cloud 2025.0.0, Spring Cloud Alibaba 2025.0.0.0 |
| Persistence | MyBatis-Plus 3.5.10.1, MySQL 8 |
| Cache / messaging | Redis, RabbitMQ |
| Service discovery | Nacos |
| Search | Elasticsearch 8.x (optional, with MySQL fallback) |
| AI | Spring AI 1.1.8, DeepSeek, Zhipu GLM-4V, ONNX `bge-small-zh-v1.5` embeddings |
| Payments / storage | Alipay Java SDK (sandbox), Qiniu Java SDK |
| Frontend | Vue 2.6, Vue Router 3, Element UI 2.15, Axios, Vue CLI 5 |
| Build | Maven 3.9+, npm |
| License | Mulan Permissive Software License v2 |

## Architecture

```mermaid
flowchart LR
    SPA[Browser / Vue 2 SPA] --> GW[shop-gateway :80]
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

    PRODUCT -. optional .-> ES[(Elasticsearch 8)]
    PRODUCT -. optional .-> AI[DeepSeek / Zhipu / ONNX]
    USER -. optional .-> QINIU[Qiniu OSS]
    ORDER -. optional .-> ALIPAY[Alipay sandbox]
    GW -. discovery .-> NACOS[Nacos]
```

All services register in Nacos and the gateway routes by service name. See
[docs/architecture.md](docs/architecture.md) for the request flows and design details.

### Modules

| Module | Port | Responsibility |
| --- | --- | --- |
| `shop-gateway` | 80 | Single entry point; JWT verification; route forwarding; CORS |
| `shop-user` | 8081 | Registration/login, tokens, profile, addresses, email codes, upload token |
| `shop-coupon` | 8082 | Coupon templates, coupon center, claiming, rewards, coupon restoration |
| `shop-product` | 8083 | Products, categories, cart, search, hot ranking, AI features |
| `shop-order` | 8084 | Order creation, payment (Alipay), timeout/stock compensation |
| `shop-kill` | 8085 | Flash-sale activities and orders |
| `shop-common` | – | Shared JWT / password / response utilities |
| `shop-entity` | – | Shared entities |
| `shop-store` / `shop-admin` | – | Placeholder modules with only a sample `Main` class |

## Project Structure

```text
.
├── README.md
├── README.zh-CN.md
├── LICENSE                    # Mulan PSL v2
├── CONTRIBUTING.md
├── .github/                   # CI workflow, issue/PR templates
├── docs/                      # architecture, database, development, API, troubleshooting, local verification
├── shop-backend/
│   ├── pom.xml                # Maven reactor root
│   ├── .env.example           # backend environment variables (example)
│   ├── shop-common/
│   ├── shop-entity/
│   ├── shop-parent/
│   │   ├── shop-gateway/
│   │   ├── shop-user/
│   │   ├── shop-coupon/
│   │   ├── shop-product/
│   │   ├── shop-order/
│   │   ├── shop-kill/
│   │   ├── shop-store/
│   │   └── shop-admin/
│   ├── sql/                   # database schema and seed scripts
│   └── PAY_ES_SETUP.md        # notes on ES search and Alipay sandbox setup
└── shop-frontend/
    ├── .env.example           # frontend environment variables (example)
    ├── package.json
    └── src/                   # views, components, router, store, utils
```

## Requirements

- **JDK 17** (the project targets Java 17)
- **Maven 3.9+**
- **Node.js 18+** with npm (verified with Node.js 22 and npm 10)
- **MySQL 8.0**
- **Redis** (6+ recommended; verified with 8.12.2)
- **RabbitMQ** 3.x/4.x (verified with 4.4.2; the management plugin is optional)
- **Nacos** server in standalone mode (verified with 3.0.3)
- **Elasticsearch 8.x** – optional; when unavailable, product search falls back to MySQL `LIKE`
- Optional integrations: Alipay sandbox account, Qiniu bucket, DeepSeek API key, Zhipu API key

## Installation

```bash
git clone https://github.com/hifi-xixi/ShopProject.git
cd ShopProject
```

Build the backend:

```bash
cd shop-backend
mvn -DskipTests clean install
```

Install and build the frontend:

```bash
cd shop-frontend
npm ci
npm run build
```

For local development:

```bash
npm run serve        # http://localhost:8888
```

## Configuration

**Never commit real credentials.** Every secret is provided through environment variables, and the
committed `application.yml` files contain only empty placeholders or safe local defaults.

- Backend: copy the variables from [`shop-backend/.env.example`](shop-backend/.env.example) into
  your shell, IDE run configuration, or deployment environment.
- Frontend: copy [`shop-frontend/.env.example`](shop-frontend/.env.example) to `.env` and adjust it.

### Backend environment variables

| Variable | Used by | Notes |
| --- | --- | --- |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | user, coupon, product, order, kill | MySQL connection; default URL points to `localhost:3306/shop_platform` |
| `REDIS_HOST`, `REDIS_PORT` | all business services | default `localhost:6379` |
| `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_VHOST`, `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD` | user, coupon, product, order, kill | credentials are empty by default and must be set |
| `NACOS_SERVER_ADDR` | all services | default `localhost:8848` |
| `JWT_SECRET` | all services | shared secret; **must be at least 32 bytes**, validated at startup |
| `JWT_EXPIRE` | all services | access-token lifetime in milliseconds (default 900000 = 15 min) |
| `SERVICE_INTERNAL_TOKEN` | user, coupon | shared token for internal coupon endpoints; when unset those endpoints fail closed |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` | user | SMTP settings for verification emails |
| `QINIU_ACCESS_KEY`, `QINIU_SECRET_KEY`, `QINIU_BUCKET` | user | Qiniu upload-token generation; upload endpoint returns a clear error when unset |
| `OSS_DOMAIN` | user/product (AI), frontend | public CDN domain bound to the Qiniu bucket |
| `ES_URIS` | product | default `http://localhost:9200` |
| `DEEPSEEK_API_KEY` | product | optional; chat returns a clear error when absent |
| `ZHIPU_API_KEY` | product | optional; image-to-draft returns a clear error when absent |
| `ALIPAY_GATEWAY`, `ALIPAY_APP_ID`, `ALIPAY_PRIVATE_KEY`, `ALIPAY_PUBLIC_KEY` | order | optional; `shop-order` starts without them, and payment endpoints return a clear business error until they are set |
| `ALIPAY_BASE_URL`, `ALIPAY_FRONT_BASE_URL` | order | public gateway/frontend base URLs used to derive notify/return URLs |
| `ALIPAY_NOTIFY_URL`, `ALIPAY_RETURN_URL`, `ALIPAY_FRONT_RETURN_URL` | order | optional explicit overrides |

### Frontend environment variables

| Variable | Default | Notes |
| --- | --- | --- |
| `VUE_APP_BACKEND_BASE_URL` | `http://localhost:80` | backend gateway URL |
| `VUE_APP_FRONTEND_BASE_URL` | empty | public frontend URL, used for payment redirects |
| `VUE_APP_OSS_DOMAIN` | empty | Qiniu CDN domain used to render uploaded images |

Because `VUE_APP_*` variables are inlined by Vue CLI at build time, restart/rebuild the frontend
after changing `.env`.

## Database Setup

Create the database and run the scripts in this order. Use `utf8mb4` when executing them:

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

> **Warning:** `shop_product.sql`, `shop_category.sql`, `shop_order.sql`, and `shop_kill.sql`
> contain `DROP TABLE` statements and are intended for a fresh/demo database. Do not run them
> against a database whose data you want to keep.

`shop_coupon.sql` creates `t_coupon` / `t_user_coupon` and seeds demo coupons (ids 1–6).
`shop_category.sql` also creates demo user-coupon rows for `uid=3`; if that user does not exist the
rows are simply orphaned demo data. For upgrading an existing database, use
`order_add_pay.sql` / `shop_order_upgrade.sql` instead of re-running the destructive scripts.
`shop_product.sql` already contains the complete SKU combinations; `add_missing_skus.sql` is a
legacy patch for older databases and **must not** be run on a fresh database (it would insert
duplicate SKUs).

See [docs/database.md](docs/database.md) for the table-by-table reference and legacy-upgrade notes.

## How to Run

1. Start **Nacos** in standalone mode, plus **MySQL**, **Redis**, and **RabbitMQ** (and
   **Elasticsearch** if you want full-text search).
2. Export the environment variables from `shop-backend/.env.example` (set real values for DB,
   RabbitMQ, JWT secret, and internal token). Alipay, Qiniu, AI and SMTP credentials are optional
   for a local run; the related endpoints return clear errors or verification codes can be seeded
   in Redis for local testing.
3. Start the services. Either run them from an IDE or use Maven from `shop-backend/`:

   ```bash
   mvn -pl shop-parent/shop-user    spring-boot:run
   mvn -pl shop-parent/shop-coupon  spring-boot:run
   mvn -pl shop-parent/shop-product spring-boot:run
   mvn -pl shop-parent/shop-order   spring-boot:run
   mvn -pl shop-parent/shop-kill    spring-boot:run
   mvn -pl shop-parent/shop-gateway spring-boot:run
   ```

   Or run the packaged jars:

   ```bash
   java -jar shop-parent/shop-user/target/shop-user-1.0-SNAPSHOT.jar
   # ... repeat for coupon, product, order, kill, gateway
   ```

   (`mvn install` above puts the shared `shop-common` / `shop-entity` modules into your local
   Maven repository, which is required for running a single module with `-pl`.)

4. Start the frontend (`npm run serve`) and open <http://localhost:8888/#/>.

The gateway listens on port 80 by default. If port 80 is occupied on your machine, change
`server.port` in `shop-gateway/src/main/resources/application.yml` and update
`VUE_APP_BACKEND_BASE_URL` accordingly.

## Testing

```bash
cd shop-backend
mvn test          # backend tests; no MySQL/Redis/RabbitMQ/Nacos required
```

The test suite covers JWT signing/expiry, password hashing and legacy MD5 migration, gateway
authentication/injection, user login/register/refresh/password-change flows, coupon internal-token
checks and coupon-center pagination, order pricing/coupon/ownership rules and validation, payment
behavior when Alipay is unconfigured, product price recalculation / SKU ownership / status changes,
cart quantity capping, stock deduction/restock idempotency, and MockMvc tests for product/order
query, validation, and error handling.

Frontend verification:

```bash
cd shop-frontend
npm ci
npm run build
```

> **Verification status:** backend compilation/packaging and all tests pass (56 tests in 13 test
> classes); the frontend production build succeeds. Local runtime verification with MySQL 8.0.26,
> Redis 8.12.2, RabbitMQ 4.4.2 + Erlang/OTP 29.2 and Nacos 3.0.3 started all six services, registered
> them in Nacos, rendered the frontend home/login pages, and passed the gateway API smoke chain:
> registration/login/refresh/logout, coupon grant via RabbitMQ, coupon claim, product
> page/detail, Elasticsearch-down search fallback, address, cart, order creation with MQ stock
> deduction, order pagination and 400/401 handling. Alipay sandbox, SMTP, Qiniu, AI and
> Elasticsearch itself were not available for end-to-end checks; see
> [docs/local-verification.md](docs/local-verification.md) and Known Limitations.

## API Documentation

See [docs/api.md](docs/api.md). All endpoints are exposed through the gateway under `/api/shop/**`.

Response conventions differ by module:

- `shop-user` returns raw data and uses HTTP 400 + `{"message": "..."}` for business errors.
- `shop-coupon`, `shop-product`, `shop-order`, and `shop-kill` return the unified envelope
  `{"code": 200, "msg": "ok", "data": ...}`; business errors use HTTP 400 + `code=400`.

## Known Limitations

- Elasticsearch, Redis, RabbitMQ, Nacos, and MySQL must be provisioned separately; the repository
  does not ship a Docker Compose file or embedded infrastructure.
- Alipay sandbox integration was verified only up to the "not configured" path. Set
  `ALIPAY_APP_ID`, `ALIPAY_PRIVATE_KEY`, and `ALIPAY_PUBLIC_KEY` to enable the payment flow;
  without them `shop-order` still starts and the payment endpoints return a clear business error.
- Authorization has no admin/merchant role: product management, coupon creation, and flash-sale
  activity management endpoints require login only. Do not expose them to untrusted users without
  adding role checks. Login/registration have no rate limiting, order creation has no idempotency
  token, CORS currently allows any origin, and the refresh cookie is HttpOnly without an explicit
  production `Secure`/`SameSite` policy; treat these as production-hardening items.
- The local ONNX embedding model (`bge-small-zh-v1.5`) is **not** bundled. Download
  `onnx/model.onnx` and `tokenizer.json` into
  `shop-product/src/main/resources/onnx/`, or switch `shop.ai.embedding.provider` to `zhipuai`.
- `shop-store` and `shop-admin` are placeholder modules and contain only a sample `Main` class.
- Database scripts are not Flyway/Liquibase migrations; destructive seed scripts must be used with
  care.
- The frontend loads the Qiniu JS SDK from jsDelivr in `public/index.html`, so avatar/product
  uploads require internet access to that CDN.

## Contributing

Contributions are welcome. Please read [CONTRIBUTING.md](CONTRIBUTING.md) before opening an issue
or pull request. In short: do not commit secrets, keep changes focused, run backend tests and the
frontend build, and write clear commit messages.

## License

This project is licensed under the **Mulan Permissive Software License, Version 2 (Mulan PSL v2)**.
See [LICENSE](LICENSE) for the full text.
