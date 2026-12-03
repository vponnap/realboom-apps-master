# City-based service areas: driver search radius and area charges

Status: **built, all 4 phases, uncommitted** (decided 2026-11-04, built 2026-11-05; every new behaviour off by default). Section 7 is the binding implementation contract;
where it differs from sections 3-6, section 7 wins.

Goal: an admin can set, per city (Hyderabad, Guntur, a small town...), how far the platform looks for a driver,
where booking is allowed at all, and which charges apply in that city and in special areas inside it
(airport, railway station, outside city limits). Values are changed from the admin screens, without a deploy.

---

## 1. What exists today (checked in the code)

| Piece | Where | State |
|---|---|---|
| Driver search radius | `Rider_DispatchService` `DispatchConstants.SEARCH_RADII_KM = {5.0, 10.0, 20.0}`, used in `DispatchService` (radius steps 5 → 10 → 20 km) | **Hardcoded, the same for every city and every vehicle type.** A request may pin one radius (`radiusKm`), but `RideCreatedEvent.radiusKm` is always null from Ride service. |
| Radius setting in Config | `config-definitions.json`: `dispatch.searchRadiiKm` (JSON, default `[5.0, 10.0, 20.0]`, **city-overridable**) | Defined, **not read by anyone** ("constant in code"). Listed as still to do in `docs/REMAINING_GAPS_PRIORITIZED.md` P1-2. |
| Old admin radius | `platform.rideSearchRadiusKm` (5 km, owner `rider-admin`) | Leftover from the old Admin Settings screen; **not read by any service.** Should be retired. |
| Other dispatch tunables | `DispatchSettings` reads batch size, offer TTL, rounds, deadline... from Config | Read **without a city** (`configClient.getInt(key, fallback)`), so a city override would be ignored even though the keys are city-overridable. Live config is off by default (`CONFIG_LIVE_ENABLED=false`). |
| Per-city settings engine | `Rider_ConfigService`: `ScopeType {GLOBAL, CITY}`, `SettingResolver` (organization city row → organization global → shared city → shared global → default), maker-checker for HIGH risk, history, rollback. `ConfigClient.getX(key, city, fallback)` exists. | **Ready to use.** This is the right home for per-city numbers. |
| City master | `Rider_ConfigService` `config_city` (code, name, timezone, active, tenant_id); AdminWeb `config-settings/cities` screen; privileges `CONFIG_CITY_*` | A city has **no geography**: no centre point, no boundary, no tier. So nothing can tell which city a pickup point is in. |
| City on a ride | `Rider_RideService` ride / `RideCreatedEvent` | **No city.** Dispatch and Pricing cannot pick city values. |
| City on a driver | `Rider_DispatchService` `DriverEntity.city` (free text) | Stored, not used in matching. |
| Fare rate card | `Rider_PricingService` `fare_configs` + `fare_config_vehicle_rates` (base fare, per km, per minute, minimum, night %, waiting per min) | **One active rate card per organization.** No city. |
| Geo zones | `Rider_PricingService` `geo_zones` (polygon, `city`, base-fare override, per-km override); AdminWeb Fare Engine → Geo-Zones tab with a map; privileges `PRICING_GEO_ZONE_*` | Admin can draw zones, but **`FareCalculationService` never applies them.** |
| Night window | `PricingConstants.NIGHT_START/END`; Config keys `pricing.nightStart/End` (city-overridable) | Constant in code, the Config keys are not read. |
| Surge | `SurgeSettingsEmbeddable` on the rate card; AdminAPI `/admin/surge/zones/{zoneId}/override` | Pricing surge is per rate card only; AdminAPI zone overrides are **not read by Pricing.** |
| Cancellation fee | `ride.cancellation.driverArrivingFee` (city-overridable) | Read by Ride service, but without a city. |
| Franchise places | `Rider_FranchiseService` `location` table (STATE, DISTRICT, CITY, TOWN, ...) | A second list of cities, for franchise plans. No geography either. |

**Conclusion:** the feature is not there. The building blocks are (Config city overrides, city master, a geo-zone
map in the admin console, a radius setting key), but three links are missing:

1. A city has no boundary, so a pickup point cannot be mapped to a city.
2. A ride does not carry a city, so Dispatch and Pricing cannot use city values.
3. Dispatch and Pricing read their values without a city (or from constants), and Pricing has no per-city rate card and ignores zones.

