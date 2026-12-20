# Local Verification Record

This document records the local end-to-end verification performed for the open-source release. It
complements the historical migration notes in [development.md](development.md). The run used only
fresh/demo data and locally generated secrets; no credentials are stored in the repository.

## 1. Environment

| Component | Version / note |
| --- | --- |
| OS | Windows 11 (x64) |
| JDK | 17.0.21 |
| Maven | 3.9.9 |
| Node.js / npm | 22.22.0 / 10.9.4 |
| MySQL | 8.0.26; database `shop_platform` created from the six scripts in `shop-backend/sql/` |
| Redis | 8.12.2 (Windows portable build), `localhost:6379` |
| RabbitMQ | 4.4.2 with Erlang/OTP 29.2, `localhost:5672` |
| Nacos | 3.0.3 standalone; HTTP `8848`, gRPC `9848`/`9849`, console `8080` |
| Gateway / services | 80 / 8081–8085 |
| Frontend | Vue CLI dev server on `http://localhost:8888` |

Not installed in this environment: Docker, WSL, Elasticsearch, and external payment/storage/AI
accounts. Docker Compose was therefore evaluated but not added; the middleware was started directly.

### Middleware notes

- Nacos 3.0.3 starts with admin/console authentication enabled by default and failed with
  `Empty identity` until `nacos.core.auth.server.identity.key` / `.value` and a token secret were
  set in `conf/application.properties`. Those values are local secrets and are not committed.
- RabbitMQ 4.4.2 is compatible with Erlang/OTP 29.2. The services use TTL + dead-letter queues for
  order timeouts, so the legacy `x-delayed-message` plugin is not required.
- `spring.ai.model.image: none` is set in `shop-product`: the Zhipu vision model is created lazily
  by application code, so the absence of `ZHIPU_API_KEY` does not block service startup.
- Alipay is optional at startup. Without `ALIPAY_APP_ID` / `ALIPAY_PRIVATE_KEY` /
  `ALIPAY_PUBLIC_KEY`, `shop-order` starts and logs a warning; payment operations return a clear
  business error.

## 2. Automated checks

| Check | Command | Result |
| --- | --- | --- |
| Backend tests | `mvn test` in `shop-backend/` | **56 tests in 13 test classes, all passing** |
| Frontend production build | `npm ci` + `npm run build` in `shop-frontend/` | passed |
| CI | GitHub Actions workflow `.github/workflows/ci.yml` | runs the backend test suite and frontend build |

New tests added during this pass cover payment behavior without Alipay configuration, coupon-center
pagination, cart quantity capping and Redis fallback, stock deduction/restock guards, order coupon
usage concurrency, MockMvc validation/error handling, and product/order query endpoints.

## 3. Runtime verification

All six backend services registered in Nacos, the gateway served `/api/**`, and the frontend home
and login pages rendered in headless Microsoft Edge.

The gateway smoke test created a fresh test user and exercised the core purchase chain:

| Step | Observed result |
| --- | --- |
| `GET /api/shop/product/page?page=1&size=2` | HTTP 200, 2 records, total 6 |
| `GET /api/shop/product/detail/1` | HTTP 200, 4 SKUs |
| `GET /api/shop/product/search?keyword=手机` (Elasticsearch down) | HTTP 200, 1 result via MySQL fallback |
| Captcha endpoint | HTTP 200; answer stored in Redis |
| Register (registration mail code seeded into Redis) | HTTP 200; user created |
| Login / refresh | HTTP 200; access token returned, refresh cookie set and rotated; password field omitted from user response |
| New-user coupon after registration | granted asynchronously via RabbitMQ; coupon id 1 appeared in "my coupons" |
| Manual coupon claim | HTTP 200; coupon id 3 appeared in "my coupons" |
| Address add | HTTP 200; address id returned |
| Cart add / list | HTTP 200; item visible |
| Order create | HTTP 200; order number returned; MQ consumer set order status to confirmed |
| Stock after order | SKU 1 stock decreased by one after MQ consumption |
| Order list `page=1&size=1` | HTTP 200, 1 record; `size=1` respected (pagination interceptor active) |
| Payment prepay without Alipay config | HTTP 400 with `支付宝支付未配置...` |
| Order list with `page=abc` | HTTP 400 with unified argument-format message |
| Order list without token | HTTP 401 |
| Logout, then refresh | refresh returns 401 and no new access token |

Coupon-center pagination was also checked against a mix of one login-reward coupon and four manual
coupons: page 1 (size 2) = `[2, 6]`, page 2 = `[5, 4]`, page 3 = `[3]`, total 5.

The only error line in the service logs was the expected Elasticsearch connection-refused message
from `shop-product` during index initialization; search fell back to MySQL as designed.

## 4. Not verified

- Real Alipay sandbox prepay/notify/return/query/close flows and server-to-server callbacks.
- SMTP delivery of registration/reset emails (the verification code was seeded directly into Redis
  for the smoke test).
- Qiniu uploads, DeepSeek/Zhipu AI calls, the local ONNX embedding model, and Elasticsearch-backed
  search (only the database fallback was exercised).
- The complete flash-sale order flow; only the public activity-list endpoint was exercised.
- Browser automation of login/cart/checkout interactions beyond rendering the home and login pages.

## 5. Remaining production-hardening notes

- There is no admin/merchant role; management endpoints require login only.
- Login/registration have no rate limiting and order creation has no idempotency token.
- CORS allows any origin by default and the refresh cookie has no explicit production
  `Secure`/`SameSite` policy.
- Database scripts are demo seed scripts with `DROP TABLE` statements; they are not migrations.

See the Known Limitations sections in [README.md](../README.md) and
[README.zh-CN.md](../README.zh-CN.md).
