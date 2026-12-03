# Rider-RideService

The **Ride** microservice — the central box of the target 5-service architecture
(Ride | Driver | Pricing | Payment | Location) per the HLD's move from "modular
monolith" to Option B microservices. It owns the ride/booking record and its
state machine, and is the REST/WebSocket surface the rider mobile app talks to.

## Scope

**Owned:**
- The ride record itself (`ride_requests` + its child tables) and its full
  lifecycle state machine (HLD §4.2).
- Cancellation rules (HLD §3.2).
- Scheduled rides (PNR-less; book-ahead by time).
- SOS alerts + escalation.
- Ride lifecycle audit trail (`ride_lifecycle_entries`) and completed-ride
  read-model (`trip_history`).

**NOT owned (deliberately deferred / delegated elsewhere):**
- Fare calculation / surge / promo discount math — delegated to the **Pricing**
  service (`PricingServiceClient`). This service only stores the
  `estimatedFare`/`finalFare` numbers it's given.
- Driver profile, vehicle details, driver online/offline state, acceptance-rate
  ranking — owned by the **Driver** service.
- Live GPS ingestion/storage and nearby-driver geo search — owned by the
  **Location** service. `DRIVER_LOCATION_UPDATED` websocket events are relayed
  from that service, not produced here.
- Actual driver search/matching/offer-batching logic — delegated to the
  **Dispatch** service (`DispatchServiceClient`). This service only asks
  Dispatch to start a search and exposes `assign-driver` for Dispatch to call
  back into once a match is made.
- Payment processing (Razorpay/UPI/cash reconciliation, wallet) — delegated to
  the **Payment** service. This service only exposes `payment-result` for
  Payment to report the outcome.
- Corporate billing / split-fare — out of scope entirely for this cut; stays
  wherever that capability eventually lives.
- SOS escalation notification channel: the monolith emailed support via
  `spring-boot-starter-mail`; that dependency is out of scope here, so
  escalation currently only flips status + logs at WARN. Wiring a real
  notification channel (e.g. calling a Notification service) is a follow-up.

## Ride lifecycle state machine (HLD §4.2)

```
CREATED → SEARCHING → DRIVER_ASSIGNED → DRIVER_ACCEPTED → DRIVER_ARRIVING →
DRIVER_AT_PICKUP → RIDE_STARTED → RIDE_COMPLETED → PAYMENT_PENDING →
PAYMENT_COMPLETED → CLOSED
```
Failure states: `CANCELLED`, `EXPIRED`, `NO_DRIVER`, `PAYMENT_FAILED`.
`SCHEDULED` is an additional pre-`CREATED` state for book-ahead rides.

See `com.rider.rideservice.statemachine.RideStateMachine` for the full
event-driven transition table (ported/adapted from the monolith's
`booking.statemachine.RideStateMachine` pattern) — single source of truth,
one edit point (`TRANSITIONS`) to add a new state or event.

### Cancellation policy (HLD §3.2)

- `CREATED` / `SEARCHING` / `DRIVER_ASSIGNED` / `DRIVER_ACCEPTED` — cancellable
  freely by the rider, no fee.
- `DRIVER_ARRIVING` — cancellable, but a configurable fee applies
  (`rider.cancellation.driver-arriving-fee`, default 50.0).
- `DRIVER_AT_PICKUP` onward (i.e. once `RIDE_STARTED`) — not cancellable via
  this endpoint; no `cancelled_by_rider` event exists in the state machine
  from `RIDE_STARTED` onward by design.

## Owned tables (Postgres, database `rider_ride`)

Adapted from `Rider_BookingsAPI/src/main/resources/db/migration/V1__baseline_schema.sql`.
The 3 child/collection tables, `ride_lifecycle_entries`, and `sos_alerts` keep the
monolith's column layout. `ride_requests`/`trip_history` are re-keyed to this
service's own status enum and the mandated REST contract's field names
(`customerId`/`estimatedFare`/`finalFare` instead of the monolith's
`userId`/`fareAmount`/`totalAmount`), plus new columns the new state machine
needs (`final_fare`, `payment_id`, `cancellation_reason`, `cancelled_by`,
`cancellation_fee`) that didn't exist under the monolith's model. See the
migration file itself, `src/main/resources/db/migration/V1__baseline_schema.sql`,
for the exact deviation notes.

- `ride_requests`, `ride_declined_driver_ids`, `ride_current_offered_driver_ids`,
  `ride_preferences`
- `ride_lifecycle_entries`
- `trip_history`
- `sos_alerts`
- `shedlock` (required by ShedLock, used by the SOS-escalation and stale-search
  schedulers)

## REST API (served at the client-facing prefix `/api/v1/ride`; the gateway does not rewrite paths)