---

## 2. How other ride apps do it (public, general patterns)

These are patterns that ride-hailing platforms (Uber, Ola, Rapido, inDrive, Bolt, Grab) describe publicly or that
show in their apps. Exact values are not public and differ by city; treat the numbers below as our starting points.

| Pattern | What it means | Take for us |
|---|---|---|
| **City / operating area** | Every booking belongs to a city (Uber "city/territory", Ola city rate cards). The city has a boundary; outside it the app says "not available in your area". | Add a boundary to `config_city`; resolve the pickup point to a city at booking time. |
| **Serviceable area check before booking** | Pickup must be inside an active area; drop may be outside (outstation / "beyond city limits") with an extra charge, or refused. | `ride.serviceability.enforce`, `ride.dropOutsideArea` (ALLOW / ALLOW_WITH_FEE / BLOCK). |
| **Dispatch radius grows in steps, smaller in dense cities** | Dense metros start small (drivers are close, long pickups waste time); small towns start larger. Many apps really use pickup ETA rather than straight distance, with a distance cap. | Per-city radius steps + a hard max pickup distance; ETA-based matching is a later phase. |
| **Radius per vehicle type** | Bikes/autos search a smaller area than cabs; premium/SUV a larger one (fewer vehicles). | Optional per-vehicle-type radius steps per city. |
| **City rate card** | Base fare, per km, per minute, minimum fare, night charge, waiting charge differ per city and vehicle type (Ola/Uber publish city-wise rate cards). | Rate card per city, falling back to the organization default. |
| **Zones inside a city** | Airport, railway station, bus stand, malls: pickup/drop surcharge (airport entry/parking fee), sometimes a fixed fare or a queue. Restricted zones: no pickups. | Make the existing geo zones work: zone type, pickup/drop fees, overrides, no-pickup flag. |
| **Long-pickup fee** | When the nearest driver is far (e.g. more than a few km), the rider pays a small per-km pickup fee so drivers accept (Uber "long pickup fee", common in small towns). | Optional per-city long-pickup fee above a free pickup distance. |
| **Surge by area** | Surge is computed per small cell/zone (Uber uses H3 hexagons), not per city. | Location service already uses H3 and `geo.surgeRadiusKm`; zone-level surge comes after per-city fares. |
| **Outstation / beyond city limits** | Trips leaving the city get a return-distance charge or switch to an outstation product. | `pricing.outsideArea.perKmFee` on the distance outside the boundary (phase 3). |

---

## 3. Proposed design

### 3.1 City = service area (owner: Rider_ConfigService)

`config_city` is already the city master that Config's per-city settings are keyed on, so the boundary goes there.
One owner per fact: no second city table in Dispatch, Ride or Pricing.

New columns (Flyway migration in Rider_ConfigService, `V11__city_service_area.sql`):

| Column | Type | Meaning |
|---|---|---|
| `tier` | varchar(20) | `METRO`, `TIER_2`, `TIER_3`, `TOWN` (enum). Used only for default suggestions in the admin screen; behaviour comes from settings, never from the tier directly. |
| `center_lat`, `center_lng` | numeric(9,6) | Map centre; also the fallback area when no polygon is drawn. |
| `service_radius_km` | numeric(6,2) | Fallback area: circle around the centre, used when `boundary` is empty. |
| `boundary` | text (JSON `[[lat,lng],...]`) | Service area polygon drawn on the map (same format as `geo_zones.polygon_coordinates`). |
| `service_status` | varchar(20) | `LIVE`, `PAUSED` (temporarily no bookings), `COMING_SOON`. Separate from `active` (row exists). |
| `location_id` | varchar(64), nullable | Optional link to Rider_FranchiseService `location` (CITY/TOWN) so franchise plans and operating cities can be matched. |

Rules: polygons of two LIVE cities of the same organization must not overlap (checked on save); a point inside no
city is "not serviceable".

