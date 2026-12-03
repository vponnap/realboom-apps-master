# Rider Dispatch Service

The **Driver / Dispatch** microservice, extracted from `Rider_BookingsAPI` (the monolith)
as part of the move from "modular monolith" to the target "Option B — Microservices"
architecture. Corresponds to the **Driver** box in the 5-box target architecture
(Ride | Driver | Pricing | Payment | Location).

## Scope

**Owns:**
- Driver identity/profile (`drivers` table): name, phone, vehicle, license, etc.
- Driver operational status (HLD §4.3): `OFFLINE`, `AVAILABLE`, `OFFERED`, `BUSY`,
  `ON_TRIP`, `SUSPENDED` — and a Redis cache of that status for fast matching lookups.
- Ride-offer dispatch/matching: batched offers to top-ranked nearby AVAILABLE drivers,
  ranked by distance adjusted for each driver's acceptance-rate history.
- Driver acceptance-rate tracking (`DriverAcceptanceRateService`, Redis-backed EMA).
- Driver push-notification tokens (`driver_fcm_tokens`) and the dispatch audit trail
  (`driver_ride_request_events`).

**Explicitly does NOT own:**
- GPS coordinate storage or spatial search — that's the **Location** service. This
  service calls it over HTTP (`LocationServiceClient`) for nearby-driver candidates.
- The ride/booking record itself or its state machine (PENDING/EN_ROUTE/ARRIVED/
  STARTED/COMPLETED/CANCELLED) — that's the **Ride** service. This service calls it
  over HTTP (`RideServiceClient`) to read ride details and to report the outcome of a
  match (driver assigned).
