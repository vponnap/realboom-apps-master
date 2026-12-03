# `Rider_NMS` Code Review & Security Analysis Report

**Target:** `Rider_NMS` (`com.railcab.nms`, Spring Boot `4.1.0`, Java `21`)  
**Scope Inspected:** All Java sources under `src/main` & `src/test`, `build.gradle`, `Dockerfile`, `ops/k8s/deployment.yaml`, `docker-compose.yml`, `application*.properties`, `docs/`, and Flyway migrations.

---

## 1. Executive Summary

`Rider_NMS` (Notification Management Service) follows a structured hexagonal/ports-and-adapters layout (`domain`, `application`, `adapters.in`, `adapters.out`, `infrastructure`) with dual MongoDB/JPA persistence, Resilience4j circuit breakers/bulkheads, and an ArchUnit architecture test. However, static inspection uncovered **critical multi-tenancy/authentication bypasses, broken MongoDB idempotency indexing, multi-pod duplicate broadcast dispatches, bypassed `@Valid` validation on `CommonRequestObject` envelopes, Kubernetes port mismatches, and missing supply-chain/coverage enforcement gates**.

| Category | Key Findings | Risk Level |
|---|---|---|
| **OWASP / Security** | `X-NMS-API-Key` auth shadows Bearer JWT & trusts `X-Tenant-Id` (tenant spoofing/escalation); WebSocket `CONNECT` allows unauthenticated clients + `"*"` CORS; `TenantScope` lets any tenant mutate/delete shared (`tenantId=null`) templates; non-constant-time API key compare; private-level Javadoc bundled & `permitAll()` | **Critical** |
| **Bugs & Runtime** | Mongo `NotificationMessageIndexConfig` never creates unique index on `messageId` (idempotency disabled in Mongo); 3-pod `BroadcastDispatchScheduler` lacks ShedLock/lease (3× duplicate broadcasts); `CommonRequestMapper` skips `@Valid`; `DeviceTokenJpaRepositoryAdapter.unregister` lacks `@Transactional`; Twilio static `Twilio.init()` lock contention; `ChannelResilienceDecorator` holds bulkhead permits during retry sleeps | **Critical** |
| **SAST** | Digimile query string concatenation without encoding; PII (emails/phones) logged in plaintext; CRLF log injection via `X-Correlation-ID`; multiple `Map.of`/`TemplateRenderer` NPEs; unclosed `FcmConfig` credential stream; missing SMTP timeouts | **High** |
| **SCA & Ops** | K8s probes/service target port `9005` while app/Dockerfile listen on `9111`; `spring.cloud.compatibility-verifier.enabled=false`; `ddl-auto=update` in `sql` profile; root Docker container; no lockfile, dependency-check, SBOM, or `jacocoTestCoverageVerification` | **High** |
| **SOLID & Maintainability** | `@Data` on all 9 JPA entities; direct `.now()` calls without `Clock`; `@Autowired` field injection in `FirebasePushProvider`; unbounded `findByActiveTrue`/`findDue` queries; duplicated mappers/helpers across adapters & providers; 9/11 controllers & most channel providers untested | **High** |

---

## 2. Critical & High-Severity Bugs

