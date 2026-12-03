# `Rider_LocationService` Code Review & Security Analysis Report

**Target:** `Rider_LocationService` (`com.rider.locationservice`, Spring Boot `3.3.5`, Java `21`)  
**Scope Inspected:** All Java sources under `src/main` & `src/test`, `src/main/resources/redis/driver-ping.lua`, `build.gradle`, `settings.gradle`, `Dockerfile`, `application*.properties`, and composite dependency `../Rider_ResilientClient`.

---

## 1. Executive Summary

`Rider_LocationService` manages real-time driver GPS ingestion/smoothing (Redis + Lua + Uber H3) and geocoding/routing proxies (OSRM, Photon, Google Routes/Places/Geocoding). While core concepts like atomic `driver-ping.lua`, H3 spatial indexing, and Resilience4j `RouteCallGuard` are well-structured, static inspection identified **hardcoded fallback auth secrets, IDOR/BOLA authorization gaps, unbounded H3 `gridDisk` OOM DoS & `Double.NaN` validation bypasses, out-of-order ping overwrites, stale-driver sweeper starvation, N+1 Redis lookups, and missing SCA/SAST/coverage verification**.

| Category | Key Findings | Risk Level |
|---|---|---|
| **OWASP / Security** | Hardcoded default `jwt.secret` & `rider.internal.service-token` not overridden in staging/prod; missing driver-self ownership checks (IDOR on `ping`/`get`/`delete`); `/api/v1/internal/**` missing `hasRole("SERVICE")` in `SecurityConfig`; `TenantAccess.scope()` fails open + `driver-ping.lua` strips `tenantId`; wildcard `*` CORS default; private-level Javadoc `permitAll()` | **Critical** |
| **Bugs & Runtime** | Out-of-order pings bypass speed filter & overwrite newer positions; `System.currentTimeMillis()` instead of `Clock`; `StaleDriverSweeper` batch starvation at 500 drivers, short 2m ShedLock, & non-atomic removal race; `LiveFleetService` 500–5,000 N+1 Redis calls; `RouteSummaryCache` OSRM fallback poisoning & missing `routingPreference` key; route timeout overrun (`~3.74s` > `3s`) & unguarded `PlaceProvider` (`10s`); `JsonNode` NPEs & `decodePolyline` bounds crash | **Critical** |
| **SAST** | Unbounded `radiusKm` -> H3 `gridDisk` OOM DoS; `Double.NaN` bypasses lat/lng bounds; unvalidated `driverId`; CRLF log injection via `X-Correlation-Id`; Google Geocoding `?key=` in URL | **High** |
| **SCA & Ops** | Spring Boot `3.3.5` (EOL OSS); no `gradle.lockfile`, `verification-metadata.xml`, or `distributionSha256Sum`; no OWASP Dependency-Check, CycloneDX, SpotBugs, or `jacocoTestCoverageVerification`; root Docker container, unpinned `21-jre`, `-XX:ActiveProcessorCount=1`, stale Mongo env var, missing `.dockerignore` | **High** |
| **SOLID & Maintainability** | Flat layout + concrete `StringRedisTemplate` inside services (DIP); duplicated `haversineKm` (3×), `round`, `describe`, Netty `HttpClient`; scattered `@Value` & unvalidated `@ConfigurationProperties`; mutable `@Data` DTOs; no OpenAPI annotations; missing `SecurityFilterChain` & Redis Lua integration tests | **Medium** |

---

## 2. Bugs & Runtime Issues

