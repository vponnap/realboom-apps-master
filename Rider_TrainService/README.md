# Rider_TrainService

IRCTC train service for the Rider platform: train search, availability, PNR, booking through the IRCTC
web view, cancellation / TDR / Vikalp, reconciliation, IRCTC account linking, travel users, ticket PDFs
and the train admin APIs. It replaces the train part of the Aditya Railcab monolith
(`aditya-railcab/Backend-Java/.../train` and the related `user/irctcaccounts`, `user/travelusers` and
`admin/{refunds,tdr,reconciliation,trainbookings,trainclasscommissions,traindashboard,...}` packages).

Structure and conventions follow `Rider_UAM`.

## Layout

```
com.railcab.train
├── TrainServiceApplication
├── common/        CommonRequestObject, CommonResponseObject, CommonRequestMapper, @RequestObjectType,
│                  PageResult, TrainException, GlobalExceptionHandler (same envelope as UAM)
├── config/        CorrelationIdFilter, CorsConfig, JacksonConfig, RequestObjectSchemaCustomizer,
│                  TrainSecurityProperties
├── security/      JwtService (validates UAM tokens), JwtAuthenticationFilter, SecurityConfig, CurrentUser
├── irctc/         shared IRCTC plumbing: IrctcProperties, IrctcHttpClient, IrctcCache, date/duration utils
├── station/       StationDirectory + bundled stations.json
├── search/        search, availability, calendar, schedule, boarding stations, PNR, GST pin
├── booking/       fare validation, initiate, payment verify, ticket list/detail
│   ├── persistence/       entities (domain objects) + persistence/mongo/ documents
│   └── repository/        repository port + jpa adapter (PostgreSQL) + repository/mongo/ adapter (MongoDB)
├── webview/       IRCTC web view page and signed return callback (public endpoints)
├── cancellation/  cancel, TDR, Vikalp, refund details
├── reconciliation/  scheduled reconciliation + admin controls
├── account/       IRCTC account linking (+ persistence, repository)
├── traveluser/    saved passengers (+ persistence, repository)
├── commission/    train class commissions (+ persistence, repository)
├── payment/       TrainPaymentGateway port + Razorpay adapter
├── notification/  TrainNotifier port + Rider_NMS adapter
├── ticket/        ticket HTML + PDF
└── admin/         admin controllers for bookings, refunds, TDR, reconciliation, commissions, dashboard
```

Each feature package follows the UAM role slice: `XController` (thin) → `XServiceUseCase` (interface with
nested `Input` / `Output` records) → `XService` → `XRepository` (port, no Spring Data types) →
`persistence/` (entities, `persistence/mongo/` documents) + `repository/` (JPA adapter, `repository/mongo/` adapter).

## Database-agnostic persistence (same approach as Rider_UAM)

Every repository port has two adapters, selected by `railcab.train.persistence.type`:

| Type | How to select | Adapters | Schema |
|---|---|---|---|
| `mongo` (default) | no profile needed | `*MongoAdapter` + documents | indexes created from annotations at startup |
| `postgres` | add the `postgres` profile | `*JpaAdapter` + entities | Flyway `V1`, `V2`, Hibernate `validate` |

Services only see the ports, so nothing above the repositories changes between stores. The shared pieces
that differ per store follow the same switch: `SchedulerLock` (`MongoSchedulerLock` / `JdbcSchedulerLock`),
numeric ids (`MongoSequence` on Mongo, identity columns on PostgreSQL) and `TransactionOperations`
(a real transaction template on PostgreSQL; none on Mongo, where every guarded change is a single-document
update protected by `@Version` or a unique index). The `postgres` profile also flips the auto-configuration
excludes so the other store's client is not started.

## API conventions

- Base path `/api/v1/train/...`. Gateway route: `/api/v1/train/**` (forwarded unchanged).
- Every response is a `CommonResponseObject`. `POST`/`PUT`/`PATCH` bodies are a `CommonRequestObject`
  whose `requestObject` is unpacked with `CommonRequestMapper.requireRequestObject(request, Dto.class)`.
  The only exceptions are the IRCTC callbacks (form-encoded / HTML), which IRCTC dictates.
- Errors: throw `TrainException`; `GlobalExceptionHandler` converts it.
- The caller is always taken from `CurrentUser.requireId()` (the UAM user id, a **String**), never from a
  request body.
- **No role checks in this service.** Authorization is privilege-based and enforced at the API gateway from
  `privilege.json` (service id `rider-train`, backend paths `/api/v1/train/...`). Every endpoint except the
  public ones is registered there as an API privilege and granted to roles in Rider_UAM. Do not add
  `@PreAuthorize`, `hasRole` or role-name comparisons.
- Public (no bearer token): `GET /api/v1/train/search/**` (rate limited) and `/api/v1/train/public/**`
  (IRCTC web view and callback, protected by a signed link).

## Differences from the Aditya monolith (deliberate)

