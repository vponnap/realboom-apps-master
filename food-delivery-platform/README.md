# Food Delivery Customer Platform

Production-oriented modular-monolith foundation for an original food delivery customer product. The first milestone includes JWT registration/login/refresh/logout, MongoDB persistence, Redis/Kafka configuration, standardized responses, central errors, correlation IDs, security headers, Flutter networking/state/storage foundations, and Docker infrastructure.

## Run infrastructure and backend

1. Copy `.env.example` to `.env` and replace `JWT_SECRET`.
2. Run `docker compose up --build`.
3. Health check: `GET http://localhost:8080/actuator/health`.

Auth endpoints are under `/api/v1/auth`: `register`, `login`, `refresh`, and `logout`. Logout is client-side in this milestone; refresh-token revocation/rotation belongs with the OTP/session Redis implementation.

## Local development

Backend requires Java 21 and Maven 3.9+. Run `mvn test` in `backend/`.

Flutter requires Flutter 3.29+ and Dart 3.7+. Run `flutter pub get`, then `flutter analyze` and `flutter test` in `mobile/`. Android emulator API base URL is `http://10.0.2.2:8080`; override with `--dart-define=API_BASE_URL=...`.

## Architecture

Backend package boundaries mirror future services while remaining one deployable application: `auth`, `customer`, `address`, `restaurant`, `category`, `catalog`, `food`, `search`, `favorite`, `cart`, `coupon`, `checkout`, `order`, `payment`, `review`, `profile`, `notification`, `delivery`, `kafka`, `redis`, `security`, `config`, `common`, and `exception`. Controllers expose DTOs only.

The mobile app uses feature folders plus shared `core` services. Riverpod owns state, Dio handles APIs, and secure storage owns tokens.

## Franchise sales journal (Royal Food → Rider_FranchiseService)

Royal Food computes no commission. Each delivered, paid order is posted to the franchise ledger, which shares it by the commission plan in force (platform, franchise owner, agent, referrer, restaurant, tax) and books every share in Wallet as one journal (docs/FRANCHISE_PLAN.md, step 12; contract in `Rider_FranchiseService` `InternalLedgerController`). Package `sales` (`domain` / `application` / `adapter` / `config`).

**What is sent.** `POST /api/v1/franchise/internal/ledger/postings` with the `X-Rider-Service-Token` header and `Idempotency-Key = eventId`:

| Field | Value |
|---|---|
| `tenantId` | `FOOD_SALES_JOURNAL_TENANT_ID` (this product has no organizations of its own) |
| `eventId` | `food-order-delivered:<orderId>` (stable: the ledger stores it once) |
| `eventType` | `FOOD_ORDER_DELIVERED` |
| `vertical` | `FOOD_DELIVER_APP` (UAM application catalogue) |
| `gross` | `{code: "INR", value: <order total, scale 2>}` |
| `occurredOn` | delivery day in `Asia/Kolkata` |
| `providerUserId` | restaurant's `ownerUserId` (the owner's platform/UAM user id; new optional field on `restaurants`) |
| `cityCode` | restaurant's `cityCode`, else its `city` upper-cased (`New Delhi` → `NEW_DELHI`, max 20) |
| `customerUserId` | the order's customer id (this product's own account id, for attribution under `FOOD_DELIVER_APP`) |
| `payment` | `GATEWAY` when the order's payment succeeded (Razorpay), `CASH` when the driver confirmed collecting it; `WALLET` (with `payerUserId`) is supported by the contract but not offered at checkout |
| `franchiseId` | not sent: the franchise is resolved by the franchise service from the city |

**When.** Every transition to `DELIVERED` (driver completion, delivery tracking, admin status change) records the sale in the `food_sales` outbox **before** the order is saved, so a crash cannot lose it. A background run (every 30 s) claims due rows atomically with a lease (safe on several instances) and re-reads the order:
- cancelled/refunded or missing order → `CANCELLED`, nothing sent;
- not delivered yet, payment not confirmed / cash not collected, or a cash sale whose restaurant has no `ownerUserId` (the contract needs the provider who kept the cash) → waits (`WAITING_DELIVERY`, `WAITING_PAYMENT`, `WAITING_PROVIDER`);
- otherwise posted. Only `wallet = SALE_BOOKED` in the answer marks it `BOOKED` (a payment is always sent). Any other answer (`SALES_JOURNAL_DISABLED`, `SALE_REVERSED`, …), `409 SALE_REFUSED`, or a refusal (400/404/409/422, e.g. no plan yet) backs off; an outage (5xx, 401/403, timeout) backs off and ends the run.
- Backoff doubles from 1 min to 6 h; after 50 attempts the row is `PARKED` for an operator (`db.food_sales.find({status:"PARKED"})`; set `status:"PENDING", attempts:0, nextAttemptAt:<now>` to retry).

This product is outside the Rider composite build, so it calls the franchise service with Spring `RestClient` (10 s connect/read timeouts, no inline retry) instead of `Rider_ResilientClient`; the outbox backoff is the retry.

**Configuration** (`application.properties`):

| Property | Env var | Default |
|---|---|---|
| `food.sales-journal.enabled` | `FOOD_SALES_JOURNAL_ENABLED` | `false` (Royal Food is not live; off = nothing recorded, nothing sent) |
| `food.sales-journal.franchise-base-url` | `FOOD_SALES_JOURNAL_FRANCHISE_BASE_URL` | none, required when on |
| `food.sales-journal.service-token` | `RIDER_INTERNAL_SERVICE_TOKEN` | none, required when on |
| `food.sales-journal.tenant-id` | `FOOD_SALES_JOURNAL_TENANT_ID` | none, required when on (never defaulted) |
| `food.sales-journal.app-code` | `FOOD_SALES_JOURNAL_APP_CODE` | `FOOD_DELIVER_APP` |
| `food.sales-journal.zone`, `currency`, `batch-size`, `poll-interval-ms`, `retry-base`, `retry-max`, `max-attempts`, `lease`, `timeout` | — | `Asia/Kolkata`, `INR`, `50`, `30000`, `1m`, `6h`, `50`, `2m`, `10s` |

With the journal on, the application refuses to start when the URL, token or organization is missing. The franchise service needs `franchise.sales-journal.enabled` and a `FOOD_DELIVER_APP` commission plan, otherwise sales wait.

**Platform fee.** The flat platform fee in the cart (`CartService`) is a price line the customer pays and stays part of the order total (the sale's gross); it is not a commission and nothing splits money with it. Admin analytics returns it as `platformFeeCollected`; `platformRevenue` (the platform's take) is the local fee sum only while the journal is off, and `null` when it is on, because the platform's share then comes from the franchise ledger. The driver's `driverEarning` on delivery assignments is unchanged (out of scope of step 12).
