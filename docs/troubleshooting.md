# Troubleshooting

This page lists common problems encountered while configuring, building, and running E-commerce Platform.
Always start by reading the startup log of the failing service — Spring Boot/Binding errors usually
name the missing property explicitly.

## Startup and configuration

### `jwt.secret 未配置或长度不足 32 字节` / `jwt.secret ... JWT_SECRET`

`JwtUtil` validates the shared signing secret at startup and requires at least 32 bytes.

- Set `JWT_SECRET` to a random string of at least 32 bytes for **every** service.
- Generate one with `openssl rand -base64 48` and use the same value everywhere.

### Payment endpoints return `支付宝支付未配置...`

`shop-order` starts even when Alipay credentials are missing; the client is created lazily and
payment operations fail with a clear business error instead.

- Set `ALIPAY_APP_ID`, `ALIPAY_PRIVATE_KEY`, and `ALIPAY_PUBLIC_KEY` (plus `ALIPAY_GATEWAY` if not
  using the sandbox default).
- The private key must be the application private key in PKCS8 form **without** `-----BEGIN...`
  headers, and must not contain line breaks.
- If you do not need payments, the other services and the non-payment parts of `shop-order` remain
  usable; the payment endpoints and async notify path stay unavailable until configured.

### `Access denied for user 'root'@'localhost'` / `Unknown database 'shop_platform'`

- Create the database and run the SQL scripts from [database.md](database.md).
- Check `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`.
- The default URL in `application.yml` points to `localhost:3306/shop_platform`; the old committed
  configuration pointed to a private LAN address, which is not reachable on most developer machines.

### `Unable to connect to Redis` / connection refused

- Start Redis and set `REDIS_HOST` / `REDIS_PORT`.
- The migrated configuration defaults to port **6379**; an earlier private environment used
  `6378`. If your Redis is on a non-standard port, set `REDIS_PORT` explicitly.

### RabbitMQ `ACCESS_REFUSED` or connection refused

- Start RabbitMQ and set `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_VHOST`,
  `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD`.
- Username/password are intentionally blank in the committed YAML; a blank credential will not
  connect.

### Nacos connection errors / `503` from the gateway

- Start Nacos in standalone mode (`startup.cmd -m standalone` on Windows or
  `sh startup.sh -m standalone` on Unix) and verify `NACOS_SERVER_ADDR` (default
  `localhost:8848`).
- All services must register successfully; if one service is down, gateway routes to it fail.
- Nacos 3.x (verified with 3.0.3) requires non-empty
  `nacos.core.auth.server.identity.key` / `.value`, and a valid token secret when admin/console auth
  is enabled (it is enabled by default); otherwise startup fails with `Empty identity`. Set these in
  Nacos's `conf/application.properties` and restart.

### `Port 80 was already in use` or permission denied on Windows

- Change `server.port` in `shop-gateway/src/main/resources/application.yml` to another port, then
  update `VUE_APP_BACKEND_BASE_URL` in the frontend and set `ALIPAY_BASE_URL` accordingly.

## Database scripts

### `Duplicate column name 'pay_status'` / `'coupon_id'`

The current `shop_order.sql` already includes the payment and coupon/restock columns. The legacy
upgrade scripts (`order_add_pay.sql`, `shop_order_upgrade.sql`) are only for older databases and
must not be run again on a fresh schema.

### `Table 'shop_platform.t_user_coupon' doesn't exist` while running `shop_category.sql`

`shop_category.sql` inserts demo user coupons and requires `t_user`/`t_coupon`/`t_user_coupon`
tables. Run `shop_user.sql` and `shop_coupon.sql` first, then `shop_product.sql`,
`shop_category.sql`, `shop_order.sql`, `shop_kill.sql`.

### Duplicate SKUs after running `add_missing_skus.sql`

The current `shop_product.sql` already contains all SKU combinations. `add_missing_skus.sql` is a
legacy patch for older databases; do not run it on a fresh database, and if you need to remove
duplicates, delete the duplicated rows (or rerun the destructive `shop_product.sql` on a demo
database after backing up).

### Chinese text is garbled when importing SQL

Run the MySQL CLI with `--default-character-set=utf8mb4`, for example:

```bash
mysql --default-character-set=utf8mb4 -u root -p shop_platform < shop_category.sql
```

### Existing database cannot store BCrypt hashes

New passwords are BCrypt hashes (60 characters). If your existing `t_user.upass` column is shorter
(for example `VARCHAR(32)` from the old MD5 design), widen it first:

```sql
ALTER TABLE t_user MODIFY COLUMN upass VARCHAR(255) NOT NULL;
```

