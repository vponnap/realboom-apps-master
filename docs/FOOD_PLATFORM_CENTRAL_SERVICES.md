# Food delivery on the central platform: UAM, NMS, DMS, organizations and operators

Status: plan agreed with the product owner (2026-11-08): **full move to the central services**. **Backlog**: the product owner
deferred all phases (from F1) to later on 2026-11-08; nothing below is built. It applies `CLAUDE.md` and `docs/SERVICE_BOUNDARIES.md` to `food-delivery-platform`, and the operator rules
of `docs/OPERATING_MODEL_DESIGN.md` to food orders.

## 1. Where food stands today

| Concern | Today in food-delivery-platform | Platform rule |
|---|---|---|
| Sign-in | Own HS256 JWTs (`security/JwtService`), own customer, driver and admin accounts with passwords and OTP (`customers`, `delivery_partners`, `admin_users`); UAM tokens accepted only for portal operators (`PlatformTokenService`, reads `orgWide` and `sub`) | UAM owns identity: every sign-in goes through UAM, which builds the token |
| Organizations | None: no `tenantId` anywhere | Every organization record carries `tenant_id` and every query filters on it, with isolation tests |
| Access | Role checks in `SecurityConfig` (`/api/v1/admin/**` ADMIN, `/api/v1/driver/**` DELIVERY_PARTNER); not behind the gateway | Gateway + `privilege.json`; screens and actions privilege-based; no fixed role names |
| Notifications | `notifications` collection, an FCM gateway that only logs, Kafka `notification-events`; OTPs stored in Redis but never sent | Every notification through NMS, with an origin |
| Documents | Images in the `media_images` collection (`ProfileImageService`), uploads in `AdminController` and `ProfileController` | Documents through DMS; services keep document ids |
| Payments | Calls Razorpay directly (`payment/service/RazorpayClient`) and keeps `payments` / `refunds` | Gateway traffic only in Rider_PaymentService; balances only in Rider_WalletService |
| Operator | None | Each sale fixes its operator at creation (organization, or the franchise covering its place) |
| Service calls | `RestClient` without resilience | `Rider_ResilientClient` (`ResilientCaller`), service token, correlation id |
| Tests | 12 classes, Mockito and `@WebMvcTest`; no Mongo tests | Coverage floor 70 %, target 90 %; persistence and isolation tests |

## 2. Target

### 2.1 Identity: UAM only
- Customers, drivers (delivery partners), restaurant staff and admins sign in through UAM (OTP or password, with
  `X-Organization-Code`), exactly like the ride and matrimony apps. Food issues no tokens and keeps no passwords or OTPs.
- The food backend becomes a resource server: it verifies UAM access tokens (same key as the other services, the pattern of
  `matrimonial-api` `UamTokenVerifier`) and takes the user id, `tenantId`, roles and franchise ids from the token, never from a
  request body.
- `customers`, `delivery_partners` and `admin_users` become **profiles** keyed by `(tenantId, uamUserId)` holding only food data
  (addresses, preferences, vehicle, availability). One person is one UAM account and may belong to several organizations.
- New accounts: a customer's first sign-in creates the food profile; drivers and restaurant staff are created through UAM's
  provisioning (`/api/v1/uam/internal/application-access/provision-user`) or onboarding, as matrimony does.
- Application code `FOOD_DELIVER_APP` (already known to UAM's readiness steps) for subscriptions and app access.

### 2.2 Access: gateway and privileges
- `/api/v1/food/**` is routed through Rider_ApiGateway; every endpoint gets a `privilege.json` entry (service slug `food`,
  next free ids), including self-service customer and driver endpoints, which are granted to the CUSTOMER and driver roles.
- Spring role checks become privilege checks at the gateway; admin-web wraps actions in `*rouHasPrivilege`, and its screens get
  permission keys in `rou-shared-lib`'s privilege map, screen keys and QA rows. A `food` area is added to the role builder.
- **The list of new privileges is confirmed with the product owner before it is added** (it changes who may do what).

### 2.3 Organizations
- `tenantId` on: orders, restaurants, food items, categories, coupons, coupon usages, offers, delivery assignments, delivery
  tracking, reviews, favorites, support tickets, food profiles (customers, drivers, staff), admin audit logs. Settings move to
  Rider_ConfigService (per organization and city), not a food `application_settings` collection.
- Every repository method and every `MongoTemplate` query filters on the token's organization (AdminService and
  AdminAnalyticsService carry most of the ~60 direct queries). Indexes start with `tenantId`.