| Method | Path | Notes |
|---|---|---|
| POST | `/api/v1/ride/rides` | Create a ride. Resolves the pickup city (`CityLocator`, Config service areas), calls Pricing for an estimate (with `cityCode`), then kicks off Dispatch search. Returns the ride in `CREATED`→`SEARCHING`. With `ride.serviceability.enforce` on, answers **422** with `errorCode` `RIDE_NOT_SERVICEABLE` / `RIDE_DROP_OUTSIDE_AREA` / `RIDE_PICKUP_RESTRICTED` (see "Cities and serviceability"). For a FRANCHISE organization, always **422** `RIDE_AREA_NOT_SERVED` when no franchise covers the pickup city (see "Outbound", `OperatorLookupClient`). |
| GET | `/api/v1/ride/rides/{rideId}` | Returns the ride — see inter-service contract below. |
| GET | `/api/v1/ride/rides/history?customerId=&driverId=&page=&size=` | Paginated ride history. |
| GET | `/api/v1/ride/rides/active?customerId=` | `{hasActiveRide, rideId?}`. Needs a token (it was open before; that let anyone probe any customer id). A user token (the customer app restoring its trip screen) always answers for **its own id** and `customerId` is ignored; only the service token (`X-Rider-Service-Token`, **Rider_CustomerService**'s account-deletion guard) may name `customerId` (400 without it). "Active" = any status other than the terminal set `CLOSED/CANCELLED/EXPIRED/NO_DRIVER/PAYMENT_FAILED`. |
| POST | `/api/v1/ride/rides/{rideId}/cancel` | Body `{reason, cancelledBy}`. Enforces the cancellation policy above. |
| POST | `/api/v1/ride/rides/{rideId}/assign-driver` | Body `{driverId, pickupDistanceKm?}`. **Called by Dispatch.** → `DRIVER_ASSIGNED`. With a distance, adds Pricing's long-pickup fee to `estimatedFare` once (see below). |
| POST | `/api/v1/ride/rides/{rideId}/accept` | Driver accepts → `DRIVER_ACCEPTED`. |
| POST | `/api/v1/ride/rides/{rideId}/driver-arriving` | → `DRIVER_ARRIVING`. Assigned driver only (403 `RIDE_NOT_ASSIGNED_DRIVER`); optional location-fix body (see "Trip location checks and early drop"). |
| POST | `/api/v1/ride/rides/{rideId}/driver-arrived` | Driver at pickup → `DRIVER_AT_PICKUP`. Assigned driver only; pickup-radius check. |
| POST | `/api/v1/ride/rides/{rideId}/start?otp=` | → `RIDE_STARTED`. Assigned driver only. |
| POST | `/api/v1/ride/rides/{rideId}/complete` | → `RIDE_COMPLETED` → `PAYMENT_PENDING`, always at `estimatedFare` (`finalFare` is ignored for drivers; admins correct fares with `/api/v1/internal/admin/rides/{id}/override-fare` or `force-complete`). Assigned driver only; drop-radius check. Syncs `trip_history`. |
| POST | `/api/v1/ride/rides/{rideId}/early-drop` | Assigned driver, ride `RIDE_STARTED` → `EARLY_DROP_REQUESTED`; body = location fix + `reason`. Bare `RideResponse`. |
| POST | `/api/v1/ride/rides/{rideId}/early-drop/accept`, `/early-drop/decline` | The ride's customer: accept → `RIDE_COMPLETED` → `PAYMENT_PENDING` at the estimate; decline → back to `RIDE_STARTED`. A second answer → 409 `RIDE_INVALID_STATE`. Bare `RideResponse`. |
| POST | `/api/v1/ride/rides/{rideId}/share-links` | The ride's customer, ride `DRIVER_ASSIGNED`..`RIDE_STARTED` or `EARLY_DROP_REQUESTED` → `{url, expiresAt}` (`url` = `{base}/track#{token}`, base = `ride.share.baseUrl`, else `rider.share.default-base-url`); 503 `RIDE_SHARE_NOT_CONFIGURED` only when both are empty. |
| DELETE | `/api/v1/ride/rides/{rideId}/share-links` | Revokes all the ride's links → 204 (idempotent). |
| GET | `/api/v1/ride/public/track` | **Public** (no login, GET only), header `X-Share-Token`. Plain JSON, `Cache-Control: no-store`; see "Live trip sharing". |
| POST | `/api/v1/ride/rides/{rideId}/payment-result` | Body `{status: COMPLETED\|FAILED, paymentId, finalAmount}`. **Called by Payment.** → `PAYMENT_COMPLETED`/`PAYMENT_FAILED`, then `CLOSED` on success. |
| POST | `/api/v1/ride/rides/scheduled` | Book-ahead ride → `SCHEDULED`. |
| GET | `/api/v1/ride/rides/scheduled?customerId=&page=&size=` | List a customer's scheduled rides. |
| POST | `/api/v1/ride/rides/scheduled/{rideId}/cancel` | Cancel a `SCHEDULED` ride. |
| POST | `/api/v1/ride/rides/{rideId}/sos` | Body `{userId, userType, lat, lng, message}`. |
| GET | `/api/v1/ride/sos` | Support/ops view of all SOS alerts. |
| GET | `/api/v1/ride/cancellation-reasons` | Static reason catalog. |
| POST | `/api/v1/ride/rides/{rideId}/location` | Driver ping relay (see below); also decides the one `DRIVER_NEARBY` alert. |
| GET | `/api/v1/internal/admin/rides/disputes?status=OPEN&page=&size=` | Service token, organization from `X-Tenant-Id`. Ops dispute queue: rides whose dispute is in `status` (`OPEN` default, `RESOLVED_*`, or `ALL`), newest dispute first, page size capped at 100. `{content: RideResponse[], totalElements, totalPages, currentPage, pageSize}`. Fronted by Rider_AdminAPI as `GET /api/v1/admin/rides/disputes` (`RIDE_DISPUTE_LIST`). |
| PATCH | `/api/v1/internal/admin/rides/{rideId}/dispute` | Service token, `X-Tenant-Id`, actor in `X-User-Id` (required). Body `{resolution: ACCEPT\|ADJUST\|REFUND, finalFare?, note?}` (ADJUST needs `finalFare` ≥ 0; note ≤ 500). 400 bad body, 404 unknown or another organization's ride, 409 no open dispute. See "Disputes". Fronted as `PATCH /api/v1/admin/rides/disputes/{rideId}` (`RIDE_DISPUTE_UPDATE`). |
| GET | `/actuator/health` | Health check. |

## Inter-service HTTP contracts

### Inbound (other services call this service)

- `GET /api/v1/ride/rides/{rideId}` → `{id, status, customerId, driverId, pickupLat,
  pickupLng, pickupAddress, dropLat, dropLng, dropAddress, vehicleType,
  estimatedFare, finalFare, createdAt, ...}` (`RideResponse`).
- `POST /api/v1/ride/rides/{rideId}/assign-driver` body `{driverId}` — **called by
  Dispatch** once it has matched a driver. Transitions the ride to
  `DRIVER_ASSIGNED`, records a lifecycle entry, returns the updated ride.
  Currently `permitAll()` in `SecurityConfig` (network-level trust for the
  internal service mesh) — tighten with a service-to-service token/mTLS before
  production.
- `POST /api/v1/ride/rides/{rideId}/payment-result` body `{status: COMPLETED|FAILED,
  paymentId, finalAmount}` — **called by Payment** once it has processed the
  fare. Transitions to `PAYMENT_COMPLETED`/`PAYMENT_FAILED`, and onward to
  `CLOSED` on success. Also `permitAll()` for the same reason.

### `RideResponse.driverSummary` (driver display info embedded on ride reads)

`GET /rides/{rideId}` now embeds a `driverSummary` object alongside the existing bare
`driverId`, populated via a live call to Dispatch's `GET /api/v1/dispatch/drivers/{driverId}`
(`DispatchServiceClient.getDriverSummary`) whenever the ride has a driver assigned. This removes
the rider app's second round-trip to Dispatch just to show who's driving.

```json
"driverId": "drv-1",
"driverSummary": {
  "driverId": "drv-1",
  "name": "Asha Rao",
  "phoneNumber": "+919900011122",
  "vehicleType": "SEDAN",
  "vehicleNumber": "KA01AB1234",
  "vehicleModel": "Swift Dzire",
  "profileImageUrl": "https://cdn.example.com/asha.jpg",
  "rating": null
}
```

- **`rating` is always `null` in this pass.** Driver ratings live in Rider_CustomerService;
  wiring that lookup in is a separate future integration. The field is kept in the shape
  (present-but-unpopulated) rather than dropped, so clients can already code against it.
- **Degradation:** if Dispatch is unreachable or the driver lookup otherwise fails,
  `driverSummary` is simply `null` — the ride fetch itself never fails because of it
  (`RideService.lookupDriverSummary` logs a warning and swallows the failure, same
  non-fatal-degradation idiom as `PricingServiceClient`/`LocationServiceClient` elsewhere in
  this service).
- **`GET /rides/history` deliberately does NOT enrich `driverSummary`.** Enriching every row of
  a history page would fire one blocking Dispatch call per ride (N+1); history rows keep
  `driverSummary: null` by design. Clients needing driver display info for a historical ride
  should fetch it via `GET /rides/{rideId}`.
- All other ride-mutation endpoints (`assign-driver`, `accept`, `driver-arriving`, `start`,
  `complete`, etc.) also return `driverSummary: null` — only the single-ride `GET` enriches it,
  to keep the extra outbound call off the hot lifecycle-mutation write path.

### Outbound (this service calls other services)

Both clients use a **WebFlux `WebClient`**, invoked synchronously via
`.retrieve().bodyToMono(X.class).block()` — the service's own controllers stay
plain blocking `@RestController` endpoints; no reactive style leaks past the
client classes (`PricingServiceClient`, `DispatchServiceClient`).

Both WebClients share one reactor-netty `HttpClient` (`WebClientConfig`) with
configurable connect/read/write/response timeouts, so a hung downstream
Pricing/Dispatch call can't hang ride-creation or dispatch indefinitely:

| Property | Env var | Default |
|---|---|---|
| `rider.http-client.connect-timeout-ms` | `HTTP_CLIENT_CONNECT_TIMEOUT_MS` | `3000` |
| `rider.http-client.read-timeout-ms` | `HTTP_CLIENT_READ_TIMEOUT_MS` | `5000` |
| `rider.http-client.write-timeout-ms` | `HTTP_CLIENT_WRITE_TIMEOUT_MS` | `5000` |
| `rider.http-client.response-timeout-ms` | `HTTP_CLIENT_RESPONSE_TIMEOUT_MS` | `5000` |

- **CustomerServiceClient** → `${CUSTOMER_SERVICE_URL:http://localhost:9107}/api/v1`: `GET /internal/admin/customers/{id}`
  (service token) for the customer's own `phoneNumber` (SMS of the early-drop request, confirmation call). Never
  throws: no phone means no SMS / no call. The number is never logged.
- **OperatorLookupClient** (booking, service token, both reads) decides who operates the ride (docs/OPERATING_MODEL_DESIGN.md,
  section 4), stored as `operator_type` / `operator_id` on the ride (V15) and never changed afterwards:
  - Rider_UAM `GET /api/v1/uam/internal/organizations/{tenantId}/operating-model` (`UAM_SERVICE_URL`, default
    `http://localhost:9103`): DIRECT or FRANCHISE, cached per organization for `rider.operator.model-cache-ttl` (60 s) and
    used stale for up to `model-stale-ttl` (15 min) while UAM is down. DIRECT → operator ORGANIZATION (the organization id).
  - Rider_FranchiseService `GET /api/v1/franchise/internal/operator` (`FRANCHISE_SERVICE_URL`, default `http://localhost:9124`)
    for a FRANCHISE organization, with the pickup city's `locationId` (from Config's service areas) and
    `rider.operator.application-code` (`BESTRIDE_RIDER_APP`) → operator FRANCHISE (the franchise id). No covering franchise, or
    a city not linked to a place: **422** `RIDE_AREA_NOT_SERVED`, whether or not `ride.serviceability.enforce` is on. An unknown
    pickup city or an outage of either service: **503**, never a ride with a guessed operator.
  - **Off by default** (`rider.operator.enabled`, `RIDE_OPERATOR_ENABLED=false`): rides are booked with no operator, as
    before. Switch it on per environment only once the pipeline passes `UAM_SERVICE_URL` / `FRANCHISE_SERVICE_URL` (the
    Jenkinsfiles do: `realboom-<env>-uam-container:9003`, `realboom-<env>-franchise-container:9124`); with a wrong address every
    booking would answer 503. When on, every booking of an organization depends on UAM (beyond the cached model), DIRECT ones
    included. UAM answering 404 for the organization counts as DIRECT; any other error answer of either service is a 503.
  - The model is cached for 60 s, so the first bookings after a switch at midnight may still get the old model; a scheduled
    ride takes the model of the day it is scheduled, not of its pickup day. Neither service calls Ride, so there is no call cycle.