**Resolving a point to a city.** Add to the shared `config-client` library a `CityLocator`: it caches the city
list with boundaries (refreshed like settings) and answers `cityAt(lat, lng)` locally (point-in-polygon, else
circle). No remote call per booking. Config serves the list through a new internal endpoint
`GET /internal/cities/service-areas` (service token, tenant from the caller's token).

> Decision needed: the franchise `location` table is a second list of cities. This proposal keeps
> `config_city` as the operating city (where we run rides, with a boundary) and the franchise `location` as
> administrative geography, linked by `location_id`. If you prefer one master, it must be decided before building.

### 3.2 City travels with the ride

- `Rider_RideService`: on booking (and on scheduled ride creation), resolve `cityCode` from the pickup point with
  `CityLocator`, store it on the ride (`city_code` column, Flyway), and refuse the booking with a translated
  "Not available in this area yet" error when `ride.serviceability.enforce=true` and the point is in no LIVE city.
- Add `cityCode` to `RideCreatedEvent` (and the Dispatch copy of the record). Old events without it fall back to
  the global value: no breaking change.
- `Rider_DispatchService`: store `city_code` on `dispatch_search` (Flyway `V9__dispatch_search_city.sql`).
- `Rider_PricingService`: fare estimate resolves the city from the pickup point itself (the estimate happens
  before a ride exists). The quote carries the city so `quote verify` uses the same one.

### 3.3 Radius settings (owner: Rider_DispatchService, values in Config)

All keys city-overridable, so an admin sets a global default and overrides only the cities that differ.

| Key | Type | Default | Meaning |
|---|---|---|---|
| `dispatch.searchRadiiKm` *(exists)* | JSON array | `[5, 10, 20]` | Radius steps tried in order. Start using it. |
| `dispatch.searchRadiiKmByVehicleType` *(new)* | JSON object | `{}` | Optional per vehicle type, e.g. `{"BIKE":[2,4,6],"SUV":[5,10,15]}`. Missing type → `searchRadiiKm`. |
| `dispatch.maxPickupDistanceKm` *(new)* | DECIMAL | `20` | Hard cap: no step may exceed it. |
| `dispatch.restrictToCityDrivers` *(new)* | BOOLEAN | `false` | Offer only to drivers whose city matches the ride's city (needs `DriverEntity.city` to hold the city code). |
| `geo.nearbyDisplayRadiusKm` *(new, Location)* | DECIMAL | `3` | Radius for "cars near you" on the customer home map. |
| `platform.rideSearchRadiusKm` *(exists)* | — | — | **Retire** (deactivate in the catalogue); replaced by the keys above. |

Validation in the catalogue: steps ascending, each between 0.5 and 50 km, at most 6 steps, last step ≤
`maxPickupDistanceKm`. Risk: **HIGH** (a wrong value stops rides in a city), so changes go through maker-checker.

Code change: `DispatchSettings.searchRadiiKm(cityCode, vehicleType)` replaces `DispatchConstants.SEARCH_RADII_KM`
(the constant stays only as the last-resort fallback when Config is down). All existing `DispatchSettings`
getters get a `cityCode` parameter, so the city overrides already allowed by the catalogue start to work.

Starting values to discuss (tune later from "time to driver found" and "pickup ETA" data):

| City | Tier | Radius steps (km) | Max pickup (km) |
|---|---|---|---|
| Hyderabad | METRO | 2 → 4 → 6 | 8 |
| Vijayawada | TIER_2 | 3 → 5 → 8 | 10 |
| Guntur | TIER_2 | 3 → 6 → 10 | 12 |
| Small town (e.g. Tenali, Narasaraopet) | TOWN | 5 → 10 → 15 | 15 |

The admin screen pre-fills these from the tier when a city is created; the admin can change them.

### 3.4 Charges by city and area (owner: Rider_PricingService)

**a) Rate card per city.** Add nullable `city_code` to `fare_configs` (Flyway `V6__fare_config_city.sql`).
Lookup: active card for (organization, city) → active card for (organization, no city) → code fallback.
One active card per (organization, city). `FareConfigCache` keys on organization + city.

**b) City-level settings now in code** (start reading them with the city):
`pricing.nightStart`, `pricing.nightEnd` (exist), `ride.cancellation.driverArrivingFee` (exists, Ride service).

**c) Make geo zones work.** Extend `geo_zones` with:

