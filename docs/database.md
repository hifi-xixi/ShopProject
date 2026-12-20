# Database Guide

E-commerce Platform stores all persistent business data in a single MySQL database, `shop_platform`
(`utf8mb4`). Connection settings are supplied through `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD`.
No credentials are committed to the repository.

## 1. Initializing a fresh database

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

### Script reference

| Script | Creates / updates | Re-runnable? | Notes |
| --- | --- | --- | --- |
| `shop_user.sql` | `t_user`, `t_address` | Yes (`CREATE TABLE IF NOT EXISTS`) | New in the migration; safe on an existing database. |
| `shop_coupon.sql` | `t_coupon`, `t_user_coupon`, demo coupons 1–6 | Yes (`IF NOT EXISTS` + `INSERT IGNORE`) | New in the migration; required before `shop_category.sql`. |
| `shop_product.sql` | `t_category`, `t_product`, `t_product_stock`, `t_car` + categories/products/SKUs | **No** – drops and recreates tables | Contains the complete SKU combinations (22 rows). |
| `shop_category.sql` | Recreates `t_category`, moves products 4/5 to leaf categories, inserts demo user coupons for `uid=3` | **No** – drops `t_category` | Requires `t_coupon` and `t_user_coupon` to exist. |
| `shop_order.sql` | `t_order`, `t_order_item`, `t_message_record` | **No** – drops order tables | Contains all current columns (pay, coupon, restock marks). |
| `shop_kill.sql` | `t_kill_activity`, `t_kill_stock`, `t_kill_order`, `t_message_record` | **No** – drops kill tables | `t_message_record` uses `IF NOT EXISTS`. |

> **Back up first.** The scripts marked "No" contain `DROP TABLE` statements. They are intended
> for a fresh or disposable demo database. Never run them against data you need to keep.

### Legacy / incremental scripts (existing databases only)

| Script | When to use |
| --- | --- |
| `order_add_pay.sql` | Old `t_order` that lacks `pay_status` / `trade_no` / `pay_time`. Do **not** run after the current `shop_order.sql` (columns already exist). |
| `shop_order_upgrade.sql` | Old `t_order` that lacks `coupon_id` / `discount_amount` / `restock_status`, and databases without `t_message_record`. Not needed with the current `shop_order.sql`. |
| `add_missing_skus.sql` | Legacy patch for databases created before the extra SKU combinations were added. **Do not run on a fresh database** – the current `shop_product.sql` already contains those SKUs and re-running this script would insert duplicates. |
| `shop_user_upgrade.sql` | Old `t_user` whose `upass` column is shorter than 255 characters. Widen it before using BCrypt password hashes (legacy MD5 hashes are upgraded on login). Not needed with the current `shop_user.sql`. |

## 2. Table reference

### User domain

**`t_user`** (`shop_user.sql`)

| Column | Type | Notes |
| --- | --- | --- |
| `uid` | BIGINT PK, AUTO_INCREMENT | user id |
| `uname` | VARCHAR(64) NOT NULL | unique (`uk_uname`) |
| `upass` | VARCHAR(255) NOT NULL | BCrypt hash; legacy MD5 hashes are still accepted and upgraded on login |
| `phone` | VARCHAR(20) NULL | unique (`uk_phone`); registration validates the format |
| `email` | VARCHAR(128) NULL | unique (`uk_email`) |
| `photo` | VARCHAR(512) NULL | Qiniu key or full URL |
| `sex` | VARCHAR(8) NULL | free-form |
| `create_time` | DATETIME NULL | registration time |
| `yl1`–`yl4` | VARCHAR(255) NULL | reserved extension columns |

**`t_address`** (`shop_user.sql`)

| Column | Type | Notes |
| --- | --- | --- |
| `id` | BIGINT PK, AUTO_INCREMENT | address id |
| `uid` | BIGINT NOT NULL | owner; FK to `t_user(uid)` with `ON DELETE CASCADE` |
| `receiver` | VARCHAR(32) NOT NULL | recipient name |
| `phone` | VARCHAR(20) NOT NULL | recipient phone |
| `province`, `city`, `district` | VARCHAR(32) NULL | region |
| `detail` | VARCHAR(255) NULL | street address |
| `is_default` | TINYINT DEFAULT 0 | 0/1; the service keeps at most one default per user |
| `create_time`, `update_time` | DATETIME NULL | timestamps |

### Product domain

**`t_category`** — `cid` PK, `cname` VARCHAR(32) NOT NULL, `clevel` INT (1/2/3),
`pid` BIGINT (0 = root), timestamps, `yl1`/`yl2`.
Seeded with a three-level tree: 手机 → 智能手机 → 国产手机, 平板电脑 → 学习平板; 数码 → 键盘外设/智能穿戴.

**`t_product`** — `pid` PK, `pname` VARCHAR(64) NOT NULL, `sub_name` VARCHAR(128), `store_id`
(default 0), `brand_name` VARCHAR(32), `category_id` BIGINT, `category_name` VARCHAR(32) (denormalized),
`price` DECIMAL(10,2) (lowest SKU price, recalculated by the service), `img` VARCHAR(256),
`detail` TEXT, `sales` INT, `rating` DECIMAL(3,1), `status` INT (1 = on sale, 2 = off sale),
timestamps, `yl1`/`yl2`; index `(status, category_id, sales, rating)` supports category listing and
sorting.

