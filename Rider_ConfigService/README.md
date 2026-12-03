# Rider_ConfigService

Centralised, admin-managed business settings for the Rider platform: change a value without a code change or
deploy. Settings are the same for every city by default with per-city overrides; HIGH risk changes (money,
security) need maker-checker approval through Rider_WorkflowService; every change is versioned, audited and can be
rolled back. Also serves banners, FAQs and app-version policy to the mobile apps. Secrets and infrastructure
settings are never managed here. Full documentation: `docs/CONFIG_SERVICE.md`.

Structure and conventions follow `Rider_TrainService` / `Rider_UAM`.

## Layout

```
com.railcab.config
├── ConfigServiceApplication
├── common/        envelope (CommonRequestObject/Response), CommonRequestMapper, ConfigException, GlobalExceptionHandler, PageResult
├── config/        properties, CorrelationIdFilter, Cors, Jackson, Clock, WebClient (Eureka), MakerCheckerStartupGuard
├── security/      JwtService, JwtAuthenticationFilter (admin chain), ServiceAuthenticationFilter (internal chain), SecurityConfig
├── lock/          SchedulerLock + JdbcSchedulerLock
├── definition/    config_definition entity + port + JPA adapter
├── catalog/       config-definitions.json loader/parser and first-run seeder
├── setting/       values, history, version counter; resolver, change service, queries, scheduled activation, admin controller
├── changerequest/ Workflow gateway (port + WebClient adapter), CanonicalJson, approval-apply service
├── city/  outbox/  content/{banner,faq,appversion}/  publicapi/  internal/  metrics/
```

Each store feature has a repository PORT (no Spring Data types), entities in `persistence/` (or beside the port) and
a JPA adapter `*JpaAdapter` guarded by `railcab.config.persistence.type=postgres`. MongoDB adapters are NOT
implemented yet (a later phase); the Mongo dependencies and the property switch are already in place.

## Profiles and running

```
SPRING_PROFILES_ACTIVE=dev,postgres ./gradlew bootRun     # default until the Mongo adapters exist
./gradlew test
```

Port `9022`, base path `/api/v1/config`, actuator `/api/v1/config/actuator`, Eureka id `RIDER-CONFIGSERVICE`.

## Environment variables

| Variable | Meaning |
|---|---|
| `JWT_SECRET` | Same secret as Rider_UAM and Workflow (validates admin tokens and the SERVICE token Workflow sends) |
| `RIDER_INTERNAL_SERVICE_TOKEN` | Shared `X-Rider-Service-Token` for service calls (dev default `local-rider-service-token`) |
| `CONFIG_CALLBACK_BASE_URL` | Base URL of THIS service as Workflow reaches it (apply callback = base + `/api/v1/config/internal/changes/apply`) |
| `WORKFLOW_BASE_URL`, `WORKFLOW_DISCOVERY_URL`, `WORKFLOW_TIMEOUT_MS` | Workflow address (empty base = Eureka `Rider-WorkflowService`), timeout (3000) |
| `CONFIG_MAKER_CHECKER_ENABLED` | default true; false only allowed with local/dev/test profiles |
| `CONFIG_SEED_DEFAULTS_ON_STARTUP` | default true |
| `CONFIG_POSTGRES_URL`, `CONFIG_POSTGRES_USERNAME`, `CONFIG_POSTGRES_PASSWORD`, `CONFIG_MONGODB_URI` | database |
| `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD`, `CONFIG_EVENT_CHANNEL` | Redis connection (the `rider:config:changed` pub/sub channel is no longer published: nothing subscribed) |
| `CONFIG_OUTBOX_RELAY_ENABLED`, `CONFIG_OUTBOX_RELAY_INTERVAL_MS`, `CONFIG_OUTBOX_BATCH_SIZE`, `CONFIG_ACTIVATION_ENABLED`, `CONFIG_ACTIVATION_INTERVAL_MS` | jobs |
| `CONFIG_PUBLIC_CACHE_SECONDS` (60), `CONFIG_CATALOG_LOCATION`, `CORS_ALLOWED_ORIGINS`, `CONFIG_PORT`, `EUREKA_*`, `SWAGGER_ENABLED` | misc |
| `SUPPORT_PHONE`, `SUPPORT_WHATSAPP`, `SUPPORT_EMAIL` | Deployment defaults of the support contacts (`railcab.config.support.default-phone` / `default-whatsapp` / `default-email`, empty by default). `GET /api/v1/config/public/support-contacts` uses each only when the matching `support.phone` / `support.whatsapp` / `support.email` setting resolves empty, so an admin value wins field by field. Phone/WhatsApp in E.164 (`+919876543210`), email a single address; an invalid value is ignored with a startup warning (the service still starts, that button stays hidden). Jenkins passes them as job parameters (empty by default: ops fills in the real helpline). |