| Column | Meaning |
|---|---|
| `zone_type` | `AIRPORT`, `RAILWAY_STATION`, `BUS_STAND`, `MALL`, `HIGH_DEMAND`, `RESTRICTED`, `OTHER` |
| `pickup_fee`, `drop_fee` | Fixed amounts (BigDecimal) added when pickup / drop is inside the zone (airport entry, parking) |
| `base_fare_override`, `per_km_override` *(exist)* | Replace the city rate for trips starting in the zone |
| `vehicle_types` | Optional list the zone applies to (empty = all) |
| `pickup_allowed` | `false` = no pickups (restricted area); booking refused with a translated message |
| `priority` | Which zone wins when zones overlap (highest first) |

`FareCalculationService` gets a zone step: find the pickup zone and drop zone (point-in-polygon, zones of the
ride's city only, cached), apply overrides, then add fees. The fare breakdown returns each fee as its own line
(`zonePickupFee`, `zoneDropFee`, `longPickupFee`, `outsideAreaFee`) so the app and the invoice can show it.

**d) Long-pickup fee (optional, per city):** `pricing.longPickup.freeKm` (default 0 = off),
`pricing.longPickup.perKmFee`, `pricing.longPickup.maxFee`. The estimate cannot know the driver's distance, so
the estimate shows "may include a pickup fee of up to ₹X" and the exact amount is fixed when a driver accepts.
**Decision needed:** whether this fee is allowed at all, and how it interacts with fare verification in Payment
(`payment.fareVerification.*`): the final fare must stay re-computable from the quote.

**e) Drop outside the service area (phase 3):** `ride.dropOutsideArea` = `ALLOW` / `ALLOW_WITH_FEE` / `BLOCK`;
`pricing.outsideArea.perKmFee` on the part of the route outside the boundary.

**f) Surge (later):** surge stays per rate card for now (now per city because the card is). Zone surge and wiring
AdminAPI's `/admin/surge/zones/{zoneId}/override` into Pricing is a separate item; today those overrides do nothing.

Money rules: BigDecimal everywhere, fee fields HIGH risk in Config, every rate-card change audited with before/after.

### 3.5 Admin screens (Rider_AdminWeb)

1. **Cities** (`config-settings/cities`, exists): add tier, status, centre, service radius, and a map to draw the
   boundary (reuse the Fare Engine geo-zone map component; move it to `rou-shared-lib` if both screens need it).
   New tab **Dispatch & radius** per city: radius steps, per-vehicle steps, max pickup distance, showing where each
   value comes from (City / Global / Default, which `SettingResolver` already returns) and a "use global" reset
   (`CONFIG_SETTING_OVERRIDE_DELETE`).
2. **Fare Engine** (exists): city selector on the rate card tab (organization default + one card per city);
   Geo-Zones tab gets zone type, pickup/drop fee, vehicle types, pickup allowed, priority.
3. **Serviceability check** tool (small): click a point on the map → city, zone, effective radius steps and the
   rate card that would apply. Mainly for support and QA.

Every new text in the 7 language files under `adminConfig.cities.*` / `adminFareEngine.*`; enum codes (tier,
zone type, status) shown through key maps in `*.constants.ts`. AI translations need a native-speaker review.
New screen keys (e.g. `config.serviceability`) report screen views to audit and get a line in
`realboom-qa/qa-ui/src/test/resources/data/screens-adminweb.csv`.

### 3.6 Customer and driver apps (Flutter)

- Customer app: on the home screen, call a serviceability endpoint for the current point; show "Not available
  here yet" (translated) instead of letting the user try to book. Show zone fees as separate lines in the fare
  breakdown.
- Driver app: no change in phase 1. Later: show the operating-area boundary and airport queue zones.

### 3.7 Privileges (to confirm before adding)

Existing ones cover most of it: `CONFIG_CITY_*` (city boundary edits go through `CONFIG_CITY_UPDATE`),
`CONFIG_SETTING_*` (radius values), `PRICING_FARE_CONFIG_*`, `PRICING_GEO_ZONE_*`. Possibly new (next free id is
above 1125; names to confirm):

| Name | Operation | Endpoint |
|---|---|---|
| `CONFIG_CITY_SERVICEABILITY_READ` | READ | `GET /api/v1/config/cities/serviceability?lat=&lng=` (admin check tool) |
| `RIDE_SERVICEABILITY_READ` | READ | `GET /api/v1/rides/serviceability?lat=&lng=` (customer app; could instead be authenticated-only, outside the catalogue) |