- Fare calculation, payment, payout, KYC/onboarding documents, bank details — those
  stay in Pricing/Payment/a future Driver-Onboarding service. The `drivers` table (as
  copied verbatim from the monolith's schema) still has those columns; this service's
  `DriverEntity` deliberately leaves them unmapped.

## Owned tables (own Postgres database `rider_dispatch`)

Flyway migration `src/main/resources/db/migration/V1__baseline_schema.sql` creates
exactly 3 tables, with their `CREATE TABLE`/index statements copied verbatim from
`Rider_BookingsAPI/src/main/resources/db/migration/V1__baseline_schema.sql`:

- `drivers`
- `driver_fcm_tokens` (no primary key in the original schema — mapped here with a
  composite JPA `@IdClass` of `(driver_id, fcm_token)` rather than inventing a
  surrogate column that isn't in the verbatim schema)
- `driver_ride_request_events`

Note: `drivers.status` still has `DEFAULT 'INACTIVE'` in the copied DDL (a value from
the monolith's old `DriverStatus{ACTIVE,INACTIVE}` enum). This service always sets an
explicit status (`OFFLINE` on creation) on every write path, so that stale default is
inert — flagged here rather than silently changed, since the migration was copied
verbatim per the extraction brief.

## Inter-service HTTP contract assumed (for reconciliation with the other services)

### Location service — `${LOCATION_SERVICE_URL:http://localhost:9011}/api/v1`

```
GET /location/drivers/nearby?lat={lat}&lng={lng}&radiusKm={radiusKm}&vehicleType={vehicleType}
-> 200 OK
[
  { "driverId": "string", "latitude": 0.0, "longitude": 0.0, "distanceKm": 0.0 }
]
```
`vehicleType` is optional (omitted = any vehicle type). `distanceKm` may be `0`/absent,
in which case this service falls back to computing haversine distance itself from the
returned coordinates and the pickup point it already has.

### Ride service — `${RIDE_SERVICE_URL:http://localhost:9013}/api/v1/ride`

```
GET /rides/{rideId}
-> 200 OK { "id": "string", "status": "string", "pickupLat": 0.0, "pickupLng": 0.0, "vehicleType": "string" }
-> 404 if the ride doesn't exist

POST /rides/{rideId}/assign-driver
Body: { "driverId": "string", "pickupDistanceKm": 0.0 }
-> 200/204 on success, 404 if the ride doesn't exist
```
`pickupDistanceKm` is the accepted driver's distance to the pickup, stored on the driver's `OFFERED` event
(`driver_ride_request_events.distance_km`) when the offer was made; it is left out when unknown (offers made before
this field existed). Ride uses it for the long-pickup fee.

### Pricing service — `${PRICING_SERVICE_URL:http://localhost:9114}/api/v1` (airport queue only)

```
GET /internal/pricing/geo-zones?cityCode={cityCode}     (service token, X-Tenant-Id = the ride's organization)
-> 200 OK { "status": true, "object": [ { "id", "name", "zoneType", "polygonCoordinates": [[lat, lng], ...],
                                          "queueEnabled", "active", ... } ] }
```
Called only when `dispatch.airportQueue.enabled` is on for the ride's city; SAFE (retried) through its own
`ResilientCaller` (`rider.downstream.pricing.*`), cached 60 s per organization and city. An outage (or a rejection)
means no queue ordering for that round, never "no zones", and is not cached.

### Franchise service — may the driver go online (`FranchiseServiceClient`, V14)

When a driver goes from offline to online (`POST /drivers/{id}/status`), Dispatch asks
`GET {FRANCHISE_SERVICE_URL}/api/v1/franchise/internal/drivers/{userId}/subscription-status?tenantId=` (service token, SAFE,
`rider.downstream.franchise.*`). `required && !active` is refused with 409 and `errorCode` `SUBSCRIPTION_REQUIRED`, or
`SUBSCRIPTION_BLOCKED_DUES` when the dues limit blocked the renewal. The answer is kept per driver in `driver_subscription_gate`
and reused for `dispatch.subscription-gate.cache-ttl` (1 minute). Franchise unreachable: the driver goes online only when the last
kept answer let them work, otherwise 503 `SUBSCRIPTION_CHECK_UNAVAILABLE` (try again). Organizations without plans are unaffected;
changes between online states and going offline are never checked. Franchise never calls Dispatch.

### Config service — city of a ride (`CityLocator`, live config only)

When a ride-created event (or a search request) carries no `cityCode`, the city is found from the pickup point with
`CityLocator` (`GET /api/v1/config/internal/cities/service-areas`, cached in the library). Outside every city, or
Config unreachable: the search has no city and the organization/global settings apply.

These are the two endpoints this service calls; the Ride service is being built by a
different agent in parallel, so this contract should be reconciled with its actual
implementation once both exist.

Both clients (`LocationServiceClient`, `RideServiceClient`) are built on Spring
WebFlux's `WebClient` (see `config/WebClientConfig.java`), called synchronously via
`.block()` — this service's own controllers stay plain blocking `@RestController`
endpoints; `WebClient` is used purely as an HTTP client here, not for reactive request
handling. Each WebClient is wired with a reactor-netty `HttpClient` via
`ReactorClientHttpConnector` for connect/read/write/response timeouts, since these are
blocking calls on the hot dispatch path and a hung Location/Ride service must not hang
this service's request threads indefinitely. Timeouts are configurable
(`rider.http-client.*` / `HTTP_CLIENT_*_TIMEOUT_MS` env vars), defaulting to
connect=3000ms, read=5000ms, write=5000ms, response=5000ms.

## REST API — client-facing paths are served exactly as the gateway forwards them (no path rewrite); controllers map `/api/v1/dispatch/**`

- `POST /dispatch/drivers` — create driver profile
- `PUT /dispatch/drivers/{driverId}` — update driver profile
- `GET /dispatch/drivers/{driverId}` — driver profile + current status
- `POST /dispatch/drivers/{driverId}/status` — body `{ "status": "AVAILABLE" }` — transition operational status
- `GET /dispatch/drivers/{driverId}/acceptance-rate` — current EMA acceptance rate
- `POST /dispatch/rides/{rideId}/search` — body `{ pickupLat?, pickupLng?, vehicleType?, radiusKm?, cityCode? }`
  (all optional — falls back to the Ride service's own ride details when omitted).
  Finds nearby AVAILABLE drivers via the Location service, ranks them, offers to the
  top `rider.dispatch.batch-size`, records `OFFERED` events, and returns the batch
  **synchronously in the response** (see "Deferred" below).
- `POST /dispatch/offers/{rideId}/accept` — body `{ "driverId": "string" }` — validates
  the driver was actually offered this ride, calls the Ride service to assign the
  driver, marks the driver `BUSY`, records `ACCEPTED`.
- `POST /dispatch/offers/{rideId}/decline` — body `{ "driverId": "string", "reason"?: "string" }`
  — records `DECLINED`, reverts the driver to `AVAILABLE`.
- `GET /actuator/health`

## City settings (docs/CITY_SERVICE_AREA_RADIUS_AND_FARES.md 7.5)

Each search stores its ride's city (`dispatch_search.city_code`, V9). Every live dispatch setting is read with that
city and the ride's organization, passed explicitly (consumer and scheduler threads have no request organization).
The offer time-to-live is the exception: it stays organization/global, because the offer sweep expires offers of all
organizations at once and the accept check must agree with it. All new behaviour is off by default.

- Radius steps: the request's `radiusKm` → `dispatch.searchRadiiKmByVehicleType[vehicleType]` →
  `dispatch.searchRadiiKm` → the built-in `[5, 10, 20]` (a missing or invalid value moves on, with a warning naming the
  key); every step capped at `dispatch.maxPickupDistanceKm` (default 20, so the built-in steps are unchanged).
- `dispatch.restrictToCityDrivers`: only drivers whose `city` equals the ride's city code (ignoring case); drivers
  without a city, or a ride without a city, find no match while it is on.
- `dispatch.maxPickupEtaMinutes` > 0: skip drivers with `distanceKm * 60 / dispatch.avgPickupSpeedKmph` above it.
- `dispatch.airportQueue.enabled`: pickup inside a Pricing zone with `queueEnabled` → drivers inside that zone first,
  longest "available since" first (the driver's `updated_at`, written on every status change, so for an AVAILABLE
  driver it is when they last became available; a profile edit also writes it); the rest keep the normal ranking.

## Deliberately deferred / out of scope for this pass

- **Push-notification-triggered offers.** The monolith fans an offer out over
  WebSocket (STOMP) + FCM as soon as a batch is computed. This service has no
  WebSocket/FCM/messaging dependency at all (per the extraction brief's trimmed
  dependency list) — the offer batch is simply returned synchronously in the
  `POST /dispatch/rides/{rideId}/search` response. Whatever calls this service
  (an API gateway / the Ride service / a BFF) is responsible for pushing that batch
  to the offered drivers' devices.
- **Ride auto-cancellation on dispatch timeout.** The monolith's
  `PendingRideDispatchService.cancelStaleUnmatchedRides` mutates the ride itself,
  which this service doesn't own. `OfferTimeoutService` here only reverts an
  unanswered driver back to `AVAILABLE` and records an `EXPIRED` event + acceptance-
  rate penalty; the Ride service is expected to decide what happens to the ride
  (retry, cancel) on its own timeout.
- **Station-queue (FIFO) dispatch** for pre-positioned drivers at fixed stations —
  monolith-only feature (`StationQueueService`), not ported.
- Mongo, Kafka, mail, Firebase, AWS S3, ClickHouse, WebSocket — all excluded per the
  extraction brief's trimmed dependency list.
- Driver KYC documents, bank details, payouts, incentives — left in the monolith /
  belong to a future Driver-Onboarding or the Payment service.

## Running locally

```bash
docker compose up -d postgres redis   # or the full stack: docker compose up -d
./gradlew bootRun
```

Environment variables (all have working localhost defaults, see `application.properties`):
`DATASOURCE_URL`, `DATASOURCE_USERNAME`, `DATASOURCE_PASSWORD`, `REDIS_HOST`, `REDIS_PORT`,
`LOCATION_SERVICE_URL` (default `http://localhost:9011`), `RIDE_SERVICE_URL` (default
`http://localhost:9013`), `JWT_SECRET`, `DISPATCH_BATCH_SIZE`,
`DISPATCH_ACCEPTANCE_RATE_INFLUENCE_KM`, `DISPATCH_NO_DRIVER_TIMEOUT_MINUTES`,
`DISPATCH_OFFER_TTL_SECONDS` (default 20), `DISPATCH_MAX_ROUNDS` (default 30), `DISPATCH_SEARCH_DEADLINE_SECONDS` (default 420).

### Offer timeout and re-offer (ride flow, Nov 2026)

- Each offer lives `dispatch.offerTtlSeconds` (default **20 s**; one value for all cities because the sweep and the accept check must agree). The live `ride_offer` frame, the pending-offer answer (`GET /api/v1/dispatch/offers/pending`) and the offer push variables carry `offerTtlSeconds` and `expiresAt` / `offerExpiresAt` (ISO-8601 UTC); the driver app counts down to it.
- `OfferTimeoutService.sweep()` (every 10 s, ShedLock `dispatch-offer-timeout`, idempotent) expires unanswered offers, frees the driver, records EXPIRED, sends the `offer_expired` frame on `/topic/drivers/{id}/offers`, then runs the next round: the next ranked drivers (batch size, 1 in SEQUENTIAL), never a driver already offered the ride (declined, missed or withdrawn), widening through the radius steps. A decline starts the next round at once.
- Dispatch does not decide that a search failed: Rider_RideService ends it at `ride.search.noDriverTimeoutSeconds` (NO_DRIVER); the ride-lifecycle event then withdraws every open offer (`ride_cancelled_by_user` with reason `NO_DRIVER`). Keep `dispatch.searchDeadlineSeconds` (420) and `dispatch.maxRounds` (30) above that timeout. `rider.dispatch.no-driver-timeout-minutes` is unused here.

### Build / test

```bash
./gradlew compileJava   # or: cmd /c gradlew.bat compileJava
./gradlew test          # context-loads test uses H2, no live Postgres/Redis needed;
                         # DispatchRankerTest covers the acceptance-rate ranking math
                         # with a mocked DriverAcceptanceRateService — no Redis needed either.
```
