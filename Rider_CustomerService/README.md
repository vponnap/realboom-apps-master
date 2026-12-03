# Rider_CustomerService

Extracted from `Rider_BookingsAPI` (the monolith). Owns three deliberately-consolidated
domains from the source HLD: **Customer** (rider profile), **Rating** (driver ratings by
customers), and **Support** (customer support tickets).

## Why one service, not three

Five other domains (Pricing, Location, Dispatch, Ride, Payment) were already extracted as
independent microservices because they carry real, differentiated traffic and scaling
needs. Customer profile CRUD, ratings, and support tickets do not: they are low-traffic,
CRUD-shaped, and have no independent scaling or deployment-cadence story that would justify
three more deployables, three more databases, three more on-call surfaces, and three more
places for the gateway to route to. Splitting them would be premature microservice
proliferation — the same anti-pattern the source HLD itself explicitly warns against
("modular monolith first, split only when a module's traffic/team/scaling profile actually
diverges"). Consolidating them into one service keeps the extraction pragmatic while still
getting them off the monolith.

SOS/safety-alert handling is explicitly NOT part of this service, even though it might
sound "support"-adjacent — that was ported to `Rider_RideService` separately, since it's
ride-lifecycle-coupled, not a customer-support-ticket concern.

## Owned tables

All copied verbatim (`src/main/resources/db/migration/V1__baseline_schema.sql`) from the
monolith's `V1__baseline_schema.sql`:

| Table | Domain |
|---|---|
| `customers` | Customer |
| `customer_ride_preferences` | Customer |
| `customer_fcm_tokens` | Customer |
| `search_history` | Customer |
| `profile_image_metadata` | Customer |
| `trusted_contact_alerts` | Customer |
| `user_feedbacks` | Rating |
| `customer_support_tickets` | Support |

### `customers.wallet_balance` is vestigial

The column is kept in the migration for schema fidelity with the monolith, but **no code
Rider_WalletService`'s derived
responsibility, computed from its own `wallet_transactions` ledger. Mapping it here too
would create a second, divergent source of truth — so `CustomerEntity` simply doesn't map
that column. `preferred_payment_method` (a preference, not a balance) is still owned here.

## Response convention: no envelope

Unlike some of this project's earlier services, this service does **not** use the
monolith's `{status, object, errorMsg}` `ResponseObject` envelope. Endpoints return plain
DTOs/records directly (e.g. `ResponseEntity<CustomerProfileResponse>`), mirroring
`Rider_RideService`'s `GET /rides/{rideId}` style. Errors go through
`GlobalExceptionHandler` and come back as a plain `{error, timestamp}` `ApiError` body
instead of an enveloped error. Mixing envelope conventions across services in this project
previously caused real client-side deserialization-mismatch bugs; this service picks one
convention and applies it consistently end-to-end rather than partially adopting the
envelope like some already-extracted services still do.

## API (all paths get an automatic `/api/v1` prefix via `ApiVersionConfig`)

**Customer**
- `POST /customers` — create
- `GET /customers/{customerId}` — profile
- `PUT /customers/{customerId}` — partial profile update
- `GET /customers/{customerId}/saved-places` / `PUT .../saved-places` — replace-whole-list
- `POST /customers/{customerId}/search-history` / `GET .../search-history`
- `POST /customers/{customerId}/fcm-tokens` / `DELETE .../fcm-tokens/{token}`
- `PUT /customers/{customerId}/emergency-contact`
- `PUT /customers/{customerId}/privacy-preferences` — body
  `{loginAlerts?, personalizedOffers?, usageAnalytics?, locationHistory?}` (all boolean,
  all optional/partial-update, same idiom as `PUT /customers/{customerId}`). The four
  columns already existed on `CustomerEntity`/`customers` (copied from the monolith's
  schema) but had no endpoint until now. Returns the updated `CustomerProfileResponse`.
- `DELETE /customers/{customerId}` — account deletion. Body `{phoneNumber, reason?}`;
  `phoneNumber` is a required confirmation check (last-10-digits match against the stored
  account phone number — mismatch is rejected with 400, same message as the monolith).
  Ported from the monolith's real behavior: this is a genuine **hard delete**, not a
  soft-delete/status-flag/anonymize. Before any cascade runs, two safety guards (also ported
  from the monolith, now enforced via inter-service calls) can block the delete with **409
  Conflict**:
  - an **active-ride check** against `Rider_RideService`'s `GET /api/v1/ride/rides/active?customerId=`
    (`RideServiceClient`) — blocked if the customer has a ride in any non-terminal status;
  - a **non-zero-wallet-balance check** against `Rider_WalletService`'s
    `GET /api/v1/wallet/internal/users/{userId}/balance` (`WalletServiceClient`, service token;
    balance plus held amounts must both be zero).

  Once both pass, the customer's demand votes ("Ask for service here") are detached from the account through
  `Rider_FranchiseService`'s `POST /api/v1/franchise/internal/demand-votes/erasures` (`FranchiseServiceClient`, service token,
  `FRANCHISE_SERVICE_URL`): the votes keep counting under anonymous ids, the user id is gone. It is idempotent and runs before
  the delete; if it fails the deletion is blocked the same way (409, "try again shortly"). Franchise never calls this service.

  **Both checks fail closed.** If either `Rider_RideService` or `Rider_WalletService` is
  unreachable or errors, deletion is blocked (same `AccountDeletionBlockedException` → 409) —
  it is NOT allowed to proceed on an unknown state. This is the opposite of the best-effort
  "swallow and degrade" idiom used elsewhere for read-only enrichment (e.g. driver-summary
  lookups): a hard delete is irreversible, so an unresolved active-ride/wallet-balance check
  must be treated as "assume the worst," not "assume it's fine" — the caller can simply retry
  once the dependency recovers, but a wrongly-completed delete cannot be undone. See
  `AccountDeletionBlockedException`'s javadoc for the full reasoning.

  Once both guards pass, it cascades a delete across every table this service owns for that
  customer (`search_history`, `trusted_contact_alerts`, `customer_support_tickets`,
  `user_feedbacks`) before deleting the `customers` row, then returns 204. Only the customer
  themselves may delete their own account (`OwnershipGuard`, same as every other endpoint
  here) — there is no admin/ops override in this service.

**Rating**
- `POST /rides/{rideId}/rating` — body `{raterId, raterRole, rateeId, rating, comment}`.
  The underlying `user_feedbacks` table is customer-rates-driver only; `raterRole` must be
  `CUSTOMER` today (see `SubmitRatingRequest` javadoc) — `DRIVER`-authored ratings are
  rejected with 400 rather than silently miscategorized.
- `GET /drivers/{driverId}/ratings/summary` — `{driverId, averageRating, ratingCount}`.
  **Assumed future integration point**: this is the endpoint `Rider_DispatchService` would
  call to feed its acceptance-rate-weighted driver ranking. No Dispatch-side caller is
  implemented here — that's explicitly out of scope for this task.
- `GET /customers/{customerId}/ratings`

**Support (deprecated)**

> **Deprecated (2026-11-04).** Rider_AdminAPI owns support tickets now. The apps use `/api/v1/helpdesk/tickets` there
> (requester from the token, message thread, staff replies notify through NMS); staff use `/api/v1/admin/support/**`.
> The tickets stored here are copied once with `Rider_AdminAPI/ops/migrate-support-tickets-from-customer-service.sh`,
> and these endpoints are removed after that copy is verified. Do not add callers. Since 2026-11-04 the create and list
> calls refuse a `customerId` other than the caller's own (token subject).

- `POST /support/tickets`
- `GET /support/tickets/{ticketId}`
- `GET /support/tickets?customerId=`
- `PATCH /support/tickets/{ticketId}/status`

**Health**
- `GET /actuator/health` (unversioned, unauthenticated)

## Security

Stateless JWT bearer validation only — same `jwt.secret` property name/default/env-var
(`JWT_SECRET`) as every other extracted service, so a token issued anywhere else in the
platform validates here too. This service issues no tokens.

## What was ported vs. rewritten

Ported verbatim (package-adapted) from `Rider_BookingsAPI`:
- `CustomerEntity`/`EmergencyContactEmbeddable`/`SearchHistoryEntity`/
  `ProfileImageMetadataEntity`/`TrustedContactAlertEntity` field lists (minus
  `wallet_balance`, minus `otp` — OTP issuance is Auth's job).
- `DriverRatingFeedbackEntity` field list and its repository query method shapes
  (`findByCustomerId`, `findByDriverId`, `findTop200ByDriverIdOrderByCreatedAtDesc`,
  `countByDriverId`, `findByRideId`, `deleteByCustomerId`).
- `SupportTicketEntity` field list and its repository query shapes
  (`findTop50ByUserIdOrderByCreatedAtDesc`, `deleteByUserId`).
- `CustomerService` profile/saved-places/search-history logic — the partial-update
  semantics of `updateProfile`, the emergency-contact merge-in-place behavior, saved-place
  per-entry validation and de-dupe-by-label, and search-history de-dupe-then-insert — all
  ported from `CustomerController`'s corresponding handlers.
- `RatingService#submitRating`'s validation (rating 1-5, ids required) — ported from
  `CustomerController#submitFeedback`.
- `SupportTicketService#createTicket`/`getTicketsForCustomer` — ported from
  `CustomerSupportController` (subject/message required + trimmed, status starts `OPEN`,
  top-50-by-created-desc listing).
- Security (`JwtService`/`JwtProperties`/`JwtAuthenticationFilter`/`SecurityConfig`/
  `OwnershipGuard`), `ApiVersionConfig`, build/Docker/profile layout — copied from
  `Rider_RideService`/`Rider_PaymentService`'s established pattern.

Rewritten / new (with reasons):
- `PUT /customers/{customerId}/saved-places` replaces the whole list in one call instead
  of the monolith's POST-one/DELETE-one-by-label pair — required endpoint shape per this
  task; the per-place validation itself is still the ported logic.
- `POST /customers` is a new explicit create endpoint — the monolith never had one (it
  lazily created a `Customer` row on first profile touch); this service is its own system
  of record so it needed an explicit create, matching the other extracted services' shape.
- `DriverRatingFeedbackRepository#averageRatingForDriver` and the whole
  `GET /drivers/{driverId}/ratings/summary` endpoint are new — the monolith never computed
  an average (list/count only).
- `SupportTicketService#getTicket` (single-ticket read) and `#updateStatus` are new — the
  monolith only ever supported create + list-by-user.
- The no-envelope response convention and `ApiError` shape are new, replacing
  `ResponseObject` per this task's explicit instruction.
- `SubmitRatingRequest`'s generic `raterId`/`raterRole`/`rateeId` shape is new API surface
  layered on top of the ported, customer-rates-driver-only persistence logic — see its
  javadoc.

## Explicitly out of scope

- Wallet/payment logic (Payment's job).
- SOS/safety alerts (Ride's job).
- Notification sending — push/SMS/email (NMS's job); this service never calls NMS.
- Profile-image file storage (local disk / S3 upload handling) — the `profile_image_metadata`
  table/entity is carried for schema completeness but no upload endpoint is exposed yet.
- IRCTC, corporate accounts, station queues.
- Driver-rates-customer ratings (schema only supports customer-rates-driver today — see
  `SubmitRatingRequest` javadoc).
- **Cascade-delete of ride/trip/promo/wallet history on account deletion.** The active-ride
  and non-zero-wallet-balance *guards* are now enforced (see `DELETE /customers/{customerId}`
  above) via inter-service calls, but this service still does not — and cannot — delete rows
  it doesn't own in `Rider_RideService`/`Rider_PaymentService`'s own databases. Once those two
  guards pass, any residual ride/trip/promo/wallet history for the deleted customer is left in
  place; cleaning it up (if desired) is those services' own responsibility, not this one's.

## Running

```bash
./gradlew bootRun                 # needs a local Postgres on 5432, db "rider_customer"
./gradlew test                    # H2, no external services required
docker compose up --build         # standalone Postgres on host port 5440, app on 9016
```

Env vars: `DATASOURCE_URL`, `DATASOURCE_USERNAME`, `DATASOURCE_PASSWORD` (default
`rider`/`rider`), `JWT_SECRET`, `SPRING_PROFILES_ACTIVE` (`dev`/`local`/`prod`).