**`t_product_stock`** — `psid` PK, `product_id` BIGINT NOT NULL, `stock` INT, `price` DECIMAL(10,2),
`attrs` JSON (e.g. `{"颜色":"曜石黑","内存":"8+128G"}`), timestamps, `yl1`/`yl2`; index on
`product_id`.
Product 1–6 come with complete SKU combinations in `shop_product.sql`.

**`t_car`** (shopping cart) — `id` PK, `user_id` BIGINT NOT NULL, `psid` BIGINT NOT NULL,
`cnt` INT, `selected` INT (0/1), timestamps, `yl1`/`yl2`, unique key `(user_id, psid)`.
The cart is Redis-first; this table is the persistence fallback.

### Coupon domain

**`t_coupon`** (`shop_coupon.sql`) — coupon template:

| Column | Notes |
| --- | --- |
| `cid` | PK, AUTO_INCREMENT |
| `name` | template name |
| `coupon_photo` | optional image key |
| `coupon_type` | 1 no threshold, 2 threshold discount, 3 percentage (discount_value = 90 means 9折) |
| `publish_type`, `publish_id` | 1 platform (id 0) / 2 shop |
| `grant_type`, `grant_scene` | 1 auto / 2 manual; scene 1 = new user, 2 = consecutive-login reward |
| `condition_price`, `discount_value` | threshold / discount value |
| `valid_type`, `valid_start`, `valid_end`, `valid_days` | fixed window (1) or N days after claim (2) |
| `total`, `send_count`, `limit_count` | total stock (-1 = unlimited), issued count, per-user limit |
| `status` | 1 active, 2 disabled |

**`t_user_coupon`** — a coupon held by a user: `id` PK, `uid`, `cid`, `get_time`,
`valid_start`, `valid_end` (snapshot), `use_status` (1 unused, 2 used, 3 void), `order_id`,
timestamps, `yl1`/`yl2`.
The unique key `(uid, cid)` is required by the claim flow: it prevents a user from claiming the same
coupon twice even under concurrent requests. An additional index on `(use_status, valid_end)` is
used by coupon cleanup/expiry queries.

Demo rows inserted by `shop_coupon.sql`: id 1 = new-user coupon (auto), id 2 = consecutive-login
reward coupon, ids 3–6 = manual coupons referenced by `shop_category.sql` when issuing demo coupons
to `uid=3`.

### Order domain

**`t_order`** — `id` PK, `order_no` VARCHAR(32) NOT NULL UNIQUE, `uid`, `address_id`,
`receiver_name`, `receiver_phone`, `receiver_address` (snapshots), `total_amount`,
`status` (1 pending, 2 confirmed after stock deduction, 3 failed), `pay_status` (0 unpaid, 1 paying,
2 paid, 3 closed), `trade_no`, `pay_time`, `coupon_id` (references `t_user_coupon.id`),
`discount_amount`, `restock_status` (0/1 idempotency flag), timestamps, `yl1`/`yl2`.
`receiver_phone` is `VARCHAR(20)` to match address phone values; indexes on `(uid, pay_status, id)`
and `(pay_status, update_time)` support user order listing and payment reconciliation.

**`t_order_item`** — `id` PK, `order_id`, `psid`, `product_id`, `product_name`,
`product_img`, `attrs_text`, `price`, `cnt`, `subtotal`, `create_time`, `yl1`.

**`t_message_record`** — transactional outbox used by `shop-order`: `id`, `exchange_name`,
`routing_key`, `payload`, `status` (0 pending, 1 confirmed, 2 retry limit exceeded), `retry_count`,
`next_retry_time`, timestamps.

### Flash-sale domain

**`t_kill_activity`** — `activity_id` PK, `activity_name`, `product_stock_id` (SKU id),
`kill_price`, `kill_count`, `limit_count`, `start_time`, `end_time`, `activity_status`
(0 not started, 1 running, 2 ended, 3 finished), timestamps, `yl1`/`yl2`.

**`t_kill_stock`** — `id` PK, `activity_id` UNIQUE, `stock_total` (remaining), timestamps, `yl1`/`yl2`.

**`t_kill_order`** — `order_id` PK, `activity_id`, `product_count`, `user_id`, `total_price`,
`discount`, `order_status` (0 unpaid, 1 paid, 2 closed, 3 cancelled), `pay_type`, `pay_no`,
receiver snapshot fields, `coupon_id`, timestamps, `yl1`/`yl2`;
unique `(activity_id, user_id)` enforces one order per user per activity.

## 3. Notes for contributors

- Keep schema scripts and entity classes in sync. Entities live in
  `shop-backend/shop-entity/src/main/java/com/ecommerce/entity/`.
- Do not add real credentials or personal data to SQL seed data. Use demo/virtual values only.
- If you add new tables or columns, update this document and add an idempotent upgrade script for
  existing databases.
- When using the MySQL CLI on Windows, pass `--default-character-set=utf8mb4` so Chinese comments
  and seed data are imported correctly.