| Aditya | Here |
|---|---|
| `booking-return` callback open to anyone, payload trusted | Signed one-time link per booking; booking must be PAID; result confirmed with IRCTC server-side |
| Payment verify used the order id from the request, amount never compared | Uses the stored order id; amount, currency and status are checked against Razorpay |
| No unique constraints | Unique `client_txn_id` and `razorpay_payment_id`, indexes on lookup columns |
| `double` money, `Map<String,Object>` bodies | `BigDecimal` / `numeric`, typed request records |
| User ids are integers | UAM user ids are strings |
| IRCTC URLs defaulted to staging everywhere | Staging only in the `dev` profile; prod requires every URL |
| Refund only by hand, no lock | Refund state guarded by `@Version` and a unique refund reference |
| Failed bookings stay failed | Reconciliation moves stuck bookings to a final state and flags them for refund |

## Admin booking endpoints

All under `/api/v1/train/admin`, authorised by the gateway privilege catalog (`privilege.json`, service `rider-train`);
the service itself does no role checks and takes the acting admin from the token. Responses use the usual
`{success, message, responseObject}` envelope; request bodies use the same `{"requestObject": {...}}` envelope as the
customer endpoints.

| Method and path | Privilege | Purpose |
|---|---|---|
| `GET /bookings?page&pageSize&status&query&fromDate&toDate&travelClass&paymentStatus` | `TRAIN_ADMIN_BOOKING_LIST_READ` | Paged list. `travelClass` is a class code such as `3A` (case-insensitive); `paymentStatus` is `All`, `Paid`, `Failed`, `Refunded` or `Pending` (anything not paid, failed or refunded). The same two filters apply to `/bookings/export` (CSV only; no XLSX). |
| `POST /bookings/{id}/cancellation-charges` | `TRAIN_ADMIN_BOOKING_CANCEL_CHARGES_CREATE` | Fee preview for a live booking of any customer. Body `{psgnToken}`. Read-only. |
| `POST /bookings/{id}/cancel` | `TRAIN_ADMIN_BOOKING_CANCEL_CREATE` | Cancels passengers on the customer's behalf. Body `{psgnToken, reason}` (`reason` required, 500 chars). Same flow as the customer cancel without the owner check: reserved first under a deterministic id so a retry never cancels twice, 202 when IRCTC has not answered yet (reconciliation settles it), customer notified, refund stays an explicit admin action. The acting admin is the cancellation row's `created_by`/`updated_by` and the reason is stored in `train_cancellations.cancel_reason`. |
| `POST /bookings/{id}/file-tdr` | `TRAIN_ADMIN_BOOKING_TDR_CREATE` | Files a TDR on the customer's behalf. Body is the customer TDR request plus a required `reason`. Same idempotency, admin and reason recording. |
| `GET /bookings/{id}/ticket.pdf` | `TRAIN_ADMIN_TICKET_PDF_READ` | Ticket PDF of any booking (404 unknown, 422 not ticketed). |
| `GET /pnr/{pnr}` | `TRAIN_ADMIN_PNR_READ` | PNR status like the public `GET /search/pnr/{pnr}` (`TRAIN_SEARCH_PNR_READ`) but without the per-client rate limit. |

The PNR response is a typed `PnrStatusResponse`: documented core fields (`pnrNumber`, `journeyDate`, `trainNumber`,
`trainName`, `journeyClass`, `sourceStation`/`...Name`, `destinationStation`/`...Name`, `reservationUpto`/`...Name`,
`boardingPoint`/`...Name`, `chartStatus`, `numberOfPassengers`, `passengerList[]`) plus every other IRCTC field passed
through flat and unchanged; absent fields are omitted.

### User names in admin rows

Names and phones of booking owners come from Rider_UAM through `UamUserDirectory` (batched
`GET /api/v1/uam/users/batch?ids=...`, at most 100 ids per request, cached for `railcab.train.uam.cache-ttl`, through the
shared `ResilientCaller` with timeouts). The service token is signed with the shared JWT secret and has no role claims. A UAM
outage never fails a screen: those rows simply show no name and the reason is logged. Configure with `UAM_SERVICE_URL`
(host only); `TRAIN_UAM_DIRECTORY_ENABLED=false` keeps the no-op directory.

## Running

```
SPRING_PROFILES_ACTIVE=dev ./gradlew bootRun               # MongoDB (railcab_train) and Redis
SPRING_PROFILES_ACTIVE=dev,postgres ./gradlew bootRun       # PostgreSQL (railcab_train) and Redis
```

Required in production (no defaults): `JWT_SECRET` (= UAM's), `TRAIN_CALLBACK_SECRET`,
`TRAIN_PUBLIC_BASE_URL` (the gateway origin; the signed IRCTC/web-view links are built as
`<base>/api/v1/train/public/bookings/<txn>/...`, overridable with `TRAIN_PUBLIC_BOOKINGS_PATH`), `CORS_ALLOWED_ORIGINS`, all `IRCTC_*` URLs and credentials, `RAZORPAY_*`,
`TRAIN_MONGODB_URI` (or `TRAIN_POSTGRES_*` with the `postgres` profile). Use `vault` in `SPRING_PROFILES_ACTIVE` to read secrets from Vault.

Port `9021`. Swagger UI at `/swagger-ui.html`. Actuator at `/api/v1/train/actuator`.

`railcab.time.legacy-zone` (env `RAILCAB_TIME_LEGACY_ZONE`, IANA id, default `UTC`): the zone in which this service wrote its zone-less timestamps; informational for now, a startup log line and the gauge `railcab.time.legacy_zone.mismatch` warn when the JVM zone's offset differs (see docs/TIMEZONE_BACKEND_PLAN.md, Stage A.1).