- Redis keys (`cart:{customerId}`, `checkout:{customerId}`) become `cart:{tenantId}:{userId}`.
- Isolation tests per collection with an embedded Mongo (organization A's data is invisible to B), like UAM's.

### 2.4 Restaurants, operator and earnings
- A restaurant belongs to one organization and is linked to a place (`locationId` in Rider_FranchiseService's location
  reference) and a Config city; its staff are UAM users of that organization.
- **Order creation fixes the operator** from the restaurant's place, exactly as rides: UAM's model (DIRECT → the organization),
  else Rider_FranchiseService `GET /internal/operator` (FRANCHISE → the covering franchise). No covering franchise:
  `FOOD_AREA_NOT_SERVED` (422) with `{locationId, applicationCode}`, so the app offers "Ask for service here" (demand vote).
  Off by default behind a switch, like rides.
- Order stores `operatorType` / `operatorId`; a completed (delivered) order publishes `order-completed` through a Mongo
  outbox with a stable `saleId` (`order-completed:<orderId>`), the operator and the amounts, for earnings.

### 2.5 Notifications: NMS
- Remove the `notifications` collection, the FCM gateway and the Kafka `notification-events` consumer. Order, delivery,
  payment and support messages are sent through Rider_NMS with templates (`FOOD_ORDER_PLACED`, `FOOD_ORDER_DELIVERED`, ...)
  and a full origin (source service, event code, triggering user, order id, correlation id).
- OTPs disappear from food: UAM sends them through NMS.

### 2.6 Documents: DMS
- Profile pictures, restaurant and dish images, and driver KYC documents are uploaded to Rider_DMS; food keeps document ids
  and serves links. `media_images` is migrated to DMS and removed.

### 2.7 Payments
- Online payment, webhooks and refunds move to Rider_PaymentService (gateway traffic), with Wallet postings for money; food
  keeps the order's payment status and the payment reference, never a balance.

## 3. Migration of existing data
1. Backfill `tenantId` = the default organization on every existing record (idempotent job, counts logged).
2. Accounts: for every customer, driver and admin, find or create the UAM account by mobile / email (UAM provisioning is
   idempotent), store `uamUserId` on the profile, and make them members of the organization. Duplicated mobile or email across
   records is reported, not merged silently.
3. Images: copy `media_images` to DMS, store the document ids, then drop the collection.
4. Dual run: the backend accepts both its own tokens and UAM tokens behind `food.auth.legacy-tokens-enabled` (on) while the
   apps move to UAM sign-in; then the switch is turned off and local credentials are deleted.

## 4. Phases (each ships with tests, privileges confirmed first, translations, README and SERVICE_BOUNDARIES updates)

| # | Phase | Main pieces |
|---|---|---|
| F1 | UAM resource server | Verify UAM tokens for every role; organization from the token; profiles keyed by UAM user; legacy tokens still accepted (switch) |
| F2 | Organization data | `tenantId` on the collections above, every query filtered, indexes, isolation tests, backfill job |
| F3 | Gateway and privileges | Route `/api/v1/food/**`, `privilege.json` entries (after confirmation), admin-web privilege gating and screen keys |
| F4 | Restaurants and operator | Restaurant organization and place, operator at order creation, `FOOD_AREA_NOT_SERVED`, `order-completed` outbox event |
| F5 | NMS | Templates and NMS client with origin; remove local notifications and FCM |
| F6 | DMS | Images and KYC through DMS; migrate `media_images` |
| F7 | Payments | Razorpay traffic to Rider_PaymentService, Wallet postings |
| F8 | Apps | Food mobile and driver apps sign in through UAM (the ride apps' flow); account migration; legacy auth removed |

## 5. Open decisions
1. The list of food privileges (F3) and which roles get them.
2. Whether restaurant staff sign in to admin-web (staff portal) or to a separate restaurant app.
3. The default organization for existing food data (expected: DEFAULT).
