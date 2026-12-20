# API Reference

All endpoints are reached through `shop-gateway` on port 80 (default) under `/api/shop/**`.
The gateway strips `/api` before forwarding, so the controller mappings listed below start with
`/shop`.

## Authentication and conventions

- Protected endpoints require `Authorization: Bearer <accessToken>`.
- Login also sets an `HttpOnly` cookie named `refresh_token`; send requests with credentials
  enabled (the frontend Axios instances already do this) so `/refresh` can rotate it.
- Missing/invalid/expired access tokens on protected endpoints return **HTTP 401** from the gateway.
- `shop-user` returns raw data; business errors are **HTTP 400** with `{"message":"..."}`.
- `shop-coupon`, `shop-product`, `shop-order`, and `shop-kill` return:
  ```json
  { "code": 200, "msg": "ok", "data": {} }
  ```
  Business errors use HTTP 400 with `code: 400` and a readable `msg`.
- Paths marked **public** are in the gateway whitelist (no token required). If a valid token is
  supplied to a public endpoint, the gateway still injects `userId`/`uname`.

## User service — `/api/shop/user/**` (port 8081)

| Method | Path | Auth | Description |
| --- | --- | --- | --- |
| GET/POST | `/api/shop/user/test` | protected | smoke test |
| GET | `/api/shop/user/verify?key=` | public | captcha image; answer stored in Redis for 5 minutes |
| GET/POST | `/api/shop/user/sendMail?mail=&key=&code=` | public | validate captcha and send registration email code |
| POST | `/api/shop/user/register?mailCode=` | public | register; JSON body: `uname`, `upass`, `email`, `phone` (+ optional profile fields) |
| POST | `/api/shop/user/login` | public | JSON body `{ "uname": "...", "upass": "..." }`; returns `accessToken` and `user`, sets `refresh_token` cookie |
| POST | `/api/shop/user/refresh` | public (cookie) | rotate refresh token; returns new `accessToken` |
| POST | `/api/shop/user/logout` | public (cookie) | delete refresh token from Redis and clear the cookie |
| POST | `/api/shop/user/changePassword` | protected | JSON body `oldPass`, `newPass`, optional `mailCode` |
| POST | `/api/shop/user/sendChangeMail` | protected | send a change-password code to the current user's email |
| POST | `/api/shop/user/sendResetCode?email=` | public | send a password-reset code; always returns success (anti-enumeration) |
| POST | `/api/shop/user/forgotPassword` | public | JSON body `email`, `code`, `newPass` |
| PUT | `/api/shop/user/updateInfo` | protected | JSON body may include `phone`, `sex`, `photo` |
| GET/POST | `/api/shop/user/getUploadToken` | protected | obtain a Qiniu upload token; fails clearly if Qiniu is unconfigured |
| GET | `/api/shop/user/address/list` | protected | list the current user's addresses |
| POST | `/api/shop/user/address/add` | protected | add an address |
| PUT | `/api/shop/user/address/update` | protected | update an owned address |
| DELETE | `/api/shop/user/address/delete/{id}` | protected | delete an owned address |
| PUT | `/api/shop/user/address/setDefault/{id}` | protected | mark an owned address as default |

Example login:

```bash
curl -i -X POST http://localhost/api/shop/user/login \
  -H "Content-Type: application/json" \
  -d '{"uname":"demo","upass":"secret123"}'
```

## Coupon service — `/api/shop/coupon/**` (port 8082)

| Method | Path | Auth | Description |
| --- | --- | --- | --- |
| POST | `/api/shop/coupon/add` | protected | create a coupon template (request body `CreateCouponDto`) |
| GET | `/api/shop/coupon/center?page=&size=` | public | coupon center; authenticated users also see streak/reward state |
| GET | `/api/shop/coupon/my?page=&size=` | protected | coupons owned by the current user |
| POST | `/api/shop/coupon/claim/{cid}` | protected | claim a manual coupon |
| GET | `/api/shop/coupon/login/reward/status` | protected | consecutive-login reward status |
| POST | `/api/shop/coupon/grant/newUser?uid=` | protected + `X-Internal-Token` | internal: grant new-user coupons |
| POST | `/api/shop/coupon/grant/loginReward?uid=` | protected + `X-Internal-Token` | internal: record/grant login reward |

Internal grant endpoints require a non-blank, matching `SERVICE_INTERNAL_TOKEN` header (compared in
constant time); otherwise they return a business error.