1. **MongoDB Unique Index on `messageId` Missing — Idempotency Disabled (Critical)**
   - [`NotificationMessageIndexConfig.java:26-34`](../src/main/java/com/railcab/nms/adapters/out/persistence/mongo/NotificationMessageIndexConfig.java#L26-L34) creates indexes only on `completedAt` and `tenantId`, omitting the unique index on `messageId`. `NotificationTemplateDocument` and `NotificationEventDefinitionDocument` also lack `*IndexConfig` classes while `auto-index-creation` is off by default. Without a unique `messageId` index, `NotificationMessageService.reserve()` (`insert`) never throws `DataIntegrityViolationException`, disabling deduplication in Mongo mode.
2. **Duplicate Multi-Pod Broadcast Dispatch & Cancel Race (Critical)**
   - [`BroadcastDispatchScheduler.java:41-82`](../src/main/java/com/railcab/nms/application/usecase/BroadcastDispatchScheduler.java#L41-L82) runs `@Scheduled` across `replicas: 3` (`ops/k8s/deployment.yaml:8`) without ShedLock or an atomic `PENDING -> PROCESSING` claim, generating a fresh `UUID.randomUUID()` per recipient (`line 82`). All 3 replicas dispatch the same broadcast concurrently, and `BroadcastService.cancel()` races without `@Version`.
   - Similarly, `RetentionCleanupScheduler` lacks ShedLock and `@PostConstruct` seeders (`TemplateService`, `EventDefinitionService`) race across pods.
3. **Bean Validation (`@Valid`) Bypassed on `CommonRequestObject` Writes (High)**
   - [`CommonRequestMapper.java:15-20`](../src/main/java/com/railcab/nms/shared/CommonRequestMapper.java#L15-L20) converts `requestObject` via `ObjectMapper.convertValue()` without running `jakarta.validation.Validator`. `@Valid @RequestBody CommonRequestObject` in `NotificationController`, `BroadcastController`, and `TemplateController` validates only the outer wrapper, letting invalid/null inner fields cause 500s (e.g., NPE in `BroadcastService.create:35`). `DeliveryReceiptController.generic()` also lacks `@Valid` / null check.
4. **Missing `@Transactional` on `DeviceTokenJpaRepositoryAdapter.unregister` (High)**
   - [`DeviceTokenJpaRepositoryAdapter.java:81-84`](../src/main/java/com/railcab/nms/adapters/out/persistence/jpa/DeviceTokenJpaRepositoryAdapter.java#L81-L84) omits `@Transactional` on `unregister(userId, token)`, causing `InvalidDataAccessApiUsageException` (500) on `DELETE /api/v1/nms/devices/fcm-token` in SQL mode.
5. **Idempotency Reopen Race, Bulkhead Starvation & Partial-Failure Gaps (High)**
   - `NotificationMessageService.reopen()` (`lines 92-98`) performs a non-atomic read-then-save without `@Version` or conditional update, and skips idempotency when `messageId` is blank.
   - `NotificationDispatchService` calls `NotificationAuditRecorder.record()` without isolating DB failures from an already-succeeded provider send.
   - `ChannelResilienceDecorator.java:104-106` wraps `Retry` *inside* `Bulkhead`, holding concurrency permits during backoff sleeps, and never checks `nms.circuit-breaker.enabled`.
6. **Twilio Global Static Lock Contention & Missing SMTP Timeouts (High)**
   - `TwilioSmsProvider.java:48` and `TwilioWhatsAppProvider.java:48` call `Twilio.init(accountSid, authToken)` on every send, mutating static singleton state across virtual threads.
   - `SmtpEmailProvider` has no `mail.smtp.{connectiontimeout,timeout,writetimeout}` configured, risking hung virtual threads on slow SMTP servers.
7. **NullPointerExceptions & Resource Leaks (High)**
   - `TemplateRenderer.java:54-55` (`variables.getOrDefault(key, m.group(0))` returns `null` when key is mapped to `null`), `NotificationDispatchService.java:234`, `DigimileWhatsAppProvider.java:43-48` (`Map.of` with null config), `MetaWhatsAppProvider.java:62`, `InAppChannelProvider.java:68-74`, and `DeviceTokenController` / `InAppNotificationController` (`authentication.getName()` when `nms.security.enabled=false`).
   - `FcmConfig.java:35-48` never closes `credStream`, contains unreachable code (`lines 30-33`), and never passes `projectId` to `FirebaseOptions.builder()`.
8. **JPA / MongoDB Parity & Schema Bugs (Medium)**
   - `NotificationLogMongoSpringRepository` uses exclusive `$gt`/`$lt` vs JPA `BETWEEN` (inclusive).
   - `application-sql.properties:23` sets `hibernate.ddl-auto=update`; `NotificationTemplateEntity` unique constraint allows duplicate `tenant_id IS NULL` rows in SQL; `BroadcastEntity` uses two `EAGER` `@ElementCollection`s with `Pageable` queries (in-memory pagination + N+1); 8 of 9 entities/documents lack `@Version`.

---

## 3. OWASP & SAST Analysis

| Category / CWE | Observed Findings | Location | Remediation |
|---|---|---|---|
| **OWASP A01: Broken Access Control & Tenant Spoofing (CWE-284 / CWE-639)** | • **API Key shadows Bearer JWT:** [`NmsAuthenticationFilter.java:62,72-81`](../src/main/java/com/railcab/nms/infrastructure/config/NmsAuthenticationFilter.java#L62-L81) evaluates `authenticateInternalKey` before `authenticateBearerToken`. Because the gateway injects `X-NMS-API-Key` on forwarded user requests, user JWTs are ignored, callers receive `INTERNAL_ROLES`, and `X-Tenant-Id` is trusted.<br>• **Shared resource mutation:** [`TenantScope.java:30-34`](../src/main/java/com/railcab/nms/domain/repository/TenantScope.java#L30-L34) allows `resourceTenantId == null`, letting any tenant overwrite/delete platform-wide templates (`TemplateService`) and broadcasts (`BroadcastService`); `EventDefinitionService.resetDefaults` calls `deleteAll()` globally; `TenantAccess.scope()` fails open (`UNRESTRICTED`) when `auth == null`. | `NmsAuthenticationFilter.java`, `TenantScope.java`, `TenantAccess.java`, `TemplateService.java`, `BroadcastService.java`, `EventDefinitionService.java` | Authenticate Bearer JWT *before* API key (and never grant `INTERNAL_ROLES` / header tenancy from gateway API key). Separate `canSee` vs `canModify` (forbid tenant edits on `tenantId == null`), make `TenantAccess.scope()` fail closed, and guard `resetDefaults`. |
| **OWASP A01 / A07: Unauthenticated WebSocket STOMP (CWE-306 / CWE-346)** | [`WebSocketAuthChannelInterceptor.java:28-38`](../src/main/java/com/railcab/nms/infrastructure/config/WebSocketAuthChannelInterceptor.java#L28-L38) ignores missing/invalid `Authorization` headers on `CONNECT` and still returns `message`, allowing unauthenticated `/topic/**` subscriptions. [`WebSocketConfig.java:54-56`](../src/main/java/com/railcab/nms/infrastructure/config/WebSocketConfig.java#L54-L56) sets `setAllowedOriginPatterns("*")` (CSWSH risk) and drops `tenantId` from the principal. | `WebSocketAuthChannelInterceptor.java`, `WebSocketConfig.java` | Throw `AuthenticationCredentialsNotFoundException` / `MessageDeliveryException` on unauthenticated `CONNECT`, authorize `SUBSCRIBE`/`SEND` frames, and restrict allowed origins. |
| **OWASP A02 / CWE-208 & CWE-321: Non-Constant-Time Secret & Weak Key Handling** | `NmsAuthenticationFilter.java:76` uses `expected.equals(actual)` on `X-NMS-API-Key` (timing side-channel). `JwtSupport.java:48-60` catches all exceptions silently (including `WeakKeyException`) and lacks startup key-length validation and `iss`/`aud` checks. | `NmsAuthenticationFilter.java`, `JwtSupport.java` | Use `MessageDigest.isEqual` for `X-NMS-API-Key`; validate `jwt.secret` (>= 256 bits) at startup and cache `SecretKey`. |
| **OWASP A03 / CWE-20 / CWE-88: Query Param Injection & URL Credentials** | `DigimileSmsProvider.java:59-71` concatenates `username`, `password`, `senderId`, `entityId`, and DB `externalTemplateId` into a URL string without `URLEncoder` (and sends `password` in GET query params). `ExotelCallbackUrl.java:36-38` embeds Basic Auth credentials inside the callback URL. | `DigimileSmsProvider.java`, `ExotelCallbackUrl.java` | Construct URLs with `UriComponentsBuilder` (properly encoded) and avoid credentials in query/userinfo strings. |
| **OWASP A03 / CWE-117: Log Injection & PII Exposure (CWE-532)** | [`CorrelationIdFilter.java:33-38`](../src/main/java/com/railcab/nms/infrastructure/config/CorrelationIdFilter.java#L33-L38) places unvalidated `X-Correlation-ID` into MDC logs. `SmtpEmailProvider`, `DigimileWhatsAppProvider`, and `Twilio*Provider` log raw recipient emails/phones and raw provider error messages. | `CorrelationIdFilter.java`, channel providers, `NotificationAuditRecorder.java` | Validate `X-Correlation-ID` against `^[A-Za-z0-9._-]{1,64}$`; consistently apply `RecipientMasker` and `ErrorSanitizer` in all providers. |
| **OWASP A05 / CWE-200: Public Private-Javadoc & Actuator Metrics** | [`build.gradle:158,165-168`](../build.gradle#L158-L168) packages `JavadocMemberLevel.PRIVATE` into `static/javadoc`, and [`NmsSecurityConfig.java:45,54`](../src/main/java/com/railcab/nms/infrastructure/config/NmsSecurityConfig.java#L45-L54) sets `/javadoc/**` and `/actuator/**` to `permitAll()`. | `build.gradle`, `NmsSecurityConfig.java` | Remove private Javadoc from `bootJar` (or gate behind internal/admin auth) and restrict `/actuator/prometheus` to internal network/scraper auth. |

---

## 4. SCA (Software Composition Analysis) & Deployment Hygiene

Inspected [`build.gradle`](../build.gradle), [`Dockerfile`](../Dockerfile), `ops/k8s/deployment.yaml`, `docker-compose.yml`, and `application*.properties`:

1. **Kubernetes Port Mismatch (Production Outage Risk):** `application.properties:8` and `Dockerfile:36` default to port `9111`, while `ops/k8s/deployment.yaml:19,27,85` probes/routes to `9005` without setting `NMS_PORT` (and `application-dev.properties` uses `9005`, `docker-compose.yml` uses `8087`).
2. **Dependency & Compatibility Risks:** `build.gradle` forces `spring-cloud-dependencies:2025.1.0` onto Spring Boot `4.1.0` with `spring.cloud.compatibility-verifier.enabled=false`; uses older `software.amazon.awssdk:bom:2.25.60` and `google-auth-library-oauth2-http:1.14.0`; puts `lombok` in `implementation` instead of `compileOnly`; and lacks `gradle.lockfile`, `gradle/verification-metadata.xml`, `org.owasp.dependencycheck`, `org.cyclonedx.bom`, SpotBugs/FindSecBugs, and `jacocoTestCoverageVerification`.
3. **Container & K8s Hardening:** `Dockerfile` runs as `root`, uses unpinned `eclipse-temurin:21-jre`, and sets `-XX:ActiveProcessorCount=1` / `-XX:+UseSerialGC` (mismatched with K8s `1 CPU / 1Gi`). `deployment.yaml` uses `:latest` tag, lacks `SPRING_PROFILES_ACTIVE=prod` / `JWT_SECRET`, and targets `/actuator/health` instead of `/liveness`/`/readiness`.
4. **Config Hygiene:** `application-vault.properties` uses `http://` and `optional:vault://` defaults; `application.properties:27` embeds Eureka credentials in an `http://` URL; `application.properties:307-310` defaults STOMP relay credentials to `guest/guest`.

---

## 5. SOLID Principles, Maintainability & `CLAUDE.md` Gaps

| Principle / Area | Findings | Recommendation |
|---|---|---|
| **S — Single Responsibility** | `NotificationDispatchService` mixes orchestration with `renderInline`, `maskRecipient`, and `normalizeEvent`. `TemplateController` performs manual `Validator` calls inline. | Extract rendering/normalization helpers and move DTO validation into `CommonRequestMapper`. |
| **O — Open / Closed** | Provider dispatch/resilience works cleanly via channel interfaces, though `NotificationMessageService` / `BroadcastService` status transitions and `BroadcastDispatchScheduler` could be encapsulated on domain models. | Enforce explicit state-machine transition methods on `Broadcast` and `NotificationMessage`. |
| **L — Liskov Substitution** | Mongo vs JPA repositories diverge on `NotificationLog` date-range inclusivity (`$gt/$lt` vs `BETWEEN`), `template` null-tenant uniqueness, and TTL cleanup semantics. | Align boundary semantics (`>= from` and `< to`) and enforce partial unique indexes on both stores. |
| **I — Interface Segregation** | `ITemplateRepository.findByActiveTrue()` returns unbounded lists used only for readiness checks; `UamUserClient` pulls up to 4000 cross-tenant users into memory. | Add count/exists or paginated repository methods and tenant-scoped UAM queries. |
| **D — Dependency Inversion** | `FirebasePushProvider` uses `@Autowired` field injection; `domain/model/NotificationTemplate` imports `jakarta.validation`, `io.swagger.v3`, `fasterxml.jackson`, and `lombok.Data`; 11 classes call `.now()` directly without UTC `Clock`; 11 classes scatter `@Value` instead of `@ConfigurationProperties`. | Use constructor injection, inject UTC `Clock`, move annotations out of `domain.model`, use `@ConfigurationProperties` records, replace `@Data` on all 9 JPA entities, and consolidate duplicated `tail()`/`toDomain()`/`toEntity()` helpers. |
| **Testing Gaps** | 9 of 11 controllers, most channel providers (SMTP, Mailgun, SES, Twilio, Digimile, Meta, InApp), `WebSocketAuthChannelInterceptor`, and `RetentionCleanupScheduler` have no tests; `jacocoTestCoverageVerification` is absent. | Add WebMvc, channel-provider (WireMock/MockWebServer), WebSocket auth, and Mongo index tests, and enforce >= 70% (target 90%) coverage in `build.gradle`. |

---

## 6. Prioritized Action Plan

1. **P0 — Security, Idempotency & K8s Availability**
   - Fix `NmsAuthenticationFilter` filter order (evaluate JWT before API key; remove `INTERNAL_ROLES`/header-tenancy bypass from gateway API key) and use `MessageDigest.isEqual`.
   - Enforce auth & origin restrictions in `WebSocketAuthChannelInterceptor` / `WebSocketConfig`; fix `TenantScope` write checks (`tenantId != null`) and fail-closed `scope()`.
   - Add unique `messageId` and template/event indexes in Mongo `*IndexConfig`; add ShedLock + deterministic `messageId`s to `BroadcastDispatchScheduler` and `RetentionCleanupScheduler`.
   - Fix `CommonRequestMapper` to invoke `Validator.validate()`; add `@Transactional` to `DeviceTokenJpaRepositoryAdapter.unregister`; fix port mismatch (`9111` vs `9005`) in `ops/k8s/deployment.yaml` and `application-dev.properties`.
2. **P1 — Reliability, SAST & Parity**
   - Fix `TemplateRenderer` / `NotificationDispatchService` / provider NPEs, `FcmConfig` stream leak, Twilio `TwilioRestClient` reuse, SMTP timeouts, and `ChannelResilienceDecorator` Retry/Bulkhead order.
   - Encode `DigimileSmsProvider` query parameters via `UriComponentsBuilder`, sanitize `X-Correlation-ID`, mask PII in all provider logs, and remove private Javadoc from `bootJar` / `permitAll()`.
   - Add `@Version` across mutable entities/documents, align Mongo/JPA date bounds, and switch `BroadcastEntity` collections to `LAZY` + remove `ddl-auto=update`.
3. **P2 — Maintainability, SCA & Coverage**
   - Replace `@Data` on JPA entities, inject UTC `Clock`, convert `@Value` fields to `@ConfigurationProperties`, clean up `domain.model` framework imports, and deduplicate helpers.
   - Harden `Dockerfile` (non-root `USER`, pinned digest), add Gradle dependency locking, OWASP Dependency-Check, CycloneDX, SpotBugs/FindSecBugs, `jacocoTestCoverageVerification`, and expand unit/controller/provider tests.