The internal `/internal/cities/service-areas` endpoint uses the service token and is not in the catalogue. New
privileges go to SUPER_ADMIN only; ops/pricing roles must be granted them.

### 3.8 Organizations

Cities, boundaries, rate cards and zones are per organization (`tenant_id`, filtered in every query); shared
cities (no organization) stay possible as in `config_city` today. Tests prove organization A's boundaries, rate
cards and zones are invisible to organization B, and that resolving a point uses only the caller's organization.

---

## 4. Flow after the change

```
Customer opens app ── GET serviceability(lat,lng) ──► Ride svc ── CityLocator ──► HYD / not serviceable
Fare estimate ──► Pricing: city = CityLocator(pickup)
                   rate card(org, HYD) → zones(pickup, drop) → night window(HYD) → surge → fees → quote{city}
Book ride ──► Ride svc: city_code = HYD (refuse if not serviceable / restricted zone)
          ──► RideCreatedEvent{..., cityCode: HYD}
Dispatch ──► radii = searchRadiiKm(HYD, vehicleType) capped by maxPickupDistanceKm(HYD)
         ──► Location nearby(lat, lng, 2 km) → 4 km → 6 km ... until a driver accepts
```

---

## 5. Delivery phases

| Phase | Scope | Services |
|---|---|---|
| **1. Per-city radius** | Read `dispatch.searchRadiiKm` with city; city on ride + event + dispatch search; boundary/centre on `config_city`; `CityLocator`; Cities screen map + Dispatch & radius tab; retire `platform.rideSearchRadiusKm`. | Config, config-client, Ride, Dispatch, AdminWeb |
| **2. Per-city fares + zones** | `city_code` on rate cards; zone fields and zone step in fare calculation; night window per city; fee lines in breakdown and customer app. | Pricing, AdminWeb, CustomerApp |
| **3. Serviceability + outside area** | Booking refusal outside LIVE areas, restricted zones, drop-outside rules and fee, check tool, customer "not available" screen. | Ride, Pricing, AdminWeb, CustomerApp |
| **4. Smarter matching (later)** | Per-vehicle radii, long-pickup fee, ETA-based radius, zone surge, AdminAPI surge overrides wired into Pricing, airport queues. | Dispatch, Pricing, Location |

Each phase ships with: Flyway migrations, unit + slice tests (tenant isolation, Config down → fallback to the
constant, invalid JSON → fallback with a warning, point on a boundary, overlapping zones), coverage ≥ 90 % on new
code, i18n in 7 languages, audit screen keys, QA screen rows, and `privilege.json` entries in both copies (`cmp`).

Before switching on in production: set the Config values per city to what runs today (`[5,10,20]` globally) so
enabling live config changes nothing, then change city by city.

---

## 6. Open decisions for the product owner

1. One city master (Config `config_city`) linked to franchise `location`, or merge them? (Proposal: link.)
2. Boundary as a drawn polygon, or centre + radius only for the first version? (Proposal: both; polygon wins.)
3. Starting radius steps and max pickup distance for each launch city (table in 3.3 is a suggestion).
4. Drop outside the city: allow, allow with fee, or block? Per city?
5. Long-pickup fee: allowed? Shown how in the estimate?
6. Airport/station fees: fixed amounts per zone, and do they go to the driver, the platform or a third party
   (affects Wallet postings and driver earnings)?
7. Should dispatch only offer rides to drivers registered in the same city?
8. Which roles get the new privileges (ops: cities and radius; pricing team: rate cards and zones)?

---

## 7. Implementation contract (binding)

Decisions taken for the build (2026-11-04): all 4 phases; open questions of section 6 answered with the proposals,
and **every new behaviour is off by default** (enforce/fee/queue switches default to off or 0), so deploying changes
nothing until an admin switches it on per city. `config_city` stays the operating-city master, linked to the
franchise `location` by `location_id`. Airport/station fees are charged to the rider as part of the fare (no
separate Wallet posting in this build).

### 7.1 Config service (`Rider_ConfigService`)