No role checks exist in this service; authorization is privilege-based at the API gateway.

`railcab.time.legacy-zone` (env `RAILCAB_TIME_LEGACY_ZONE`, IANA id, default `UTC`): the zone in which this service wrote its zone-less timestamps; informational for now, a startup log line and the gauge `railcab.time.legacy_zone.mismatch` warn when the JVM zone's offset differs (see docs/TIMEZONE_BACKEND_PLAN.md, Stage A.1).

## Cities and service areas

A city (`config_city`, V11) can carry a service area: a drawn `boundary` polygon (`[[lat,lng],...]`, 3 to 500
points) or, as a fallback, a circle of `serviceRadiusKm` (0.5 to 200) around `centerLat`/`centerLng`, plus `tier`
(`METRO`, `TIER_2`, `TIER_3`, `TOWN`), `serviceStatus` (`LIVE` default, `PAUSED`, `COMING_SOON`) and an optional
`locationId` (Rider_FranchiseService location). LIVE, active areas of one owner (an organization, or the shared set)
must not overlap (409); a circle is compared as a 32-point polygon, and cities that only share a border do not
overlap. Design: `docs/CITY_SERVICE_AREA_RADIUS_AND_FARES.md` (section 7.1).

| Endpoint | Caller | Answer (`responseObject`) |
|---|---|---|
| `GET /api/v1/config/internal/cities/service-areas` | service token; organization from `X-Tenant-Id` (none = shared cities only) | list of `{code, name, tier, timezone, serviceStatus, centerLat, centerLng, serviceRadiusKm, boundary, tenantId}`: active cities with an area, own and shared (own wins per code). Read by the shared `CityLocator` (`realboom-config-client`). |
| `GET /api/v1/config/internal/vehicle-types[?cityCode=]` | service token; organization from `X-Tenant-Id` (none = shared types only) | list of `{code, name, category, passengerCapacity, active, availableInCity}`: every vehicle type the organization can use, own and shared (own wins per code), switched on or off (`active` is the default flag). With `cityCode`, `availableInCity` says whether the type is on there (the city's switch, else `active`); without it that field is null. An unknown `cityCode` is a 4xx. Read by the shared `VehicleTypeCatalogue` (`realboom-config-client`), which keeps only the codes. Internal endpoints are not in `privilege.json`: the service token is the whole check. |
| `GET /api/v1/config/serviceability?lat=&lng=` | user token, privilege `CONFIG_SERVICEABILITY_READ` | `{serviceable, cityCode, cityName, tier, serviceStatus, timezone, settings: {key: {value, source}}}`: the caller organization's city at the point (own before shared, LIVE first), `serviceable` = inside an active LIVE city, and the effective city settings (CITY/GLOBAL/DEFAULT). 400 on a missing or out-of-range coordinate. |

`dispatch.searchRadiiKm` (array of 1 to 6 ascending steps, 0.5 to 50 km) and `dispatch.searchRadiiKmByVehicleType`
(object of vehicle type to such an array) are checked when set (`SearchRadiusValueValidator`). A catalog entry with
`"active": false` is kept but retired (`platform.rideSearchRadiusKm`).