Legacy MD5 hashes in existing rows keep working and are upgraded to BCrypt on the next successful
login as long as the column is wide enough.

## Build and tests

### Maven: `Could not find artifact com.ecommerce:shop-entity:jar:1.0-SNAPSHOT`

Running only one module (for example `mvn -pl shop-parent/shop-user test`) requires the sibling
modules to be available in your local repository. Either run the full reactor from
`shop-backend/` (`mvn test` / `mvn package`) or run `mvn -DskipTests install` first.

### Tests fail with `MybatisPlus can not find lambda cache for this entity`

Plain unit tests do not start Spring/MyBatis. Tests that build MyBatis-Plus `Lambda*Wrapper`
instances must initialize the entity `TableInfo` first (the existing tests do this with
`TableInfoHelper.initTableInfo`). Add the same initialization in new tests that use lambda wrappers.

### Frontend build warnings: `asset size limit` / `eval` in lodash

The Vue CLI build prints performance warnings about large vendor chunks and an `eval` warning from
`element-ui`'s bundled `lodash`. These are warnings, not failures; `npm run build` still completes.
They are known limitations of the current dependency set.

### Node/OpenSSL error during `npm run serve` (older Node setups)

The project was verified with Node.js 22 and Vue CLI 5. If you hit `ERR_OSSL_EVP_UNSUPPORTED` with
an older toolchain, use a supported Node LTS version (18/20/22) or, as a last resort, set
`NODE_OPTIONS=--openssl-legacy-provider`.

### Frontend changes to `.env` have no effect

`VUE_APP_*` values are inlined at build/dev-server start. Restart `npm run serve` or rebuild after
editing `.env`.

## Runtime behaviour

### Requests return non-401 404 or 503 through the gateway

- Verify the target service is running and registered in Nacos.
- Check `spring.application.name` and the gateway route predicates.
- The gateway must run on port 80 (or the frontend must point at its configured port).

### Login works but refresh fails / repeated 401

- The refresh token is stored in an HttpOnly cookie. Ensure the frontend sends credentials
  (`withCredentials: true`; already configured) and that you access the frontend and gateway through
  hostnames that are same-site (both `localhost` in local development).
- Check `REDIS_HOST`/`REDIS_PORT`: refresh tokens and captcha codes live in Redis.
- Changing the password/resetting it invalidates all of a user's refresh tokens by design.

### Email verification codes are not received or sending fails

- Set `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`.
- For 163/QQ mail, the password is usually an SMTP authorization code, not the web login password.
- Port 465 with SSL is used by default; make sure outbound access to the SMTP server is allowed.
- Registration codes and reset codes expire after 5 minutes.

### `七牛云存储未配置` when uploading an avatar/product image

Set `QINIU_ACCESS_KEY`, `QINIU_SECRET_KEY`, `QINIU_BUCKET`, and `OSS_DOMAIN` (and the frontend
`VUE_APP_OSS_DOMAIN`). Without them the upload-token endpoint returns a clear error instead of
calling the SDK with empty credentials. The frontend also loads the Qiniu browser SDK from
jsDelivr; if that CDN is blocked, `window.qiniu` will be missing and uploads fail with an SDK error.

### AI endpoints return "未配置 DEEPSEEK_API_KEY" / "未配置 ZHIPU_API_KEY"

This is expected when the optional AI keys are absent; the rest of the product service remains
usable. Set `DEEPSEEK_API_KEY` and/or `ZHIPU_API_KEY` to enable the corresponding features.

### Recommendation/embedding feature fails to start or throws model-file errors

The ONNX model files are not shipped with the repository. Download `model.onnx` and
`tokenizer.json` for `bge-small-zh-v1.5` into
`shop-product/src/main/resources/onnx/`, or set `shop.ai.embedding.provider: zhipuai` and configure
`ZHIPU_API_KEY`. The vector store also requires a reachable Elasticsearch.

### Elasticsearch unavailable

Product startup and normal product browsing still work; search logs a warning and falls back to a
database `LIKE` query (without highlights). Restore Elasticsearch and call the search-sync endpoint
or restart the service to rebuild the index. `ES_URIS` controls the endpoint.

### Alipay notifications never arrive locally

Alipay's asynchronous notification is server-to-server and cannot reach `localhost`. Use a tunnel
and set `ALIPAY_BASE_URL` (or `ALIPAY_NOTIFY_URL`/`ALIPAY_RETURN_URL`) to a public address. The
frontend's pay-result page polls the active query endpoint as a fallback.

### Old Gitee history contains credentials

Treat any credential that appeared in the old repository as compromised: rotate it in the
corresponding platform even though the new repository's files and rewritten history are clean. Do
not merge the old history into the new repository without re-applying secret scrubbing.