Migration `V11__city_service_area.sql` on `config_city`:
`tier varchar(20) null` (`METRO`,`TIER_2`,`TIER_3`,`TOWN`), `center_lat numeric(9,6) null`, `center_lng numeric(9,6) null`,
`service_radius_km numeric(6,2) null`, `boundary text null` (JSON `[[lat,lng],...]`), `service_status varchar(20) not null
default 'LIVE'` (`LIVE`,`PAUSED`,`COMING_SOON`), `location_id varchar(64) null`.

Validation on create/update (`CreateCityRequest`/`UpdateCityRequest`, all new fields optional): lat in [-90,90], lng in
[-180,180]; centre lat and lng given together; radius 0.5..200 km; boundary 3..500 points; a LIVE city with a boundary
or centre+radius must not overlap another LIVE city of the same organization (circle compared as a 32-point polygon).
Errors use the existing city error codes/envelope.

Endpoints:
- `GET /api/v1/config/internal/cities/service-areas` (service token; organization from `X-Tenant-Id`): active cities
  visible to that organization (own + shared) that have a centre+radius or a boundary. `responseObject`: list of
  `{code, name, tier, timezone, serviceStatus, centerLat, centerLng, serviceRadiusKm, boundary:[[lat,lng]], tenantId}`.
- `GET /api/v1/config/serviceability?lat=&lng=` (privilege `CONFIG_SERVICEABILITY_READ`, id 1130): `{serviceable,
  cityCode, cityName, tier, serviceStatus, timezone, settings: {key: {value, source}}}`, where settings are the
  effective values (CITY/GLOBAL/DEFAULT from `SettingResolver`) of every key in 7.3 plus `dispatch.searchRadiiKm`,
  `pricing.nightStart`, `pricing.nightEnd`, `ride.cancellation.driverArrivingFee`.
- City list/detail responses (`CityView`) carry the new fields.

### 7.2 Shared library (`Rider_ResilientClient/config-client`)

- `ConfigClient`: the organization is part of the cache key (`key|city|tenant`); new overloads
  `getInt/getLong/getDecimal/getBoolean/getDuration/getString(key, city, tenantId, fallback)` send `X-Tenant-Id`
  explicitly; the existing overloads use the MDC tenant (`TenantIdPropagation.MDC_KEY`). Change-feed invalidation
  removes the key for every organization.
- `GeoPoint(double lat, double lng)` record; `GeoMath` (final, static): `haversineKm`, `pointInPolygon`,
  `distanceToPolygonKm` (0 when inside), `circleAsPolygon(center, radiusKm, points)`.
- `ServiceArea` record: `code, name, tier, timezone, serviceStatus, center (GeoPoint, nullable), serviceRadiusKm
  (Double), boundary (List<GeoPoint>), tenantId`; `contains(lat,lng)` (boundary when present, else circle);
  `distanceOutsideKm(lat,lng)`; `isLive()`.
- `CityLookup` record: `Status status` (`FOUND`, `OUTSIDE`, `UNKNOWN`), `ServiceArea area` (null unless FOUND).
  `UNKNOWN` = Config unreachable and nothing cached: callers must **not** refuse bookings on UNKNOWN.
- `CityLocator(WebClient, ResilientCaller, ConfigClientOptions, Clock)`: `CityLookup locate(double lat, double lng,
  String tenantId)`, `Optional<ServiceArea> byCode(String code, String tenantId)`, `List<ServiceArea> areas(String
  tenantId)`. Per-organization cache refreshed after `pollInterval`, last known list served for `staleTtl` during an
  outage. Own-organization cities win over shared ones when both contain the point. Never throws.

### 7.3 New and changed settings (`config-definitions.json`)

All `cityOverridable: true`. `dispatch.searchRadiiKm` becomes HIGH risk (consumer: rider-dispatch, read live).
`platform.rideSearchRadiusKm` becomes `active: false`. `pricing.nightStart/End` become read live.