1. **Out-of-Order & Concurrent Pings Overwrite Newer Driver Positions (High)**
   - [`DriverLocationService.java:54`](../src/main/java/com/rider/locationservice/location/service/DriverLocationService.java#L54) uses `System.currentTimeMillis()` instead of injected `clock.millis()` (line 61).
   - [`LocationFilterService.java:60-62`](../src/main/java/com/rider/locationservice/geo/LocationFilterService.java#L60-L62) skips the speed-glitch filter when `timestampMs <= prevTimestampMs`, and [`driver-ping.lua:22-44`](../src/main/resources/redis/driver-ping.lua#L22-L44) unconditionally overwrites the anchor, H3 cell, position, and heartbeat with older coordinates. Concurrent pings also suffer a read-then-write TOCTOU race between `LocationFilterService.filter()` and `driver-ping.lua`.
2. **Stale-Driver Sweeper Starvation, Short Lease & Non-Atomic Delete Race (High)**
   - [`StaleDriverSweeper.java:37,54-82`](../src/main/java/com/rider/locationservice/location/heartbeat/StaleDriverSweeper.java#L37-L82) reads `0..batchLimit` (`500`) from `driver:lastping`. Drivers returning `ACTIVE` or `UNAVAILABLE` retain their old score (`line 79`); once 500 such drivers accumulate, subsequent sweeps starve and never reach silent `AVAILABLE` drivers beyond index 500.
   - `lockAtMostFor = "PT2M"` is shorter than worst-case sequential HTTP time for 500 drivers (3s timeout × 2 attempts), risking concurrent multi-pod sweeps.
   - Check-then-delete (`pingedSince` -> `removeDriver` executing 5 separate Redis deletes) races with incoming driver pings, risking deletion of an active driver or orphaned H3 members.
3. **`LiveFleetService` N+1 Redis Round Trips & Incomplete Tenant Scan (High)**
   - [`LiveFleetService.java:61-85`](../src/main/java/com/rider/locationservice/location/live/LiveFleetService.java#L61-L85) calls `locations.findByDriverId(driverId)` one-by-one in loops (up to 500 or 5,000 sequential Redis `HGETALL` calls per request) instead of batched pipelined `findByDriverIds(...)`. Global scan cap (`5,000`) can also truncate tenant drivers.
4. **`RouteSummaryCache` Provider Fallback Poisoning & Missing Key Dimension (High)**
   - [`GoogleRoutesRouteProvider.java:60-77`](../src/main/java/com/rider/locationservice/maps/route/GoogleRoutesRouteProvider.java#L60-L77) falls back to `osrm.route(...)` (`estimated = false`), and `MapsService.routeSummary` caches that OSRM result under the `google` cache key for 10 minutes. [`RouteSummaryCache.java:58-66`](../src/main/java/com/rider/locationservice/maps/route/RouteSummaryCache.java#L58-L66) also omits `routingPreference` (`TRAFFIC_UNAWARE` vs `TRAFFIC_AWARE_OPTIMAL`) from the cache key.
5. **Maps / Place Provider Timeout Overruns, Null-Body NPEs & Polyline Bounds Crash (High)**
   - `GoogleRoutesRouteProvider` (`2.5s` budget) + fallback `OsrmRouteProvider` (`2.5s` budget) can block up to `~3.74s`, exceeding RideService's `3s` timeout budget; `AbstractPlaceProvider` uses a hard `10s` `.block()` with no Resilience4j circuit breaker/bulkhead.
   - `OsrmRouteProvider:52`, `PhotonPlaceProvider:60,107`, and `GooglePlaceProvider:107,153` call `root.path(...)` without checking `root != null`.
   - `GoogleRoutesRouteProvider.decodePolyline` (`lines 160-173`) accesses `encoded.charAt(index++)` without `index < len` bounds checks (`StringIndexOutOfBoundsException` on truncated polylines).
   - `MapsWebClientConfig` leaves WebFlux `maxInMemorySize` at 256KB, risking `DataBufferLimitException` on large route geometries.
6. **`LocationFilterService` Partial Hash NPE, `NaN` Accuracy & Antimeridian Bugs (Medium)**
   - `LocationFilterService.java:56-58` calls `.toString()` on Redis hash fields without null checks; `alphaFor` (`lines 80-86`) does not reject `NaN`/`Infinity` `accuracyMeters`; linear longitude smoothing (`line 74`) does not wrap across `±180°`; `haversineKm` does not clamp `a <= 1.0` before `Math.sqrt(1 - a)`.
7. **`DriverLocationService.findNearby` Sorting & Empty-Filter Edge Cases (Medium)**
   - Sorts by already-rounded `distanceKm` (10m buckets) instead of exact distance; returns mutable `subList` view; treats non-null empty `candidateDriverIds` as unfiltered (`line 118`).

---

## 3. OWASP & SAST Analysis

| Category / CWE | Observed Findings | Location | Remediation |
|---|---|---|---|
| **OWASP A01 / API1: Broken Object-Level Authorization (IDOR / BOLA)** | [`SecurityConfig.java:64-69`](../src/main/java/com/rider/locationservice/security/SecurityConfig.java#L64-L69) only checks `.anyRequest().authenticated()`, and [`LocationController.java`](../src/main/java/com/rider/locationservice/location/controller/LocationController.java#L47-L120) performs no role or driver-ID ownership checks. Any authenticated caller (`CUSTOMER` or another `DRIVER`) can overwrite/delete another driver's position (`POST/DELETE /drivers/{driverId}`), read any driver's GPS (`GET /drivers/{driverId}`), or dump live driver IDs/positions (`GET /drivers/live`). | `SecurityConfig.java`, `LocationController.java`, `DriverLocationService.java` | Enforce driver self-ownership (`driverId.equals(principal.userId())`) and role checks at the service boundary in addition to gateway `privilege.json`. |
| **OWASP A01 / A07: Hardcoded Default Secrets & Missing Internal Role Rule (CWE-798 / CWE-287)** | • [`application.properties:15,32,137`](../src/main/resources/application.properties#L15-L137) defaults to `dev` profile, `jwt.secret=rider-admin-super-secret-key-...`, and `rider.internal.service-token=local-rider-service-token`. Staging/prod property files fail to clear `rider.internal.service-token` default.<br>• [`SecurityConfig.java:64-69`](../src/main/java/com/rider/locationservice/security/SecurityConfig.java#L64-L69) lacks `.requestMatchers("/api/v1/internal/**").hasRole("SERVICE")` (relying solely on raw `request.getRequestURI()` matching in `ServiceTokenAuthFilter`).<br>• [`JwtAuthenticationFilter.java:40-51`](../src/main/java/com/rider/locationservice/security/JwtAuthenticationFilter.java#L40-L51) parses the JWT 3× per request, creates `"ROLE_null"` if `role` is null, and accepts blank `sub`. | `application.properties`, `application-prod.properties`, `application-staging.properties`, `SecurityConfig.java`, `ServiceTokenAuthFilter.java`, `JwtAuthenticationFilter.java` | Remove hardcoded secrets (fail fast if unset in non-dev profiles); enforce `hasRole("SERVICE")` on internal paths in `SecurityConfig`; parse JWT once per request and validate non-blank `sub` and `role`. |
| **OWASP A01: Multi-Tenancy Fail-Open & Tenant Stripping** | [`TenantAccess.java:31-40`](../src/main/java/com/rider/locationservice/security/TenantAccess.java#L31-L40) returns `Scope(true, null)` (unrestricted) if `auth == null` and `allows(null/blank)` returns `true`. [`driver-ping.lua:36-40`](../src/main/resources/redis/driver-ping.lua#L36-L40) executes `HDEL ... tenantId` if `ARGV[5] == ''`, stripping tenant ownership if a ping arrives without `tenantId`. | `TenantAccess.java`, `driver-ping.lua` | Require `tenantId` on signed-in pings, prevent un-tenanted calls from stripping an existing driver's `tenantId`, and make `TenantAccess.scope()` fail closed outside explicit system contexts. |
| **OWASP A04 / API4: H3 `gridDisk` OOM DoS & `Double.NaN` Bypass (CWE-20 / CWE-400)** | `LocationController.nearby` and `InternalLocationController.nearby` have no upper bound on `radiusKm` or `limit` (`radiusKm=100000` -> `ringSizeFor=81902` -> H3 `gridDisk` OOM). `MapsService.validateCoordinate` (`lat < -90 \|\| ...`) is bypassed by `Double.NaN` (`GET /geocode?lat=NaN&lng=NaN`, `GET /drivers/nearby?lat=NaN`). Request DTOs (`ReverseGeocodeRequest`, `RouteRequest`, `GeocodeRequest`) lack `@DecimalMin`/`@DecimalMax` and `@Size` bounds; `driverId` is unvalidated. | `LocationController.java`, `InternalLocationController.java`, `MapsService.java`, `H3CellKeys.java`, DTOs | Add `@Validated` + `@DecimalMin`/`@DecimalMax`/`@Max`/`@Size` constraints, check `Double.isFinite` on all coordinates/metrics, cap `radiusKm` (e.g. `<= 50`) and `limit`, and validate `driverId` (`^[A-Za-z0-9_-]{1,64}$`). |
| **OWASP A03 / CWE-117: Log Injection & Header Echo** | [`CorrelationIdFilter.java:34-39`](../src/main/java/com/rider/locationservice/shared/config/CorrelationIdFilter.java#L34-L39) copies raw `X-Correlation-Id` into MDC logs and response headers without sanitization/length caps; `JwtAuthenticationFilter` wipes `ServiceTokenAuthFilter`'s MDC `tenantId` in `finally` if both headers are present. | `CorrelationIdFilter.java`, `JwtAuthenticationFilter.java`, `ServiceTokenAuthFilter.java` | Validate `X-Correlation-Id` and `X-Organization-Id` against safe regex/length bounds before setting MDC or response headers. |
| **OWASP A05 / CWE-200: Public Javadoc, Swagger & Wildcard CORS** | [`build.gradle:83,90-94`](../build.gradle#L83-L94) bundles `JavadocMemberLevel.PRIVATE` into `static/javadoc` and [`SecurityConfig.java:66`](../src/main/java/com/rider/locationservice/security/SecurityConfig.java#L66) exposes `/javadoc/**`, `/v3/api-docs/**`, and `/swagger-ui/**` publicly in all profiles. [`CorsConfig.java:19`](../src/main/java/com/rider/locationservice/shared/config/CorsConfig.java#L19) defaults `allowed-origins` to `*` and duplicates `WebMvcConfigurer` CORS mapping. | `build.gradle`, `SecurityConfig.java`, `CorsConfig.java` | Omit private Javadoc from prod JARs, gate Swagger/Javadoc in staging/prod, and configure explicit `allowed-origins` per environment. |
| **OWASP A02 / CWE-598: API Key in URL Query** | [`GooglePlaceProvider.java:146-152`](../src/main/java/com/rider/locationservice/maps/place/GooglePlaceProvider.java#L146-L152) sends `apiKey` in `?key=...` for legacy Geocoding API; `GlobalExceptionHandler:67` logs full `Exception ex` on unexpected errors, risking URI/key leakage if `WebClientRequestException` surfaces. | `GooglePlaceProvider.java`, `GlobalExceptionHandler.java` | Sanitize URL query strings from logged client exceptions (`ErrorSanitizer`) and avoid debug URL logging. |

---

## 4. SCA (Software Composition Analysis) & Container Hygiene

Inspected [`build.gradle`](../build.gradle), [`settings.gradle`](../settings.gradle), `gradle-wrapper.properties`, `../Rider_ResilientClient`, and [`Dockerfile`](../Dockerfile):

1. **Dependencies & Wrapper:**
   - Uses Spring Boot `3.3.5` (OSS EOL June 2025) & Spring Cloud `2023.0.3` (older than `Rider_IMS`/`Rider_NMS` on Boot `4.1.0`), `lombok` in `implementation` instead of `compileOnly`, and composite build `../Rider_ResilientClient` (`compileOnly` WebFlux/Jackson alignment).
   - Missing `gradle.lockfile`, `gradle/verification-metadata.xml`, and `distributionSha256Sum` in `gradle-wrapper.properties`.
2. **Missing Security & Quality Plugins:**
   - Lacks OWASP Dependency-Check, CycloneDX SBOM, SpotBugs/FindSecBugs, and `jacocoTestCoverageVerification` (coverage report exists, but the mandatory 70%/90% threshold per `CLAUDE.md` is not enforced).
3. **Dockerfile & Runtime Configuration:**
   - Runs as `root` (no `USER`), uses unpinned `eclipse-temurin:21-jre`, lacks `HEALTHCHECK` and `.dockerignore`, uses wildcard `COPY build/libs/*.jar`, sets unused `SPRING_DATA_MONGODB_MAX_POOL_SIZE=10`, and caps `-XX:ActiveProcessorCount=1` + `-XX:+UseSerialGC`.
   - `Rider_ResilientClient`'s `ConfigClient` and `CityLocator` perform `caller.callBlocking(...)` inside `synchronized` blocks when `rider.config.live.enabled=true`, pinning virtual threads (`spring.threads.virtual.enabled=true`).

---

## 5. SOLID Principles, Maintainability & `CLAUDE.md` Gaps

| Principle / Area | Findings | Recommendation |
|---|---|---|
| **S — Single Responsibility** | `DriverLocationService` mixes orchestration, tenancy checks, direct `StringRedisTemplate` deletion, Haversine math, and rounding. `GooglePlaceProvider` combines two distinct Google APIs (Places New + legacy Geocoding). | Extract geo math (`GeoMath`), Redis driver cleanup into `DriverLocationRepository`, and split Google Places vs Geocoding clients. |
| **O — Open / Closed** | `GoogleRoutesRouteProvider` and `GooglePlaceProvider` hardcode `@Qualifier("osrm")` / `@Qualifier("photonPlaceProvider")` fallbacks inside the primary provider. | Compose provider fallback chains via an orchestrator/decorator instead of hardcoding secondary providers. |
| **I — Interface Segregation** | Clean narrow ports (`GeoIndex`, `DriverLocationRepository`, `RouteProvider`, `PlaceProvider`), though `DriverLocationService` bypasses them with direct `StringRedisTemplate`. | Move `LOCATION_FILTER_PREFIX` key deletion behind a `LocationFilterRepository` port. |
| **D — Dependency Inversion** | `DriverLocationService` and `LocationFilterService` inject concrete `StringRedisTemplate`, `LocationFilterService`, `LocationSettings`, and `RouteSummaryCache`. | Depend on port interfaces and invert Redis filter storage behind an adapter. |
| **Code Smells & `CLAUDE.md` Gaps** | • Duplicated `haversineKm` (3×), `round` (2×), `describe` (2×), Netty `HttpClient` wiring (2×).<br>• Inline magic numbers (`0.2`, `0.5`, `20.0`, `6371.0`, `CALL_TIMEOUT = 10s`); scattered `@Value` fields; unvalidated `@ConfigurationProperties` (`GeoIndexProperties`, `LocationFilterProperties`, `HeartbeatProperties`, `MapsProperties`, `GoogleMapsProperties`).<br>• Mutable `@Data` DTOs instead of `record`s; missing OpenAPI `@Tag`/`@Operation` annotations; unused `spring.jpa.show-sql=false` in prod/staging properties; stale javadoc references to nonexistent `ApiVersionConfig`. | Consolidate shared math/Netty helpers and constants classes, convert DTOs to `record`s, add `@Validated` on properties and OpenAPI annotations on controllers, and clean up stale config/docs. |
| **Test Coverage Gaps** | No full `SecurityFilterChain` test (`LocationControllersTest` uses `standaloneSetup`), `driver-ping.lua` is never executed against real/embedded Redis, and `CorsConfig`, `decodePolyline` truncation, `NaN` coordinates, unbounded `radiusKm`, and `StaleDriverSweeper` starvation are untested. | Add `@SpringBootTest`/`@WebMvcTest` security tests, Testcontainers Redis Lua tests, edge-case provider/geo tests, and `jacocoTestCoverageVerification`. |

---

## 6. Prioritized Action Plan

1. **P0 — Immediate Security & Availability**
   - Remove hardcoded `jwt.secret` and `rider.internal.service-token` defaults (fail fast if unset in staging/prod); enforce `.hasRole("SERVICE")` on `/api/v1/internal/**` in `SecurityConfig` and driver-self/role ownership on `LocationController`.
   - Fix `TenantAccess.scope()` fail-open default and prevent `driver-ping.lua` from stripping `tenantId`; restrict `CorsConfig` origins and disable public private-Javadoc / Swagger in prod.
   - Add strict `@Validated` bounds on `radiusKm`, `limit`, `lat`/`lng` (`Double.isFinite`), `query`, and `driverId` to prevent H3 `gridDisk` OOM DoS and `NaN` bypasses.
2. **P1 — Correctness & Concurrency**
   - Fix `DriverLocationService.ping` (`clock.millis()`), reject/guard out-of-order `timestampMs` in `driver-ping.lua`, and fix `StaleDriverSweeper` starvation, ShedLock duration, and atomic Lua driver eviction.
   - Batch `LiveFleetService` Redis lookups (`findByDriverIds`), fix `RouteSummaryCache` fallback poisoning and `routingPreference` key, align route/place timeouts with `RouteCallGuard`, null-check `JsonNode`, and bounds-check `decodePolyline`.
3. **P2 — Maintainability, SCA & Testing**
   - Extract `GeoMath` / Redis filter port, validate `@ConfigurationProperties`, convert DTOs to `record`s, sanitize `X-Correlation-Id`, and fix `JwtAuthenticationFilter` single-parse + MDC isolation.
   - Upgrade Boot `3.3.5` -> `3.4+`/`4.1`, harden `Dockerfile` (non-root `USER`, pinned digest, `.dockerignore`), add Gradle lockfile + OWASP Dependency-Check + CycloneDX + SpotBugs + `jacocoTestCoverageVerification`, and add SecurityFilterChain & Redis Lua integration tests.
