# Development Guide

This guide explains how to set up, run, test, and contribute to E-commerce Platform locally.

## 1. Verified toolchain

The migration checks were performed with:

- JDK 17.0.21 (Temurin)
- Maven 3.9.9
- Node.js 22.22.0 / npm 10.9.4
- MySQL 8.0.26 (the database server itself was not needed for unit tests)

Other recent patch/minor versions of the same major lines should work, but the versions above are
the ones that were actually verified.

## 2. Prerequisites

Start/provision the following before running the full application:

| Dependency | Purpose | Notes |
| --- | --- | --- |
| MySQL 8 | primary database `shop_platform` | execute `shop-backend/sql/*.sql` (see [database.md](database.md)) |
| Redis | captcha/codes, tokens, coupon locks, streak, cart, hot keys | default `localhost:6379` |
| RabbitMQ | coupon/order/stock/vector messages | credentials must be set via env |
| Nacos | service discovery | standalone mode is enough; default `localhost:8848` |
| Elasticsearch 8 (optional) | product full-text search and vector index | when unavailable, search falls back to MySQL |
| Alipay sandbox (optional) | payment | app id, private key, Alipay public key; `shop-order` starts without them and payment endpoints return a clear error |
| Qiniu (optional) | image upload | access/secret key + bucket + public CDN domain |
| DeepSeek / Zhipu (optional) | AI chat / vision draft | API keys |
| ONNX model files (optional) | local embeddings | not included in the repo |

## 3. Backend setup

```bash
cd shop-backend
mvn -DskipTests clean install       # compile, test-compile, and install modules to the local Maven repo
```

`install` is needed if you later run a single module with `mvn -pl ... spring-boot:run`, because the
shared `shop-common` / `shop-entity` artifacts must be resolvable from the local repository.

Configure the environment. A ready-to-copy list of variables is in
[`shop-backend/.env.example`](../shop-backend/.env.example).

**PowerShell example:**

```powershell
$env:DB_URL       = "jdbc:mysql://localhost:3306/shop_platform?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false"
$env:DB_USERNAME  = "root"
$env:DB_PASSWORD  = "<your-password>"
$env:REDIS_HOST   = "localhost"
$env:REDIS_PORT   = "6379"
$env:RABBITMQ_HOST     = "localhost"
$env:RABBITMQ_USERNAME = "<rabbitmq-user>"
$env:RABBITMQ_PASSWORD = "<rabbitmq-password>"
$env:NACOS_SERVER_ADDR = "localhost:8848"
$env:JWT_SECRET        = "<random-string-of-at-least-32-bytes>"
$env:SERVICE_INTERNAL_TOKEN = "<internal-token>"
$env:ALIPAY_APP_ID      = "<alipay-app-id>"
$env:ALIPAY_PRIVATE_KEY = "<alipay-app-private-key>"
$env:ALIPAY_PUBLIC_KEY  = "<alipay-public-key>"
```

**Bash example:**

```bash
export DB_PASSWORD='<your-password>'
export RABBITMQ_USERNAME='<rabbitmq-user>'
export RABBITMQ_PASSWORD='<rabbitmq-password>'
export JWT_SECRET="$(openssl rand -base64 48)"
export SERVICE_INTERNAL_TOKEN="$(openssl rand -hex 24)"
export ALIPAY_APP_ID='<alipay-app-id>'
export ALIPAY_PRIVATE_KEY='<alipay-app-private-key>'
export ALIPAY_PUBLIC_KEY='<alipay-public-key>'
```

Notes:

- `JWT_SECRET` must be at least 32 bytes; otherwise the service fails at startup.
- `shop-order` starts with an incomplete/blank Alipay configuration; the client is created lazily and
  payment endpoints return a clear business error until the credentials are set.
- RabbitMQ and DB credentials are intentionally empty in the committed YAML; set them explicitly.
- `shop-coupon` and `shop-user` must share the same `SERVICE_INTERNAL_TOKEN` for the internal grant
  endpoints. When the token is blank, those endpoints reject every request.

### Running the services

Start them from an IDE (run the launcher classes) or from Maven:

```bash
cd shop-backend
mvn -pl shop-parent/shop-user    spring-boot:run
mvn -pl shop-parent/shop-coupon  spring-boot:run
mvn -pl shop-parent/shop-product spring-boot:run
mvn -pl shop-parent/shop-order   spring-boot:run
mvn -pl shop-parent/shop-kill    spring-boot:run
mvn -pl shop-parent/shop-gateway spring-boot:run
```

After `mvn package`, each service also produces an executable jar, for example:

```bash
java -jar shop-parent/shop-user/target/shop-user-1.0-SNAPSHOT.jar
```

Bring Nacos, MySQL, Redis, and RabbitMQ up first. Alipay credentials are optional for starting the
services; set them to exercise real payment endpoints. The gateway listens on port 80.

## 4. Frontend setup

```bash
cd shop-frontend
cp .env.example .env
# edit .env: VUE_APP_BACKEND_BASE_URL, VUE_APP_FRONTEND_BASE_URL, VUE_APP_OSS_DOMAIN
npm ci
npm run serve      # http://localhost:8888
```