| Key | Type | Default | Risk | Owner |
|---|---|---|---|---|
| `dispatch.searchRadiiKmByVehicleType` | JSON | `{}` | HIGH | rider-dispatch |
| `dispatch.maxPickupDistanceKm` | DECIMAL | `20` | HIGH | rider-dispatch |
| `dispatch.restrictToCityDrivers` | BOOLEAN | `false` | HIGH | rider-dispatch |
| `dispatch.maxPickupEtaMinutes` | INT | `0` (off) | HIGH | rider-dispatch |
| `dispatch.avgPickupSpeedKmph` | DECIMAL | `20` | LOW | rider-dispatch |
| `dispatch.airportQueue.enabled` | BOOLEAN | `false` | HIGH | rider-dispatch |
| `geo.nearbyDisplayRadiusKm` | DECIMAL | `3` | LOW | rider-location |
| `ride.serviceability.enforce` | BOOLEAN | `false` | HIGH | rider-ride |
| `ride.dropOutsideArea` | ENUM `ALLOW,ALLOW_WITH_FEE,BLOCK` | `ALLOW` | HIGH | rider-ride |
| `pricing.zones.enabled` | BOOLEAN | `false` | HIGH | rider-pricing |
| `pricing.outsideArea.perKmFee` | DECIMAL | `0` | HIGH | rider-pricing |
| `pricing.longPickup.freeKm` | DECIMAL | `0` (off) | HIGH | rider-pricing |
| `pricing.longPickup.perKmFee` | DECIMAL | `0` | HIGH | rider-pricing |
| `pricing.longPickup.maxFee` | DECIMAL | `0` (no cap) | HIGH | rider-pricing |

Config validates the radius JSON on set: `searchRadiiKm` = ascending array of 1..6 numbers in [0.5, 50];
`searchRadiiKmByVehicleType` = object whose keys are vehicle types and values such arrays.

### 7.4 Ride service (`Rider_RideService`)

- Migration: `ride_requests.city_code varchar(20) null`, `long_pickup_fee numeric(12,2) null`, index on
  `(tenant_id, city_code)`.
- Create (instant and scheduled): `CityLocator.locate(pickup, tenant)`. Pickup city = FOUND city code (else null).
  Refusals, only when `ride.serviceability.enforce` is true (for the pickup city, or the organization/global value
  when OUTSIDE): OUTSIDE or city not LIVE → `RIDE_NOT_SERVICEABLE`; drop outside the pickup city and
  `ride.dropOutsideArea=BLOCK` → `RIDE_DROP_OUTSIDE_AREA`; Pricing estimate says `pickupAllowed=false` →
  `RIDE_PICKUP_RESTRICTED`. UNKNOWN never refuses. HTTP 422 with these codes in the standard error envelope.
- `PricingEstimateRequest` gains `cityCode`; `PricingEstimateResponse` reads the new fields of 7.6.
- `RideCreatedEvent` gains `cityCode` (last component).
- `AssignDriverRequest(driverId, Double pickupDistanceKm)` (second field optional). On a first assignment with a
  distance, Ride calls Pricing `POST /api/v1/internal/pricing/long-pickup-fee`; a fee > 0 is stored in
  `long_pickup_fee` and added to `estimatedFare` once (re-assign of the same driver never adds it twice; a new driver
  after a decline replaces the old fee). Pricing down → no fee, logged. Payment needs no change (it checks against
  Ride's fare).
- `RideSettings` getters take the ride's city. `RideResponse` exposes `cityCode`, `longPickupFee`.

### 7.5 Dispatch service (`Rider_DispatchService`)

- Migration `V9__dispatch_search_city.sql`: `dispatch_search.city_code varchar(20) null`.
- `SearchDispatchRequest.cityCode`; `RideCreatedEventConsumer` reads `cityCode`; when absent, resolve with
  `CityLocator` from the pickup point.
- `DispatchSettings` getters take `(cityCode, tenantId)`. Radius steps: requested radius → by-vehicle-type entry →
  `searchRadiiKm` → `DispatchConstants.SEARCH_RADII_KM` (only when the value is missing/invalid, with a warning naming
  the key); every step capped at `maxPickupDistanceKm`.
- `restrictToCityDrivers`: only drivers whose `city` equals the ride's city code (case-insensitive; drivers without
  a city are skipped while it is on). `maxPickupEtaMinutes > 0`: skip candidates with
  `distanceKm / avgPickupSpeedKmph * 60 > maxPickupEtaMinutes`.
- Airport queue (`dispatch.airportQueue.enabled`): zones from Pricing `GET /api/v1/internal/pricing/geo-zones?cityCode=`
  (cached 60 s, `ResilientCaller`, outage = no queue ordering). Pickup inside a zone with `queueEnabled`: candidates
  inside that zone come first, oldest "available since" first; the rest keep the normal ranking.