- **SaleSplitClient** (wallet settlement, service token, a calculation): every ride's fee comes from Rider_FranchiseService
  `POST /api/v1/franchise/internal/sales/splits` (the commission plan in force for the ride's organization, city and operator):
  the driver gets the plan's provider share, the rest is the platform's. This service never computes a commission itself: the
  old fixed 10% and the `RIDE_CENTRAL_FEE_ENABLED` switch are gone (docs/FRANCHISE_PLAN.md, step 10). No split available
  (no plan in force, an impossible share, or a Franchise outage): the ride keeps no split, is not settled, and retries with the
  settlement backoff (`rider.wallet.settlement-retry-*`) and the background split job. A ride with **no organization** is
  refused the same way and logged at ERROR with the marker `ALERT ride-without-organization` (alert on it: such a ride needs an
  operator, it never gets a guessed fee). Ops: create each organization's ride commission plan before its rides are settled.
- **Fare split, fixed once per ride** (`RideSplitService`): the split above is stored on the ride (`platform_fee`,
  `driver_share`, `fee_plan_id`, `fee_plan_version`, `fee_fixed_at`, V16) by a conditional update, so every reader gets the
  same one. Wallet settlement uses it; `RideSplitScheduler` (ShedLock `ride-fare-split`, `rider.split.batch-size` 50,
  `rider.split.window` 7 days, `rider.split.poll-ms` 30 s) fills it in for finished cash and gateway rides. Served to
  Rider_PaymentService at `GET /api/v1/internal/rides/{rideId}/split` (service token, organization from `X-Tenant-Id`;
  404 for an unknown, foreign or unfinished ride; 409 while no split can be decided, the caller keeps its record pending).
  Ride history shows `platformFee`/`driverShare` to the ride's own driver
  only (Rider_DriverEarningsService reads it with the driver's token); the internal admin ride API shows it to staff.
  The split is taken from the plan in force on the ride's own day (`created_at`), not the day it is fixed.
- **SaleLedgerClient** (`RideSaleLedgerService`, ShedLock `ride-sale-ledger`): with `rider.sales-ledger.enabled`
  (`RIDE_SALES_LEDGER_ENABLED`, off by default) every finished ride with an operator and a fixed split is booked once to
  Rider_FranchiseService `POST /api/v1/franchise/internal/ledger/postings` under `ride-completed:<rideId>`: no `franchiseId`
  for a company-run ride, the franchise for a franchise ride, the driver as `providerUserId`, the ride's day and city. The ride
  row is the queue (`sale_posted_at`, `sale_post_attempts`, `next_sale_post_at`, V17); a refused sale (no plan in force) backs
  off from 5 minutes up to 6 hours and is tried again, an outage ends the run. Only rides of the last 7 days are booked.
  With `rider.sales-ledger.sales-journal` (`RIDE_SALES_JOURNAL_ENABLED`, on in `application.properties`; needs
  `FRANCHISE_SALES_JOURNAL_ENABLED=true` in the franchise service, its default) each posting also says how the ride was paid
  (`WALLET` with the rider, `CASH`, else `GATEWAY`) and is booked as one Wallet journal with every party's share: a wallet ride
  is paid through it by the wallet settlement job (the direct `ride-settlements` call is not made), any other ride is booked
  once its payment is complete. Only the answer `SALE_BOOKED` completes a posting that carried a payment; `SALE_REVERSED`
  (or a 409 `SALE_REFUSED`) fails the wallet ride's payment; `SALES_JOURNAL_DISABLED` or any other answer leaves the ride
  `PAYMENT_PENDING`, warns once per ride and retries with the usual backoff. Repair of older rides:
  `docs/runbooks/WALLET_RIDES_REPOST.md`.
- **PricingServiceClient** → base URL `${PRICING_SERVICE_URL:http://localhost:9114}/api/v1`
  - `GET /internal/pricing/waiting-rate?cityCode=&vehicleType=` → `{waitingChargePerMin, cityCode, vehicleType}`,
    read when the driver arrives (`WaitingRateResolver`). Pricing down or refusing → rate 0 with a warning; the
    arrival is never blocked.
  - `POST /pricing/estimate` body `{pickupLat, pickupLng, dropLat, dropLng,
    vehicleType, promoCode}` → assumed response
    `{estimatedFare, distanceKm, quoteToken, quoteExpiresAtEpochMs}`. Called on
    `POST /rides` to attach an `estimatedFare`.
  - `POST /pricing/quote/verify` body `{quoteToken, rideId}` → assumed response
    `{valid, lockedFare, reason}`. Exposed via `RideService.verifyQuote(...)`
    for confirming/locking a fare — wire this into whichever endpoint the
    rider-app flow calls to lock a quote (left as a hook since the actual
    Pricing quote-locking flow is being finalized in parallel).
  - **These are assumed contracts — reconcile field names/paths with the real
    Pricing service.**

- **DispatchServiceClient** → base URL `${DISPATCH_SERVICE_URL:http://localhost:9108}/api/v1`
  - `POST /dispatch/rides/{rideId}/search` body `{pickupLat, pickupLng,
    vehicleType, customerId}` → assumed response `{accepted, searchId,
    message}`. Called right after a ride enters `SEARCHING`. Non-fatal on
    failure — the ride stays `SEARCHING` and is later auto-expired to
    `NO_DRIVER` by `StaleSearchScheduler` if nothing calls back.
  - Dispatch is expected to call back **into** this service via
    `POST /api/v1/ride/rides/{rideId}/assign-driver` once it finds a driver (see
    Inbound above).
  - **This is an assumed contract — reconcile with the real Dispatch service.**

## WebSocket contract

STOMP endpoint: `/ws` (native WebSocket) and `/ws-sockjs` (SockJS fallback for
browser tooling), both under the `/api/v1` context path
(`/api/v1/ride/ws`, `/api/v1/ride/ws-sockjs`).

Topic: one per ride, `/topic/rides/{rideId}`. Events broadcast on it
(`RideEventPublisher`), per HLD §15:
- `DRIVER_ASSIGNED`
- `DRIVER_LOCATION_UPDATED` — **now implemented**, but not on this main topic: it is relayed on
  the sibling per-ride topic `/topic/rides/{rideId}/location` instead (see "Ride chat + in-ride
  call signaling + driver-location relay" below for the full contract). Earlier drafts of this
  doc described this as "relayed from the Location service" — that turned out not to be the
  right shape: Location service has no reason to know about individual rides, so the driver
  app's client instead pings this service directly on a ride-scoped channel, which then relays
  to the one rider watching that ride. Location service's own Redis-backed GPS store (used for
  dispatch/nearby-search) is untouched and unrelated to this relay.
- `DRIVER_ARRIVED` (published as event `DRIVER_ARRIVED` when the driver
  reaches `DRIVER_AT_PICKUP`)
- `RIDE_STARTED`
- `RIDE_COMPLETED`
- `RIDE_CANCELLED`, `PAYMENT_FAILED`, `RIDE_CLOSED`, `NO_DRIVER` (additional
  terminal-state events beyond the HLD's minimum list, useful for the rider app
  to update its UI without polling)
- `PAYMENT_COMPLETED` / `PAYMENT_FAILED` are always published **before** `RIDE_CLOSED` (cash confirmation and every
  payment result); these three frames carry `paymentStatus`.
- Early drop: `EARLY_DROP_REQUESTED` `{status, earlyDropExpiresAt, dropLat, dropLng, finalFare}`, then either
  `EARLY_DROP_ACCEPTED` / `EARLY_DROP_AUTO_ACCEPTED` (followed by `RIDE_COMPLETED`, `PAYMENT_PENDING`),
  `RIDE_DISPUTE_OPENED` (escalated, followed by `RIDE_COMPLETED`, `PAYMENT_PENDING`) or
  `EARLY_DROP_DECLINED` / `EARLY_DROP_AUTO_DECLINED` (status back to `RIDE_STARTED`).
- Ride events of docs/RIDE_FLOW_FIXES_2026-11.md section 3 (same names as the NMS pushes; optional fields omitted when
  null): `DRIVER_NEARBY` `{status, distanceMeters, driverName, vehicleNumber}`; `DRIVER_ARRIVED` (status
  `DRIVER_AT_PICKUP`) `{arrivedAtPickupAt, freeWaitingMinutes, waitingChargePerMin}`; `WAITING_CHARGE_STARTED`
  `{waitingChargePerMin}`; `RIDE_STARTED` `{waitingMinutes, waitingCharge}`; `PAYMENT_PENDING` `{finalFare,
  paymentMethod, waitingCharge}`; `PAYMENT_COMPLETED` / `PAYMENT_FAILED` / `RIDE_CLOSED` `{paymentStatus, finalFare,
  paymentMethod}`; `RIDE_DISPUTE_OPENED` `{finalFare, disputeStatus, reason}`; `RIDE_DISPUTE_RESOLVED` `{finalFare,
  disputeStatus, resolution}`.

**Reconnect contract:** REST remains authoritative. A client that drops its
WebSocket connection (backgrounded app, network blip) does **not** try to
replay missed events — it simply calls `GET /api/v1/ride/rides/{rideId}` again on
reconnect to resync state, then resumes listening on the topic.

## Ride chat + in-ride call signaling + driver-location relay

Ported from the monolith's `booking/chat/` package (`ChatController`, `CallController`,
`ChatService`, `RideChat`/`RideChatRepositoryPort` + their JPA adapters). Chat is ride-scoped
(it only exists in the context of an active ride), so it lives here with the ride record
rather than as its own microservice — see `com.rider.rideservice.chat`.

**Ported verbatim (schema + core logic):**
- `ride_chats` / `ride_chat_entries` tables — copied verbatim from the monolith's
  `V1__baseline_schema.sql` into `V2__ride_chat.sql`.
- `ChatEntryEntity` field layout — identical to the monolith's JPA entity.
- Send/fetch logic (`ChatService.sendMessage`/`getMessages`) — same shape: append a chat
  entry, bump the chat header's `lastUpdated`, return messages ordered by timestamp.
- Call signaling verbs (`initiate`/`decline`/`answer`/`end`) — same four-verb relay as the
  monolith's `CallController`. Note this is **signaling only**: neither the monolith nor this
  port implements WebRTC SDP offer/answer/ICE-candidate exchange or any TURN/STUN media relay
  — the monolith's "call" feature is an invite/answer/decline/end handshake broadcast over
  STOMP (+ FCM), with the actual audio path out of band (e.g. a regular phone call placed once
  the invite is accepted). Building real WebRTC media relay infrastructure is new work this
  service does not currently own and is explicitly out of scope for this port.

**Adapted / genuinely new:**
- **Persistence provider indirection removed.** The monolith supported both a Mongo and a JPA
  adapter behind `RideChatRepositoryPort`, selected by `rider.persistence.provider`. This
  microservice only ever runs on Postgres, so `ChatService` talks to
  `RideChatRepository`/`ChatEntryRepository` directly — no port/adapter layer.
- **Ownership enforcement (new).** The monolith's `ChatController`/`ChatService`/`CallController`
  trusted the client-supplied `senderId`/`senderRole`/`callerRole` in the request body with no
  check that the caller was actually a party to the ride. This port derives the caller's
  identity from the authenticated JWT principal (`AuthPrincipal`) and requires them to be the
  ride's own `customerId` or `driverId` (see `RideParticipantAccess`) — stricter than the
  monolith. Chat history reads additionally allow an `ADMIN` principal (ops/support
  visibility); call signaling never does, since a call only ever has two real parties.
  Clients no longer send `senderId`/`senderRole`/`callerRole` at all — the server derives them.
- **Topic naming.** The monolith's call events went to per-user topics
  (`/topic/driver.{driverId}`, `/topic/customer.{userId}`) because it had no per-ride topic.
  This service already has one (`/topic/rides/{rideId}`, see `RideEventPublisher`), so both
  chat and call events are published on sibling topics instead — see the contract below.
- **No FCM push fan-out.** The monolith's push-notification path (`IRideNotificationService`)
  is not ported — this microservice has no notification-service dependency. Delivery is via
  the STOMP topic only; a backgrounded app missing a live message/call invite is an accepted
  gap pending a real Notification service in this architecture.
- **Call eligibility window.** Calls are only allowed while the driver is assigned through
  pickup — `DRIVER_ASSIGNED`, `DRIVER_ACCEPTED`, `DRIVER_ARRIVING`, `DRIVER_AT_PICKUP` — mapped
  from the monolith's `DRIVER_ASSIGNED`/`EN_ROUTE`/`ARRIVED` window onto this service's own
  `RideStatus` names.

**Driver-location relay (new, follows the same pattern as chat/call above):**

Closes the HLD real-time-architecture gap where `DRIVER_LOCATION_UPDATED` is listed as a
WebSocket event customers should receive live, but nothing forwarded a moving driver's position
to the one rider watching a specific ride. See `com.rider.rideservice.location` /
`DriverLocationRelayService` javadoc for the full rationale.

- **Not a Location-service change, not Ride polling Location.** Rider_LocationService keeps
  storing every driver's GPS pings in Redis via the driver app's own separate
  `POST /location/drivers/{driverId}/ping` — that flow, and the dispatch/nearby-search geo index
  it backs, is completely untouched. This is a second, ride-scoped channel: while a ride is
  active, the driver app *also* pings this service directly (in addition to, not instead of,
  its Location ping).
- **No persistence.** Location pings are transient/high-frequency and are never written to
  Postgres — doing so would defeat the exact data-volume reasoning that put Location's own store
  in Redis in the first place. This relay only ever lives in-memory for the duration of the
  WebSocket broadcast.
- **Ownership.** Only the ride's *assigned driver* may publish — reuses
  `RideParticipantAccess.resolveRole` (now `public`, shared out of the `chat` package) and then
  additionally requires the resolved role to be `DRIVER` specifically (unlike chat, the
  customer — even though they're a legitimate ride participant — may not publish location
  updates; only read them from the topic).
- **Status window.** Relayed while the ride is `DRIVER_ASSIGNED` through `RIDE_STARTED` —
  slightly wider than the call-signaling window (which stops at `DRIVER_AT_PICKUP`, since
  there's no reason to ring the rider once the trip has started): the rider still wants to watch
  the car move on the map for the duration of the actual trip. Outside this window the request
  is rejected (`BookingException`, HTTP 400 via `GlobalExceptionHandler`), not silently dropped.

### REST API

| Method | Path | Notes |
|---|---|---|
| POST | `/api/v1/ride/rides/{rideId}/chat` | Body `{message}`. Sender identity comes from the JWT, not the body. Persists + broadcasts on `/topic/rides/{rideId}/chat`. |
| GET | `/api/v1/ride/rides/{rideId}/chat` | Full chat history, oldest first. Caller must be the ride's customer/driver, or `ADMIN`. |
| POST | `/api/v1/ride/rides/{rideId}/call/initiate` | Only while the ride is `DRIVER_ASSIGNED`..`DRIVER_AT_PICKUP`. |
| POST | `/api/v1/ride/rides/{rideId}/call/decline` | |
| POST | `/api/v1/ride/rides/{rideId}/call/answer` | |
| POST | `/api/v1/ride/rides/{rideId}/call/end` | |
| POST | `/api/v1/ride/rides/{rideId}/location` | Body `{lat, lng, headingDegrees?, speedKmh?}`. **Driver app only** — the ride's assigned driver, while `DRIVER_ASSIGNED`..`RIDE_STARTED`. No history/fetch endpoint (pings are not persisted); broadcasts on `/topic/rides/{rideId}/location`. |

### WebSocket topic contract (client integration)

Same STOMP endpoint as everything else (`/api/v1/ride/ws` / `/api/v1/ride/ws-sockjs`). A client already
subscribed to `/topic/rides/{rideId}` for lifecycle events subscribes to sibling topics for
chat/call/location:

- **`/topic/rides/{rideId}/chat`** — broadcasts a `ChatMessageDto`
  (`{id, rideId, senderId, senderRole, message, timestamp}`) every time either party sends a
  message (also returned synchronously from the `POST .../chat` call).
- **`/topic/rides/{rideId}/call`** — broadcasts a `CallEventMessage`
  (`{event, rideId, actorRole}`) where `event` is one of `call_invite`, `call_declined`,
  `call_answered`, `call_ended`.
- **`/topic/rides/{rideId}/location`** — broadcasts a `DriverLocationUpdate`
  (`{rideId, lat, lng, headingDegrees, speedKmh, timestamp}`) every time the assigned driver
  posts to `POST /rides/{rideId}/location` (also returned synchronously from that call).
  `headingDegrees`/`speedKmh` are nullable — omit them if the driver client doesn't have them.

Same reconnect contract as lifecycle events: REST stays authoritative for history
(`GET /rides/{rideId}/chat`); a client that drops its socket just re-fetches on reconnect
instead of relying on the topic for anything but live delivery. There is no REST fallback for
location (it isn't persisted) — a client that misses pings simply waits for the next one.

## Cities and serviceability

Only active with live config (`rider.config.live.enabled=true`); without it no city is resolved and nothing is refused.

- **Pickup city.** On instant and scheduled booking the pickup point is looked up with `CityLocator` (config-client) for
  the ride's organization. A FOUND city is stored in `ride_requests.city_code`, sent to Pricing in the estimate and to
  Dispatch as the last field of `RideCreatedEvent`, and used to read the ride's settings (`RideSettings` getters take
  `(cityCode, tenantId)`). UNKNOWN (Config unreachable, nothing cached) never refuses; the ride has no city.
- **Refusals** (only when `ride.serviceability.enforce` is true for the city, or the organization/global value when the
  pickup is in no city), HTTP 422 with `errorCode` in the standard envelope: pickup in no city or a city that is not
  LIVE → `RIDE_NOT_SERVICEABLE`; drop outside the pickup city with `ride.dropOutsideArea=BLOCK` →
  `RIDE_DROP_OUTSIDE_AREA`; Pricing's estimate says `pickupAllowed=false` → `RIDE_PICKUP_RESTRICTED` (instant booking
  only: scheduling does not ask Pricing).
- **Long-pickup fee.** `assign-driver` with `pickupDistanceKm` asks Pricing
  `POST /api/v1/internal/pricing/long-pickup-fee {cityCode, vehicleType, pickupDistanceKm}` (outside the transaction).
  A fee > 0 is stored in `long_pickup_fee` and included in `estimatedFare`; repeating the call for the same driver adds
  nothing, a new driver replaces the previous fee, an admin reassign drops it. Pricing down or answering an error → no
  fee, logged. `RideResponse` exposes `cityCode` and `longPickupFee`.

## Trip location checks and early drop

Settings per city and organization from Config (`ride.arrival.radiusMeters`, `ride.completion.radiusMeters`,
`ride.locationCheck.enforce` (**on** by default since November 2026), `ride.location.maxAgeSeconds`,
`ride.locationOverride.allowed`, `ride.earlyDrop.confirmTimeoutSeconds` (default 180),
`ride.earlyDrop.voiceCallAfterSeconds` (default 45, 0 = no call), `ride.earlyDrop.timeoutAction` ACCEPT|REJECT|ESCALATE
(default ESCALATE)); catalogue defaults without live config. Environments seeded before keep their stored values:
change them on the Settings screen (HIGH risk ones go through approval).

- **Position used:** Location's latest ping of the driver (`GET /api/v1/internal/location/drivers/{id}/position`,
  service token, the ride's organization) when no older than `maxAgeSeconds`; else the app's body fix
  `{lat, lng, accuracyMeters, capturedAt, overrideReason, overrideNote}` when that fresh; else none. Location being down
  counts as "no ping".
- **Arrived:** farther than the arrival radius and enforced → 422 `RIDE_NOT_AT_PICKUP` with `distanceMeters` and
  `radiusMeters` in the envelope. **Complete:** farther than the completion radius and enforced → 409
  `EARLY_DROP_CONFIRMATION_REQUIRED` (the app then requests an early drop). No position and enforced: overrides not
  allowed → 422 `RIDE_LOCATION_OVERRIDE_NOT_ALLOWED`; no `overrideReason` → 422 `RIDE_LOCATION_REQUIRED`; with a
  reason it proceeds and `locationOverrideReason` is stored. Enforcement off → always proceeds.
- Every outcome (refusals as rows without a status change) is in the lifecycle log with `{distanceMeters, radiusMeters,
  positionSource (LOCATION|CLIENT|NONE), positionAgeSeconds, overrideReason, enforced, outcome}`.
- **Early drop** (`EARLY_DROP_REQUESTED`): NMS push to the customer (`EARLY_DROP_REQUESTED`, origin `rider-ride`, entity
  RIDE) and to the driver for the decision (`EARLY_DROP_ACCEPTED` / `EARLY_DROP_DECLINED`). `EarlyDropTimeoutScheduler`
  (ShedLock `early-drop-timeouts`, every `rider.early-drop.timeout-sweep-interval-ms`, default 5 s) applies the timeout
  action to requests past `earlyDropExpiresAt`; each decision is re-checked under the ride lock, so it is idempotent.
  The fare is always the original estimate (no recompute). `EARLY_DROP_REQUESTED` counts as active/in trip (one-active-
  ride guards, active-ride cache, location relay, admin "in progress"); a rider/driver cancel is still refused once the
  trip has started (the state machine allows cancels from it for admin/system paths).
- **Escalation** (B6/F3): the `EARLY_DROP_REQUESTED` push goes to FCM_PUSH, IN_APP and SMS (`toPhone` = the customer's
  phone; variables `rideId`, `finalFare`, `earlyDropExpiresAt`, and the older `expiresAt`). After
  `voiceCallAfterSeconds` without an answer (and before the answer time) `EarlyDropVoiceCallService` (ShedLock
  `early-drop-voice-calls`, every `rider.early-drop.voice-call-sweep-interval-ms`, default 5 s) asks NMS once for
  `EARLY_DROP_CONFIRM_CALL` (channel VOICE, `toPhone`, variables `rideId`, `finalFare`, `dropAddress`), claimed with
  `early_drop_voice_call_at`. The answer arrives on Kafka **`nms-voice-responses`** (`VoiceResponseConsumer`, group
  `rider.kafka.voice-response-group`, dead letters on `nms-voice-responses.DLT`): only records with a digit count;
  `1` accepts as the customer, `2` escalates (`EARLY_DROP_DISPUTED_BY_CALL`); idempotent on `eventId` through the
  `ride_inbox_events` inbox; a `tenantId` that differs from the ride's organization is ignored.
- **ESCALATE** completes the trip at the chargeable fare (state-machine event `early_drop_escalated`) with
  `dispute_status=OPEN`, frame and push `RIDE_DISPUTE_OPENED {rideId, reason}` to the customer. A driver completion
  without a usable position on a location-override reason also opens a dispute (`COMPLETED_WITH_OVERRIDE`).

## Driver nearby, waiting charge and payment pushes

- **Driver nearby** (F1): every accepted driver ping (`DriverLocationRelayService`) is checked by
  `DriverNearbyService` against the cached access snapshot (pickup, city, "already told"): while DRIVER_ASSIGNED /
  DRIVER_ACCEPTED / DRIVER_ARRIVING and within `ride.driverNearby.radiusMeters` (default 1000 m, per city, haversine)
  the first ping claims `driver_nearby_notified_at` with a conditional update and sends `DRIVER_NEARBY` (frame + push
  FCM_PUSH, IN_APP; `rideId`, `distanceMeters`, `driverName`, `vehicleNumber`), so concurrent pings or instances send
  it once. An admin reassignment resets it.
- **Waiting charge** (F2): on arrival the ride stores `arrived_at_pickup_at` (injected `Clock`), `free_waiting_minutes`
  (`ride.waiting.freeMinutes`, default 3, per city) and `waiting_charge_per_min` (Pricing's card, 0 when Pricing cannot
  answer). `WaitingChargeScheduler` (ShedLock `waiting-charge-notices`, every `rider.waiting.notice-sweep-interval-ms`,
  default 10 s) sends `WAITING_CHARGE_STARTED {rideId, waitingChargePerMin}` once when the free minutes are over and the
  ride is still DRIVER_AT_PICKUP (not for a rate of 0). On start: `waiting_minutes = max(0, ceil((start - arrival) /
  60 s) - free)`, `waiting_charge = minutes x rate` (HALF_UP, 2 dp), added to `estimated_fare` like `longPickupFee`
  (fixed once: a retried start never adds it again). `RideResponse` exposes all of them.
- **Payment pushes** (B4): `PAYMENT_PENDING {rideId, finalFare, paymentMethod, waitingCharge}` when the ride enters
  PAYMENT_PENDING; `PAYMENT_COMPLETED {rideId, finalFare, paymentMethod}` and `RIDE_CLOSED {rideId, finalFare}` on a
  successful payment result (cash, wallet, gateway); all FCM_PUSH + IN_APP, entity RIDE.

## Disputes

`dispute_status` OPEN / RESOLVED_ACCEPTED / RESOLVED_ADJUSTED / RESOLVED_REFUNDED, `dispute_reason`, opened/resolved
times, `dispute_resolved_by`, `dispute_note` (V18). The wallet settlement skips rides with an OPEN dispute. Ops resolve
through the internal admin API: ACCEPT keeps the fare; ADJUST sets `finalFare` and REFUND sets 0 (cash or wallet) while
the ride is not paid, so the settlement then charges the decided amount; for a ride already paid (captured gateway
payment, settled wallet, confirmed cash) ADJUST/REFUND only record the decision and note (refunds belong to Payment /
Wallet). Each resolution writes an ADMIN lifecycle row (`dispute_resolved`, also on the `ride-lifecycle` topic) and
sends `RIDE_DISPUTE_RESOLVED {rideId, resolution, finalFare}` to the customer.

## Live trip sharing

Table `ride_share_links` (V13): `tenant_id`, `ride_id`, `customer_id`, `token_hash` (SHA-256 of 32 random bytes,
base64url; the token itself is never stored), `expires_at` = min(created + `ride.share.maxHours`, ride end +
`ride.share.endedGraceMinutes`), `revoked_at`, `ended_at`. Because the token is never stored it cannot be shown again: a
second create while a link is active issues another token on the same expiry (the earlier link keeps working; at most
10 active per ride, the oldest is revoked beyond that); DELETE revokes them all. When the ride leaves the trackable
statuses (`ShareLinkEndListener`, any path incl. admin) the links' expiry is capped at now + grace. The public read takes
the organization from the link row; the position comes from `ride:lastloc:{rideId}` (Redis, 120 s, written by the
location relay) else Location; driver first name, photo and vehicle from Dispatch, cached 10 min in Redis; ETA =
distance / 25 km/h. No phone numbers, rider data, OTP or fare. Unknown, revoked or expired → bare 404. Domain audit
events `RIDE_SHARE_LINK_CREATED` / `RIDE_SHARE_LINK_REVOKED` go to the lifecycle log (this service has no audit client).

The link base is the admin setting `ride.share.baseUrl` (per city and organization) when set; otherwise the deployment
value `rider.share.default-base-url` (env `RIDE_SHARE_BASE_URL`, default `https://ops.pasupukumkuma.net`, the staff
portal that serves Rider_Web `/track`), so sharing works without manual configuration and an admin value still wins. The
deployment value must be an absolute `https://host[:port]` origin with no path, query or fragment (a trailing slash is
dropped, scheme and host lower-cased); anything else stops the service at startup (`ShareLinkProperties`). Empty means
no fallback: sharing then answers 503 until an admin fills the setting. Each Jenkins job passes its environment's portal
origin as the `RIDE_SHARE_BASE_URL` parameter.

## Configuration

See `src/main/resources/application.properties` (+ `-dev`/`-local`/`-prod`
profiles). Key env vars:

| Env var | Default | Purpose |
|---|---|---|
| `SERVER_PORT` | `9115` | HTTP port |
| `JWT_SECRET` | (dev default, ≥32 chars) | Bearer-token validation, same scheme as the monolith |
| `DATASOURCE_URL` | `jdbc:postgresql://localhost:5432/rider_ride` | Owns its own `rider_ride` DB |
| `DATASOURCE_USERNAME` / `DATASOURCE_PASSWORD` | `rider` / `rider` | |
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` | Backs `RideLockService`'s distributed lock |
| `PRICING_SERVICE_URL` | `http://localhost:9114` | Pricing service base URL |
| `DISPATCH_SERVICE_URL` | `http://localhost:9108` | Dispatch service base URL |
| `CUSTOMER_SERVICE_URL` | `http://localhost:9107` | Customer service base URL (emergency contact, customer phone) |
| `RIDE_SEARCH_NO_DRIVER_TIMEOUT_SECONDS` | `240` | `SEARCHING` → `NO_DRIVER` timeout in seconds (180–300; live Config key `ride.search.noDriverTimeoutSeconds`, per city; replaces the retired `dispatch.noDriverTimeoutMinutes`) |
| `RIDE_NO_DRIVER_SWEEP_INTERVAL_MS` | `10000` | How often the no-driver sweep (`StaleSearchScheduler` → `NoDriverTimeoutService`, ShedLock) runs |
| `CANCELLATION_DRIVER_ARRIVING_FEE` | `50.0` | HLD §3.2 fee for cancelling during `DRIVER_ARRIVING` |
| `SOS_ESCALATION_THRESHOLD_MINUTES` | `10` | SOS alert escalation threshold |
| `RIDE_SHARE_BASE_URL` | `https://ops.pasupukumkuma.net` | Tracking-page origin for share links when `ride.share.baseUrl` is empty (`rider.share.default-base-url`; https origin, no path; invalid stops startup; empty = sharing off) |

## Running

```bash
# Compile / test
./gradlew compileJava
./gradlew test

# Local run (needs Postgres `rider_ride` + Redis reachable at the configured host/port)
./gradlew bootRun

# Full stack via docker-compose (own postgres + redis + the service itself)
docker compose up --build
```

## Distributed locking & scheduling

- `RideLockService` — short-lived Redis lock (`ride:lock:{rideId}`, 5s TTL)
  guarding every state-transition write, ported from the monolith's
  `RideLockService`. JPA optimistic locking (`RideRequestEntity.version`)
  is the correctness backstop; the Redis lock just fails fast under
  concurrent transition attempts instead of racing to a wasted write.
- `StaleSearchScheduler` — every 10 s (ShedLock) runs `NoDriverTimeoutService`: a `SEARCHING` ride whose search started (`search_started_at`, V19) more than `ride.search.noDriverTimeoutSeconds` ago (default 240 s, per city, 180–300) moves to `NO_DRIVER` under the ride lock (idempotent), publishes the `NO_DRIVER` frame on `/topic/rides/{id}` and the NMS `NO_DRIVER_FOUND` push (FCM + in-app, variable `searchTimeoutSeconds`); the lifecycle event makes Dispatch withdraw open offers.
- `ScheduledRideService.activateDueScheduledRides()` — promotes `SCHEDULED`
  rides whose `scheduledAt` has arrived into `CREATED`.
- `SosEscalationScheduler` — escalates unacknowledged `NEW` SOS alerts.

All three scheduled jobs use ShedLock (`shedlock` table) to avoid duplicate
execution once this service is scaled to multiple instances.

## Tests

- `RideServiceApplicationTests` — Spring context loads against an in-memory
  H2 database (Postgres-compatibility mode), no live Postgres/Redis required.
- `RideStateMachineTest` — unit tests for the transition table, including the
  illegal-transition case (`RIDE_STARTED` → `DRIVER_ASSIGNED` is rejected both
  via the event API and the status-to-status `validate()`/`isAllowed()` API).