Production build:

```bash
npm run build      # output in shop-frontend/dist
```

`.env` is ignored by Git; commit only `.env.example`. `VUE_APP_*` values are embedded at build
time, so rebuild after any change.

## 5. Tests

```bash
cd shop-backend
mvn test
```

The test suite does not require MySQL, Redis, RabbitMQ, Nacos, or Elasticsearch. It covers:

- `JwtUtil`: token creation/parsing, wrong-secret and expired tokens, startup validation.
- `PasswordUtil`: BCrypt hash/verify, legacy MD5 verification and upgrade detection.
- `AuthGlobalFilter`: 401 for missing/invalid tokens, public whitelist, header injection and
  stripping of forged `userId`/`uname` headers.
- `UserServiceImpl`: login (BCrypt and legacy MD5 upgrade), registration with email code and
  password hashing, invalid code/short password rejection, refresh-token rotation and deleted-user
  handling, password change.
- `CouponController`: internal-token rejection (wrong/missing/blank config) and success path.
- `OrderServiceImpl`: server-side pricing, address ownership, missing stock, percentage coupon
  discount, coupon ownership and concurrent coupon usage guard.
- `PayServiceImpl`: payment behavior and notify handling when Alipay is not configured.
- `OrderConsumeServiceImpl`: stock deduction, insufficient-stock rollback path, idempotent skip and
  restock guard.
- `CouponServiceImpl`: coupon-center pagination when login-reward and manual coupons are merged.
- `CarServiceImpl`: cart quantity capping and Redis-empty database fallback.
- `ProductServiceImpl`: lowest-price recalculation from SKUs, SKU ownership check on update,
  status validation and offline event publishing.
- `ProductController` / `OrderController` MockMvc tests: query/pagination parameter forwarding,
  validation messages and unified 400 error handling.

Frontend checks:

```bash
cd shop-frontend
npm ci
npm run build
```

## 6. Coding and commit conventions

- Follow the existing package layout (`controller`, `service`, `mapper`, `entity`, `dto`, `vo`,
  `config`) and keep each microservice self-contained.
- Do not add real credentials, personal data, or environment-specific host names to the repository.
  Add new configuration to `application.yml` as `${ENV_VAR:default}` and document it in
  `shop-backend/.env.example` and the READMEs.
- Keep SQL in MyBatis XML/annotations and use parameterized queries. Do not build SQL with string
  concatenation from user input.
- Prefer constructor injection for new classes; validate ownership/authentication on every endpoint
  that accepts ids.
- Use the existing response conventions: `R<T>` envelope for coupon/product/order/kill; raw values
  plus HTTP 400 `{"message": ...}` for user.
- Commit messages follow the Conventional Commits style used in the migration, for example:
  - `feat: add product management`
  - `fix: resolve order status validation`
  - `docs: improve project documentation`
  - `test: add user service tests`
  - `refactor: simplify service implementation`
- Keep commits focused; explain "why" in the body when changing behaviour.

## 7. Database changes

- Add new tables/columns in an idempotent SQL script with clear comments.
- Update `docs/database.md` and the initialization order in the READMEs.
- Never edit an already-applied destructive seed script without noting the migration path for
  existing databases.

## 8. Migration notes and verification status

The repository is maintained on GitHub (`hifi-xixi/ShopProject`).

- The original Git history contained hard-coded real credentials (mail password, Qiniu keys,
  Alipay sandbox keys, internal token, JWT secret). All of them were removed from the current tree
  and from the rewritten history. If you have any clone of the old repository, **rotate those
  credentials**; deleting them from files is not enough if the old values were exposed.
- Because the history was rewritten, commit hashes of the migrated repository differ from the
  original Gitee repository. Do not merge the old history back in without being aware of the
  credentials it contains.
- Verified locally (see [local-verification.md](local-verification.md) for versions and commands):
  - backend compiles and packages successfully with JDK 17 / Maven 3.9;
  - backend tests pass (56 tests in 13 test classes) and the frontend `npm ci` / `npm run build`
    succeed with Node.js 22 / npm 10;
  - all six services start with MySQL 8, Redis 8.12.2, RabbitMQ 4.4.2 + Erlang/OTP 29.2 and Nacos
    3.0.3, and register in Nacos;
  - the gateway passes the core API smoke chain: registration/login/refresh/logout, coupon grant via
    RabbitMQ, coupon claim, product page/detail, Elasticsearch-down search fallback, address, cart,
    order creation with MQ stock deduction, order pagination and 400/401 error handling;
  - the frontend dev server renders the home and login pages in headless Edge.
- Not verified locally:
  - real Alipay sandbox notify/query/close (only the clear "not configured" error was checked);
  - SMTP email delivery (a registration code was seeded into Redis for the smoke test);
  - Qiniu uploads, DeepSeek/Zhipu AI calls, the local ONNX model, and Elasticsearch-backed search;
  - the full flash-sale order flow (only the activity list endpoint was checked);
  - browser UI interactions beyond rendering the home/login pages.

## 9. Troubleshooting

See [troubleshooting.md](troubleshooting.md) for common startup, configuration, and build issues.