- Assign call sends `{driverId, pickupDistanceKm}` (the accepted candidate's distance).

### 7.6 Pricing service (`Rider_PricingService`)

- `fare_configs.city_code varchar(20) null` (null = organization default); one active card per (organization, city);
  lookup city card → default card → code fallback; cache keyed by organization + city. Request/response and the
  internal admin fare-config API carry `cityCode`; list can filter by `cityCode`.
- `geo_zones` new columns: `zone_type varchar(30) not null default 'OTHER'` (`AIRPORT`,`RAILWAY_STATION`,`BUS_STAND`,
  `MALL`,`HIGH_DEMAND`,`RESTRICTED`,`OTHER`), `pickup_fee numeric(12,2) not null default 0`, `drop_fee numeric(12,2)
  not null default 0`, `vehicle_types text null` (comma list, empty = all), `pickup_allowed boolean not null default
  true`, `priority integer not null default 0`, `queue_enabled boolean not null default false`,
  `surge_multiplier numeric(6,2) null`, `surge_expires_at timestamp null`, `surge_set_by varchar(64) null`; index on
  `(tenant_id, city, active)`.
- `FareEstimateRequest.cityCode` (optional; else `CityLocator`). Estimate order: city rate card → pickup-zone
  base/per-km override → distance/time/waiting → night charge (city window in the city's timezone) → surge =
  max(rate-card surge, active pickup-zone surge override) → + zone pickup fee + zone drop fee + outside-area fee
  (`ride.dropOutsideArea=ALLOW_WITH_FEE`: `perKmFee x drop's distance outside the pickup city`) → minimum fare → promo.
  Zones apply only when `pricing.zones.enabled`; fees are not surged.
- `FareEstimateResponse` adds: `cityCode`, `serviceable` (Boolean, null = unknown), `pickupAllowed`, `dropInsideArea`,
  `pickupZoneId`, `pickupZoneName`, `pickupZoneType`, `dropZoneId`, `dropZoneName`, `dropZoneType`, `zonePickupFee`,
  `zoneDropFee`, `outsideAreaKm`, `outsideAreaFee`, `longPickupFeeMax` (null when off), `fareConfigCityCode`. The quote
  token covers city and fees, so verify returns the same total.
- `POST /api/v1/internal/pricing/long-pickup-fee` `{cityCode, vehicleType, pickupDistanceKm}` → `{fee, freeKm,
  perKmFee, maxFee}`; `fee = min(max(0, d - freeKm) x perKmFee, maxFee when > 0)`; `freeKm = 0` → fee 0.
- `GET /api/v1/internal/pricing/geo-zones?cityCode=` (active zones of the caller's organization, all fields).
- Zone surge (owner Pricing): `PUT /api/v1/internal/pricing/geo-zones/{id}/surge-override` `{multiplier, expiresAt,
  setBy}`, `DELETE` same path, `GET /api/v1/internal/pricing/geo-zones/surge-overrides`. Rider_AdminAPI's
  `/api/v1/admin/surge/zones/**` stores overrides through these instead of its own store (history stays in AdminAPI).
- Public geo-zone CRUD (`/api/v1/pricing/geo-zones`) accepts and returns the new zone fields.

### 7.7 Location service

`GET /api/v1/location/drivers/nearby`: when `radiusKm` is missing, use `geo.nearbyDisplayRadiusKm` for the city at
the point (via `CityLocator`).

### 7.8 Web and apps

- Rider_AdminWeb: Cities screen (new fields, boundary/centre map, "Dispatch & radius" tab editing city overrides of
  7.3 through the existing config-settings API, showing source and reset); Fare Engine (city selector on rate cards,
  new zone fields, zone surge); new **Serviceability check** screen (screen key `config.serviceability`, permission
  `view_serviceability` → `CONFIG_SERVICEABILITY_READ`), map click → 7.1 serviceability + Pricing estimate. 7
  languages, privilege directives, audit screen keys, QA screen rows, specs.
- Rider_CustomerApp: reads the new estimate fields; shows "not available here" / "pickup not allowed here" / "drop
  outside service area" from the estimate and from the 422 codes; fee lines in the fare breakdown; long-pickup notice
  ("may include a pickup fee of up to ₹X"); translated.
- Driver app: no change in this build.
