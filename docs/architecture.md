# Architecture

This document describes how the modules of E-commerce Platform cooperate at runtime. For a quick overview
see the diagram in [README.md](../README.md); for tables see [database.md](database.md).

## 1. Service topology

| Module | Port | Main entry class | Responsibilities |
| --- | --- | --- | --- |
| `shop-gateway` | 80 | `com.ecommerce.GatewayLauncher` | single entry point, JWT verification, routing, CORS |
| `shop-user` | 8081 | `com.ecommerce.ShopUserLauncher` | accounts, tokens, profile, addresses, mail codes, upload token |
| `shop-coupon` | 8082 | `com.ecommerce.CouponLauncher` | coupon templates, claiming, rewards, restoration |
| `shop-product` | 8083 | `com.ecommerce.ProductLauncher` | products, categories, cart, search, hot ranking, AI |
| `shop-order` | 8084 | `com.ecommerce.OrderLauncher` | orders, payment, timeout/stock compensation |
| `shop-kill` | 8085 | `com.ecommerce.KillLauncher` | flash-sale activities and orders |

`shop-common` (JWT, password utilities, response envelope) and `shop-entity` (database entities)
are shared libraries. `shop-store` and `shop-admin` are placeholders without runtime code.

All business services register in **Nacos** (`spring.cloud.nacos.discovery.server-addr`, configured
by `NACOS_SERVER_ADDR`) and the gateway routes to `lb://<service-name>`.

## 2. Request path and authentication

1. The Vue frontend calls the gateway at `http://<gateway>/api/shop/<module>/...`.
2. `AuthGlobalFilter` (order `-100`, before routing) checks the path:
   - exact whitelist and prefix whitelist bypass mandatory authentication;
   - otherwise, a valid `Authorization: Bearer <accessToken>` is required, or the gateway returns
     HTTP 401.
3. On success, the filter removes any client-supplied `userId` / `uname` headers, parses the JWT,
   and injects the trusted `userId` and `uname` values before forwarding.
4. `StripPrefix=1` removes `/api`, so `shop-user` receives `/shop/user/...`.

The whitelist covers login/register/captcha/email-code endpoints, refresh/logout, password-reset
endpoints, the coupon center, product page/search/detail/image/recommend, category tree, Alipay
notify/return callbacks, and the seckill activity list. Whitelisted endpoints still receive user
headers when a valid token is present.

### Token model

- **Access token**: HS256 JWT containing `uid`, `uname`, issued-at and expiry
  (`JWT_EXPIRE`, default 15 minutes). Every service validates it with the shared `JWT_SECRET`.
- **Refresh token**: 256-bit random URL-safe string, stored in Redis for 7 days under
  `token:refresh:<token>` → `uid`, and delivered to the browser as an `HttpOnly` cookie named
  `refresh_token`.
- `/shop/user/refresh` loads the uid from Redis, rotates the refresh token (old one deleted, a new
  one stored), and returns a new access token.
- Password change/reset deletes every `token:refresh:*` entry belonging to that user, forcing
  re-login.

`JWT_SECRET` is validated at startup by `JwtUtil`; it must be at least 32 bytes.

## 3. Registration and login flows

**Registration**

1. `GET /api/shop/user/verify?key=...` generates a captcha image and stores its lower-cased answer
   in Redis (`captcha:<key>`, 5 minutes).
2. `sendMail` validates and consumes the captcha, generates a 6-character code, stores
   `mailCode:<email>` for 5 minutes, and sends it through SMTP.
3. `register` validates the email code (and deletes it), checks uniqueness of username/email/phone,
   hashes the password with BCrypt, inserts the user, and publishes the user id to the
   `exchange.direct.coupon` exchange with routing key `coupon.register`.
4. `shop-coupon` consumes that message and grants all active new-user coupons
   (`grant_type=1`, `grant_scene=1`).

**Login**

1. The user is loaded by username; the password is verified with BCrypt. Legacy 32-char MD5 hashes
   are still accepted and are transparently replaced by a BCrypt hash on successful login.
2. A login message (`coupon.login`) is published; `shop-coupon` records the user's consecutive
   login streak in Redis (`login:streak:<uid>`).
3. An access token and refresh token are issued as described above.

Registration/login must not fail when RabbitMQ is unavailable: the user service logs coupon-message
failures instead of propagating them.

## 4. Coupons

- Coupon templates live in `t_coupon`; user-owned coupons live in `t_user_coupon`.
- **Claiming** (`POST /shop/coupon/claim/{cid}`):
  1. validate coupon status, grant rule, validity window, and per-user limit;
  2. acquire a Redis lock `coupon:lock:<cid>` with `SET NX PX` (10 s, unique value) and release it
     with a Lua compare-and-delete script;
  3. atomically execute
     `UPDATE t_coupon SET send_count = send_count + 1 WHERE cid = ? AND (total = -1 OR send_count < total)`;
  4. insert a `t_user_coupon` row with a snapshot of the validity period.
  The unique key `(uid, cid)` is the final guard against duplicate claims under concurrency.
- **Consecutive-login reward**: reaching 7 consecutive days makes the reward coupon claimable in the
  coupon center; once claimed, the history row in `t_user_coupon` prevents a second claim.
- **Restoration**: when an order is cancelled/timed out, the order service publishes
  `coupon.restore` with the user-coupon id; the coupon service sets `use_status` back to 1 and clears
  the order reference only if it is currently used.

## 5. Order lifecycle

`POST /api/shop/order/create` runs inside a database transaction:

