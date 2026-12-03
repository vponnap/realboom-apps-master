# Rider-LocationService

The **Location** microservice — one of five service boundaries (Ride | Driver | Pricing | Payment
| Location) in the move from the "modular monolith" (`Rider_BookingsAPI`) to the target
microservices architecture described in the HLD (see HLD §12, "Geospatial Architecture").

## Scope

This service owns:

- **Current driver GPS location** — Redis GEO/H3 spatial index. **Non-authoritative and
  ephemeral** (HLD ADR-003): if Redis loses this data, nothing is lost that can't be
  reconstructed from the next batch of driver pings. This service holds **no historical or
  financial data** and is not an audit trail.
- **Nearby-driver spatial search** — H3 hexagonal indexing (resolution 7 by default, ~1.22km
  average hex edge) with k-ring expansion, ported from the monolith's `geo` package.
- **GPS noise filtering** — an exponential filter (same family as a Kalman filter, fixed rather
  than optimally-computed gain) that smooths jitter and damps implausible jumps (GPS glitches)
  before a ping ever reaches the index. Fails open: if Redis is briefly unavailable, the raw
  ping is used rather than blocking the hottest path in the system.
- **Maps/routing/geocoding proxy** — place search and reverse geocoding through a `PlaceProvider` (Photon by
  default, Google Places API (New) + Geocoding API as an alternate) and routing through a `RouteProvider` (OSRM by
  default, Google Routes API as an alternate — HLD ADR-004). When Google fails or answers nothing, the request is
  answered by Photon / OSRM (logged at most once a minute, contract 9.1 of docs/RIDE_FLOW_FIXES_2026-11.md), so a
  misconfigured key never empties search or names a point by raw coordinates; the last-resort label is
  "Near lat, lng".

This service explicitly does **NOT** own: driver profile/availability/status, vehicle type,
ride matching/dispatch, pricing/surge calculation, or payment. Those live in the Driver, Ride,
Pricing, and Payment services respectively.

## Nearby-drivers API boundary (read this before integrating)

`GET /location/drivers/nearby` answers "which driver IDs are geographically near this point,
and how far away" — nothing more. It has **no idea** whether a driver is online, currently on a
trip, or what vehicle they drive, because this service stores none of that.

Two ways to use it:

1. **Caller pre-filters.** Pass `candidateDriverIds` (comma-separated) — a set the Driver/
   Dispatch service has already restricted to online + correct-vehicle-type drivers — and this
   endpoint intersects that set with what it finds spatially nearby.
2. **Caller post-filters.** Omit `candidateDriverIds` and get back every driver ID this service
   has an index entry for within `radiusKm`; the caller (Dispatch/Driver service) then filters
   by availability/vehicle type itself.

`vehicleType` is accepted as a query parameter for forward compatibility (so client code doesn't
need to change if this service later gains driver-metadata awareness) but today it is **not**
applied as a filter — that decision was deliberate rather than an oversight.

## Redis key layout

Ported unchanged from the monolith's `booking.service.DriverRedisKeys` naming so both services
could, in principle, point at the same Redis instance during a phased migration:

| Key | Purpose | TTL |
|---|---|---|
| `driver:h3:{cellId}` | Set of driver IDs currently in that H3 cell | 24h |
| `driver:h3cell:{driverId}` | Which cell key currently holds this driver | 24h |
| `driver:locfilter:{driverId}` | Last filtered position anchor for the GPS filter | 30m |
| `driver:loc:{driverId}` | Last-known lat/lng/timestampMs hash (this service's read model) | 24h |

## API

All endpoints are under `/api/v1` (context path) then `/location`:

| Method | Path | Purpose |
|---|---|---|
| POST | `/location/drivers/{driverId}/ping` | Submit a raw GPS ping; runs the noise filter, updates the H3 index, returns whether/how it was smoothed |
| GET | `/location/drivers/{driverId}` | Last-known filtered location of a driver |
| DELETE | `/location/drivers/{driverId}` | Remove a driver from the index (e.g. going offline) |
| GET | `/location/drivers/nearby?lat=&lng=&radiusKm=&vehicleType=&candidateDriverIds=&limit=` | Nearby drivers by spatial search — see boundary note above |
| GET/POST | `/location/geocode` | Place search proxy (Photon) |
| POST | `/location/reverse-geocode` | Reverse geocode proxy (Photon) |
| POST | `/location/route` | Routing proxy (OSRM by default, or Google Directions) — distance/duration/polyline |
| GET | `/actuator/health` | Health check (public, no auth) |

Internal endpoints (`/api/v1/internal/location/**`, service token `X-Rider-Service-Token` only, organization from
`X-Tenant-Id`, not routed by the gateway):

| Method | Path | Caller | Purpose |
|---|---|---|---|
| GET | `/internal/location/drivers/nearby?lat=&lng=` | Dispatch | Nearby drivers for a new offer |
| POST | `/internal/location/route` | Ride | Distance/duration for pricing a ride |
| GET | `/internal/location/drivers/{driverId}/position` | Ride | `{driverId, lat, lng, timestampMs}` of the driver's latest ping in the caller's organization; 404 when none (or another organization's driver). Used for the arrival/completion distance checks and the public trip-tracking page |

Every other endpoint requires a `Bearer` JWT — this service validates tokens minted elsewhere
(same `jwt.secret` property/default as the monolith) but never issues its own.

## Running locally

```bash
docker compose up -d          # starts Redis on localhost:6379
./gradlew bootRun             # starts the service on localhost:9011
```

Health check: `curl http://localhost:9011/api/v1/actuator/health`

## Configuration

See `src/main/resources/application.properties` for the full list. Key environment variables:

| Env var | Default | Purpose |
|---|---|---|
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` | Redis connection |
| `GEO_H3_RESOLUTION` | `7` | H3 cell resolution for the driver index |
| `SURGE_RADIUS_KM` | `2.0` | Default nearby-search radius when the caller doesn't specify one |
| `LOCATION_FILTER_ENABLED` | `true` | Off-switch for the GPS noise filter |
| `LOCATION_FILTER_MAX_SPEED_KMH` | `150` | Implied-speed threshold above which a ping is treated as a likely GPS glitch |
| `MAPS_COUNTRY_FILTER` | `India` | Restrict place-search results to this country |
| `MAP_ROUTE_PROVIDER` | `osrm` (prod profile: `google`) | `osrm` or `google` (Routes API; falls back to OSRM) |
| `MAP_PLACE_PROVIDER` | `photon` (prod profile: `google`) | `photon` or `google` (Places API (New) + Geocoding API; falls back to Photon) |
| `GOOGLE_MAPS_API_KEY` | (empty) | Server key for the google providers: Routes API, Places API (New) and Geocoding API enabled, no Android/iOS app restriction (restrict by server IP instead) |
| `JWT_SECRET` | (dev default, override in prod) | Must match the token issuer's secret |

## Deliberately out of scope

- No Postgres/Mongo/JPA — Redis + outbound HTTP only (ADR-003).
- No Kafka/RabbitMQ event publishing — the monolith publishes a `driver-location` event on
  every ping for downstream analytics; that's an analytics-service concern, not this one's, and
  was left out rather than half-wired.
- No ride/driver-profile/matching/pricing/payment logic of any kind.
- No JWT *issuance* — only validation.
