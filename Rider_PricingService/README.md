# Rider Pricing Service

Extracted from `Rider_BookingsAPI` as part of the move from "modular monolith" to the
target microservices architecture (Ride | Driver | Pricing | Payment | Location). This
service implements the **Pricing** box: fare estimation, surge, fare configuration, and
promo codes.

## Scope

**Owns:**
- Fare estimation (`/pricing/estimate`) — base fare + distance*rate + time*rate + night
  charge % + waiting charge, floored at a per-vehicle-type minimum fare, then surge and
  an optional promo discount applied on top.
- Signed, short-lived fare quotes so a caller (the future Ride service) can verify a
  previously quoted price wasn't tampered with before creating a ride
  (`/pricing/quote/verify`).
- Promo code validation and redemption bookkeeping (`/pricing/promo/validate`).
- Fare configuration administration — data-driven rate cards, per HLD's "do not
  hard-code city-specific prices" principle (`/pricing/fare-configs*`).
- City and area pricing (design `docs/CITY_SERVICE_AREA_RADIUS_AND_FARES.md` 7.6): a rate card per city
  (`fare_configs.city_code`, one active card per organization and city; lookup city card, else default card, else
  the built-in rates), geo zones with type, pickup/drop fees, vehicle types, priority, restricted pickups and an
  airport queue flag, the per-city night window in the city's time zone, the outside-area fee and the long-pickup
  fee. Every switch is off by default (`pricing.zones.enabled`, fees 0), so nothing changes until an admin turns it
  on per city. The city comes from the request's `cityCode` or, with live config on, from the shared `CityLocator`.
- Manual zone surge (owned here, on `geo_zones`), set by Rider_AdminAPI.

**Internal API (service token, organization from `X-Tenant-Id`, envelope `{status, object, errorMsg}`):**
`POST /api/v1/internal/pricing/estimate`, `POST /api/v1/internal/pricing/quote/verify`,
`POST /api/v1/internal/pricing/long-pickup-fee` (`{cityCode, vehicleType, pickupDistanceKm}` → `{fee, freeKm,
perKmFee, maxFee}`), `GET /api/v1/internal/pricing/waiting-rate?cityCode=&vehicleType=` (→ `{waitingChargePerMin,
cityCode, vehicleType}`: the waiting charge per minute of the same rate card the estimate uses, city card else default
card else the built-in rates, scale 4; 400 for a vehicle type with no rate at all; read by Rider_RideService when the
driver arrives at pickup, which charges every started minute after `ride.waiting.freeMinutes`),
`GET /api/v1/internal/pricing/geo-zones?cityCode=` (active zones, all fields; read by
Rider_DispatchService), `PUT|DELETE /api/v1/internal/pricing/geo-zones/{id}/surge-override` (`{multiplier, expiresAt,
setBy}`) and `GET /api/v1/internal/pricing/geo-zones/surge-overrides` (read and written by Rider_AdminAPI),
`/api/v1/internal/admin/fare-configs` (raw JSON, optional `cityCode`).

**Calls:** Rider_ConfigService only (live settings and city service areas, through the shared config client; only
when `rider.config.live.enabled=true`). Nothing calls back into a caller of Pricing, so there is no cycle.

**Vehicle types:** the catalogue of types is owned by Rider_ConfigService (Config settings, Vehicle types). Pricing stores any
code shaped like a catalogue code (`[A-Z][A-Z0-9_]{1,29}`; legacy names such as "Cab Economy" map to `CAB_ECONOMY`). On the two
admin writes that store a code (a rate card line, a geo-zone vehicle filter) the code is also checked against the catalogue through
the shared `VehicleTypeCatalogue` (`GET /api/v1/config/internal/vehicle-types`), and an unknown code is a 400. The check **fails open**:
with live config off, when Config cannot be reached and nothing recent is cached, or when Config answers with no types at all, every
well-formed code is accepted and a warning is logged once. Fare estimates never ask Config: a type with no rate card line is refused
(only the five original types have built-in fallback rates).

**Tables owned:** `fare_configs`, `fare_config_vehicle_rates`, `geo_zones`, `promo_codes`,
`promo_code_vehicle_types`, `promo_code_usages` (own `rider_pricing` Postgres database,
independent of the monolith's `rider` database).

## Deliberately NOT implemented yet

- **Dynamic/ML-based pricing** — the fare formula is the same linear formula ported from
  the monolith (base + distance + time + night% + waiting, surge, minimum-fare floor). No
  demand-prediction model.
- **Live surge signal collection** — Pricing does not call the Location/Driver services
  to count nearby drivers or pending ride requests itself (that would recreate a
  cross-service dependency the extraction is meant to remove). `/pricing/estimate`
  accepts `nearbyDriverCount`/`pendingRideRequestCount` as optional inputs from whichever
  caller already has that signal (Location/Dispatch); omitting them means no surge.
- **Distributed replay protection / distributed locking for promo redemption** — the
  monolith uses Redis for both the fare-quote one-time-use guard and an in-flight lock
  during promo validation. This service has no Redis dependency (kept out of scope for a
  first extraction), so fare-quote replay protection is an in-memory, per-instance
  best-effort guard, and promo redemption relies on the DB's atomic `usedCount` increment
  without an extra in-flight lock. Revisit with a shared cache if this becomes multi-
  instance and highly concurrent.
- **Role-based authorization on admin endpoints** — `/pricing/fare-configs*` currently
  only requires *any* valid bearer token, not a specific admin role. The monolith's admin
  flows go through a separate admin-api token that isn't modeled here yet.
- **Login/token issuance** — this service has no `/auth` endpoint. It only validates
  bearer tokens signed with the shared `jwt.secret`, issued elsewhere (the monolith, for
  now).
- **Ride, driver, dispatch, and payment logic** — out of scope by design; those are (or
  will be) separate services.

## Running locally

```bash
./gradlew bootRun
```

Needs a Postgres reachable at `spring.datasource.url` (default
`jdbc:postgresql://localhost:5432/rider_pricing`, user/pass `rider`/`rider`) — override
via `DATASOURCE_URL` / `DATASOURCE_USERNAME` / `DATASOURCE_PASSWORD`. Flyway applies
`src/main/resources/db/migration/V1__baseline_schema.sql` on startup.

Or standalone with its own Postgres via Docker:

```bash
docker compose up -d --build
```

- **Port:** `9114`
- **Base path:** `/api/v1` (e.g. `POST http://localhost:9114/api/v1/pricing/estimate`)
- **Health:** `GET /api/v1/pricing/health` or `GET /api/v1/actuator/health` (both public,
  no auth required)

All other `/pricing/**` endpoints require `Authorization: Bearer <token>`, validated
against the same `jwt.secret` as the monolith (signature + expiry only — no login
endpoint here).

## Tests

```bash
./gradlew test
```

Uses H2 in-memory for the Spring context / Flyway migration, so no live Postgres is
needed to build or test.