1. For each item, load the SKU and product; take the price from the SKU (never trust the client).
2. Load the shipping address and verify it belongs to the current user.
3. If a coupon is used, verify ownership, status, validity window, and threshold; compute the
   discount (percentage: `discount_value=90` means 9折; fixed/threshold: subtract the value, capped
   at the order total) and mark the user coupon as used.
4. Insert the order (`status=1` pending) and items (`t_order_item` snapshots).
5. Through the transactional outbox (`MqMessageSender` + `t_message_record`), record and later send:
   - `order.create` to `exchange.direct.order` (stock deduction);
   - `order.delay` to `exchange.direct.order.delay` (30-minute timeout monitor).

`shop-product` consumes `order.create`, deducts stock, and sets the order to confirmed or failed.
Timeout messages route through a delayed queue into `queue.order.timeout`; `OrderTimeoutListener`
closes unpaid orders and triggers compensation. Cancellation/timeout performs an atomic
conditional update of `pay_status`, publishes `order.restock` (guarded by `restock_status` to avoid
double restock), and publishes `coupon.restore` when a coupon was used.

## 6. Payment (Alipay sandbox)

- `shop-order` lazily builds a singleton `AlipayClient` from `ALIPAY_*` environment variables on the
  first payment operation. Missing gateway/app id/private key/Alipay public key does not block
  startup; payment endpoints return a clear business error and async notifications return `failure`
  until the credentials are configured.
- `POST /shop/order/pay/prepay` creates an Alipay page-payment request and returns the form HTML to
  the frontend, which submits it to the sandbox cashier.
- `POST /shop/order/pay/notify` verifies the signature, checks the trade status and amount, and
  idempotently marks the order paid (trade number, pay time).
- `GET /shop/order/pay/return` verifies the synchronous return and redirects to the frontend result
  page; `GET /shop/order/pay/query` actively queries Alipay as a fallback when notifications are
  missed; `POST /shop/order/pay/close` closes an unpaid order.

Alipay server-to-server notifications require a publicly reachable `notify-url`; for local
development use a tunnel and set `ALIPAY_BASE_URL` or `ALIPAY_NOTIFY_URL`.

## 7. Product search, hot ranking, and cart

- **Search**: product writes update an Elasticsearch index named `product`. Search uses a
  multi-match query across `pname^3`, `subName^2`, `brandName^2`, `categoryName`, `detail`, filters
  by status/category, supports sorting (`default`, `salesDesc`, `priceAsc`, `priceDesc`,
  `ratingDesc`), and highlights `pname`/`subName` with `<em>`. If Elasticsearch throws, the service
  logs a warning and falls back to a MySQL `LIKE` query. Elasticsearch being down does not block
  startup.
- **Hot ranking**: product detail views record a HyperLogLog UV (`product:uv:<pid>`) and a PV counter
  (`product:pv:<pid>`) in Redis. A scheduled task periodically computes a hot score into the
  `product:hot` sorted set; the home page reads that sorted set and falls back to sales/rating when it
  is empty.
- **Cart**: the shopping cart is Redis-first, with `t_car` as persistent fallback; a scheduled task
  synchronizes cart data.

## 8. AI features (all optional)

- **Customer-service chat**: Spring AI DeepSeek chat model with tool calling for product, stock,
  order, and coupon queries; conversation memory is stored in Redis. Missing `DEEPSEEK_API_KEY`
  produces a clear business error rather than blocking service startup.
- **Image-to-product-draft**: Zhipu GLM-4V vision model generates a draft from a product image;
  requires `ZHIPU_API_KEY` and `OSS_DOMAIN`.
- **Semantic recommendations**: local ONNX `bge-small-zh-v1.5` embeddings (`provider=transformers`)
  or Zhipu `embedding-3` (`provider=zhipuai`), stored in an Elasticsearch vector index
  (`product_vector`). The ONNX model files are not included in the repository; download
  `onnx/model.onnx` and `onnx/tokenizer.json` into
  `shop-product/src/main/resources/onnx/`, or switch the provider to `zhipuai`.
- Product add/update/status changes publish `ProductVectorEvent`; listeners rebuild or remove the
  vector after transaction commit.

## 9. Flash sales (`shop-kill`)

- Activities are stored in `t_kill_activity` with stock in `t_kill_stock`; scheduled tasks preheat
  activities at start time (writing remaining stock into Redis) and end expired activities.
- Order creation uses a Redis Lua script for atomic "idempotency check + stock check + stock
  decrement", with a database conditional update as the fallback safety net.
- `t_kill_order` has a unique key `(activity_id, user_id)` so a user cannot create two orders for the
  same activity. Order timeout messages are handled through RabbitMQ, and outbox records use
  `t_message_record`.

## 10. Security notes (as of the migration)

- No credentials are stored in the repository; see `shop-backend/.env.example` and
  `shop-frontend/.env.example`.
- Passwords are BCrypt-hashed with transparent migration from legacy MD5 hashes.
- The internal coupon endpoints require a non-blank `SERVICE_INTERNAL_TOKEN` and compare it in
  constant time; when the token is not configured, every internal request is rejected.
- `JWT_SECRET` must be at least 32 bytes and is validated at startup.
- The gateway strips client-supplied identity headers and only trusts claims from a verified JWT.
- The Qiniu upload-token endpoint returns an explicit error instead of calling the SDK with empty
  credentials.

Known areas that remain intentionally simple for a learning project: no rate limiting on login/email
endpoints, no captcha on login, no audit log, no production-grade key rotation, and the gateway
allows any origin for CORS with credentials enabled.