## Product service — `/api/shop/product/**`, `/api/shop/category/**`, `/api/shop/car/**` (port 8083)

### Products

| Method | Path | Auth | Description |
| --- | --- | --- | --- |
| POST | `/api/shop/product/add` | protected | create product + SKUs (`CreateProductDto`); lowest SKU price becomes the product price |
| PUT | `/api/shop/product/update` | protected | update product and SKUs (`UpdateProductDto`); SKU ownership is validated |
| POST | `/api/shop/product/status` | protected | take product on/off sale (`pid`, `status` 1/2) |
| GET | `/api/shop/product/page?page=&size=&categoryId=&keyword=` | public | paged products; keyword searches via Elasticsearch with DB fallback |
| GET | `/api/shop/product/search?page=&size=&categoryId=&keyword=&sort=` | public | full-text search; `sort` = `default` / `salesDesc` / `priceAsc` / `priceDesc` / `ratingDesc`; highlighted fields `highlightPname`, `highlightSubName` |
| POST | `/api/shop/product/search/sync` | protected | rebuild the Elasticsearch index |
| GET | `/api/shop/product/detail/{pid}` | public | product detail + SKUs; records UV/PV |
| GET | `/api/shop/product/img/{pid}` | public | generated placeholder image |

### AI (optional; protected unless noted)

| Method | Path | Description |
| --- | --- | --- |
| GET | `/api/shop/product/ai/recommend/{pid}` | public; similar-product recommendation based on vector search |
| POST | `/api/shop/product/ai/generate-draft` | generate a product-detail draft from an image (Zhipu vision) |
| POST | `/api/shop/product/ai/chat` | customer-service chat (DeepSeek) |
| POST | `/api/shop/product/ai/chat/stream` | streaming chat (`text/event-stream`) |
| POST | `/api/shop/product/ai/reindex` | rebuild vector index |

### Categories and cart

| Method | Path | Auth | Description |
| --- | --- | --- | --- |
| GET | `/api/shop/category/tree` | public | category tree |
| POST | `/api/shop/category/add` | protected | add category |
| GET | `/api/shop/car/list` | protected | cart contents |
| POST | `/api/shop/car/add` | protected | add item to cart |
| PUT | `/api/shop/car/update` | protected | update item quantity |
| PUT | `/api/shop/car/spec` | protected | change item SKU/spec |
| DELETE | `/api/shop/car/delete/{psid}` | protected | remove item |

## Order and payment service — `/api/shop/order/**` (port 8084)

| Method | Path | Auth | Description |
| --- | --- | --- | --- |
| POST | `/api/shop/order/create` | protected | JSON body: `items: [{psid, cnt}]`, `addressId`, optional `couponId` |
| GET | `/api/shop/order/detail/{orderNo}` | protected | order detail (ownership enforced) |
| GET | `/api/shop/order/list?page=&size=&payStatus=` | protected | current user's orders |
| POST | `/api/shop/order/pay/prepay` | protected | JSON body `{"orderNo":"..."}`; start Alipay page payment and return form HTML |
| POST | `/api/shop/order/pay/notify` | public | Alipay asynchronous notification (signature verified) |
| GET | `/api/shop/order/pay/return` | public | Alipay synchronous return; redirects to the frontend |
| GET | `/api/shop/order/pay/query?orderNo=` | protected | actively query payment status |
| POST | `/api/shop/order/pay/close` | protected | JSON body `{"orderNo":"..."}`; close an unpaid order |

## Flash-sale service — `/api/shop/kill/**` (port 8085)

| Method | Path | Auth | Description |
| --- | --- | --- | --- |
| POST | `/api/shop/kill/activity/add` | protected | create a seckill activity |
| GET | `/api/shop/kill/activity/list` | public | list seckill activities |
| POST | `/api/shop/kill/order/create` | protected | create a seckill order (Redis Lua idempotency/stock reservation + DB fallback) |
| GET | `/api/shop/kill/order/detail/{orderId}` | protected | seckill order detail |

## Error examples

Missing token on a protected endpoint:

```http
HTTP/1.1 401 Unauthorized
```

User-service business error:

```json
{ "message": "邮箱验证码错误或已过期" }
```

Envelope-style business error:

```json
{ "code": 400, "msg": "优惠券已被抢完了", "data": null }
```
