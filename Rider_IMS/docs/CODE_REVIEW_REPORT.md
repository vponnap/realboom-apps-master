# `Rider_IMS` Code Review & Security Analysis Report

**Target:** `Rider_IMS` (`com.railcab.ims`, Spring Boot `4.1.0`, Java `21`)  
**Scope Inspected:** 363 Java source files, 26 Flyway SQL migrations (`V10`–`V260`), `build.gradle`, `settings.gradle`, `Dockerfile`, `application*.properties`, `README.md`, and 7 unit test classes under `src/test`.  
*(Note: Gradle build/test execution could not run in the review sandbox due to wrapper cache lock permissions and missing default Java runtime on `PATH`; findings below are established from static inspection.)*

---

## 1. Executive Summary

`Rider_IMS` implements 15 feature modules (`item`, `location`, `legalentity`, `ledger`, `traceability`, `valuation`, `receiving`, `counting`, `transfer`, `outbound`, `returns`, `replenishment`, `security.rbac`, `scanning`, `integration`, `reporting`, `audit`) using a clean package-by-feature hexagonal layout with dual persistence adapters (`mysql` via JPA/Flyway and `mongo` via Spring Data MongoDB).

While the structural foundation and cross-module port separation are well conceived, the codebase currently carries **production-blocking security exposures, concurrency/data-corruption bugs, JPA–Flyway–MongoDB parity mismatches, and severe test coverage gaps**:

| Category | Key Findings | Risk Level |
|---|---|---|
| **OWASP / Security** | Unauthenticated `actuator/heapdump` & `env`; RBAC engine unwired; `BreakGlass` & `scopeItemCategoryIds` ignored; MySQL e-signature hash mismatch; Mongo regex injection | **Critical** |
| **Data Integrity & Concurrency** | Zero `@Version` optimistic locking across 17 aggregates; `entityManager.clear()` inside `LedgerService` tx; TOCTOU negative-stock race; `LedgerService.reverse()` skips `CostingPort` & `TrackingPort`; missing `@Transactional` in 11 services | **Critical** |
| **JPA / SQL / Mongo Parity** | `LocationEntity.locationType` `nullable=false` crashes `createSite`; Mongo `$inc` on `String`-serialized `BigDecimal`; FEFO `NULLS LAST` mismatch; multiple `varchar` length mismatches (`V60`, `V20`, `V30`, `V190`, `V260`) | **Critical** |
| **SOLID & Maintainability** | Monolithic services (`RbacService`, `OutboundOrderService`); `switch`-based costing/replenishment/allocation; 30+ duplicated `AuditInfo` mappers; `@Data` on JPA entities; zero `Clock` injection; missing `@Valid` | **High** |
| **SCA / SAST / Testing** | No dependency lockfile or SCA/SAST plugins; hardcoded MySQL password fallback & `allowPublicKeyRetrieval=true`; unpinned Docker tags; 12 of 15 modules have 0 tests | **High** |

---

## 2. Critical & High-Severity Bugs (Functional, Concurrency & Parity)

### 2.1 Ledger, Concurrency & Transaction Integrity
1. **Zero Optimistic Locking (`@Version` missing everywhere) — Critical**
   - 17+ domain/persistence pairs (`Item`, `Location`, `LegalEntity`, `Lot`, `SerialUnit`, `CostLayer`, `AccountingPeriod`, `ReceiptDocument`, `CountDocument`, `TransferOrder`, `OutboundOrder`, `ReturnOrder`, `ReplenishmentPolicy`, `ReplenishmentProposal`, `Role`, `RoleAssignment`, `Device`) declare `private int version` and manually compute `version + 1` in services, yet **zero** `@jakarta.persistence.Version` or `@org.springframework.data.annotation.Version` annotations exist in the codebase. Concurrent writes silently overwrite each other, and `VersionConflictException` in `common/` is unused dead code.
2. **`entityManager.clear()` Inside Active Ledger Transaction — Critical**
   - [`StockBucketBalanceJpaRepositoryAdapter.java:69`](../src/main/java/com/railcab/ims/ledger/repository/jpa/StockBucketBalanceJpaRepositoryAdapter.java#L69) invokes `entityManager.clear()` inside `applyDelta`, which runs within `LedgerService.post` (`@Transactional`). Any managed JPA entities loaded earlier in the transaction are detached without flushing.
3. **TOCTOU Race Condition in Stock Availability & Idempotency — Critical**
   - [`LedgerService.java:149-174`](../src/main/java/com/railcab/ims/ledger/LedgerService.java#L149-L174) reads `StockBucketBalance` in `validateAvailability` without pessimistic locking (`SELECT ... FOR UPDATE`), then atomically decrements via `applyDelta`. Concurrent outbound/transfer postings can both pass validation and drive balances negative when `allowNegativeStock == false`.
   - Concurrent retries with the same `Idempotency-Key` in `LedgerService.post` (lines 79–97) or `eventId` in [`ScanningService.java:73-87`](../src/main/java/com/railcab/ims/scanning/ScanningService.java#L73-L87) race on `findBy...` + `save()`, causing `DataIntegrityViolationException` (unhandled 500) or overwriting scan records.
4. **`LedgerService.reverse()` Skips `TrackingPort`, `CostingPort`, and Availability Checks — Critical**
   - [`LedgerService.java:292-354`](../src/main/java/com/railcab/ims/ledger/LedgerService.java#L292-L354) swaps endpoints and adjusts balances but never invokes `trackingPort` or `costingPort` (leaving phantom `CostLayer` rows and stale `SerialUnit`/`Lot` states) and never validates source stock availability before negating balances.
5. **Missing `@Transactional` Across Mutating Services — High**
   - Only `LedgerService` (`post`, `reverse`) and `TraceabilityService` (`openRecall`, `closeRecall`) use `@Transactional`. Services that combine `ledgerService.post(...)`, local `repository.save(...)`, and `auditRecorder.record(...)` (`ReceiptService`, `CountService`, `TransferService`, `OutboundOrderService`, `ReturnService`, `ReplenishmentService`, `ItemService`, `LocationService`, `RbacService`, `ScanningService`, `IntegrationService`) commit ledger postings independently; a downstream save failure leaves stock mutated without updating the order/audit trail.
   - In Mongo mode, no `MongoTransactionManager` is configured, so multi-document writes are non-atomic.
6. **Non-Monotonic `Ulid.next()` Within Same Millisecond — High**
   - [`Ulid.java:20-59`](../src/main/java/com/railcab/ims/common/Ulid.java#L20-L59) generates fresh random 80-bit suffixes on every call without incrementing within the same millisecond, breaking the documented monotonic ordering guarantee for `Movement.id`.

### 2.2 JPA, Flyway & MongoDB Parity Bugs
1. **`LocationService.createSite` Fails JPA Non-Null Constraint — Critical**
   - [`LocationEntity.java:65-67`](../src/main/java/com/railcab/ims/location/persistence/jpa/LocationEntity.java#L65-L67) sets `nullable = false` on `locationType`, while [`V20__locations.sql:10`](../src/main/resources/db/migration/V20__locations.sql#L10) makes `location_type` nullable and [`LocationService.java:41-55`](../src/main/java/com/railcab/ims/location/LocationService.java#L41-L55) leaves `locationType` `null` on site roots.
2. **MongoDB `$inc` Fails on `BigDecimal` Balance Field — Critical**
   - [`StockBucketBalanceMongoRepositoryAdapter.java:52-53`](../src/main/java/com/railcab/ims/ledger/repository/mongo/StockBucketBalanceMongoRepositoryAdapter.java#L52-L53) issues `.inc("quantity", delta)` with `BigDecimal`, while [`StockBucketBalanceDocument.java:38`](../src/main/java/com/railcab/ims/ledger/persistence/mongo/StockBucketBalanceDocument.java#L38) lacks `@Field(targetType = FieldType.DECIMAL128)` and no `MongoCustomConversions` is registered. Spring Data MongoDB defaults `BigDecimal` to `String`, causing `$inc` to fail at runtime.
3. **Flyway vs. JPA Column & Type Mismatches — High**
   - `audit_events` ([`V60__audit_events.sql`](../src/main/resources/db/migration/V60__audit_events.sql#L8-L18) vs [`AuditEventEntity.java`](../src/main/java/com/railcab/ims/audit/persistence/jpa/AuditEventEntity.java#L23-L59)): `TEXT` vs `varchar(2000)` (`before_value`, `after_value`), `reason` (`1000` vs `500`), `correlation_id` (`100` vs `36`), `subject_type` (`100` vs `60`), `action` (`50` vs `60`), index name (`idx_audit_events_subject` vs `ix_audit_events_subject`).
   - `audit_events.subject_id` is `varchar(36)`, yet `RbacService.addSoDRule` writes `roleCodeA + "/" + roleCodeB` (up to 81 chars) and `ScanningService` writes `Device.id` (up to 100 chars).
   - `LocationEntity` (`code` 100, `name` 200, `timezone` 64) vs `V20` (`20`, `120`, `60`); `ItemEntity` (`sku` 100, `description` 1000, `baseUom` 20, `status` 30) vs `V30` (`40`, `120`, `10`, `20`); `LegalEntityEntity` (`code` 100, `name` 200, nullable `functionalCurrency`) vs `V10` (`20`, `120`, `not null`).
   - [`ReplenishmentService.java:244-246`](../src/main/java/com/railcab/ims/replenishment/ReplenishmentService.java#L244-L246) passes `sourceLocationId = null` to `TransferService.createTransfer`, violating `V190__transfer_orders.sql:8` (`NOT NULL`).
   - [`IntegrationService.java:59`](../src/main/java/com/railcab/ims/integration/IntegrationService.java#L59) writes `channel + ":" + transactionSetOrFileName` (up to 121 chars) into `dead_letter_messages.source_interface` (`varchar(100)` in `V260`).
4. **Mongo vs. JPA Behavioral Divergence — High**
   - **FEFO null ordering:** `LotJpaSpringRepository` puts `expiry_date IS NULL` last, whereas `LotMongoRepositoryAdapter` sorts ascending and returns `null` (non-expiring) lots *first*.
   - **Case-sensitive uniqueness:** `items.sku`, `locations.(siteId, code)`, and `roles.code` are case-insensitive in MySQL collations but case-sensitive in Mongo unique indexes.
   - **Valuation `totalValue`:** JPA sums `remainingQuantity * unitCost` in SQL; Mongo loads all documents (including zero-quantity layers) and throws NPE on null fields.

### 2.3 Domain & Business-Logic Bugs
- **Valuation ([`CostingPortAdapter.java`](../src/main/java/com/railcab/ims/valuation/CostingPortAdapter.java#L48-L122))**: `onIssue` passes `siteId = null` to `findWeightedAverageLayer` while `receiveWeightedAverage` keys by `siteId`, so `WEIGHTED_AVERAGE` issues fail to decrement receipt layers. `onReceipt` skips `STANDARD` layer creation when `unitCost == null`; WAVG divides at scale `6` while `V130` stores `decimal(18,4)`; `"USD"` is hardcoded; `SPECIFIC_IDENTIFICATION` queries non-unique `serial_number` without `itemId`/`legalEntityId`; `openPeriod` allows overlapping periods.
- **Outbound ([`OutboundOrderService.java`](../src/main/java/com/railcab/ims/outbound/OutboundOrderService.java#L73-L318))**: `allocate` uses `"out-allocate:" + order.getId() + ":" + line.getItemId()`, colliding when two lines share an `itemId`. Partial allocation traps orders in `BACKORDER`; `cancel` does not de-allocate `ALLOCATED` stock and its `.ordinal() >= PICKING.ordinal()` allows `CANCELLED -> CANCELLED`; short-pick `despatch` strands `quantity - packedQuantity` in `ALLOCATED` and crashes with `BR-003` when `packedQuantity == 0`; serialized items with `qty > 1` fail allocation.
- **Counting ([`CountService.java`](../src/main/java/com/railcab/ims/counting/CountService.java#L110-L184))**: `approveVariance` posts without lot/serial/status (fails `FR-TRC-001` for tracked items); `submitRecount` overwrites `countedBy` allowing the original counter to approve their own variance; `GET /v1/counts/{id}` exposes `expectedQuantityAtSubmit` during `RECOUNT`.
- **Receiving ([`ReceiptService.java`](../src/main/java/com/railcab/ims/receiving/ReceiptService.java#L158-L222))**: `postReceipt` ignores `line.isDamaged()` (posts as `UNRESTRICTED`) and drops `line.getExpiryDate()`; `releaseFromQuarantine` omits state validation and release `movementSetId` tracking, breaking `reverseReceipt`.
- **Transfer, Returns, Replenishment, Traceability, Scanning & Integration**:
  - `TransferOrder.isCrossEntity()` returns `false` when `sourceEntityId != null` and `destEntityId == null`; `despatchTransfer` drops `fxRate` and races on `TRANSIT` location creation; short receipts strand variance in `IN_TRANSIT`.
  - `ReturnService.dispositionReturn` NPEs when `disposition == null`, sets `creditTriggered = true` for `QUARANTINE`/`REFURBISH`/`REPAIR`, and `authoriseReturn` ignores `eligibilityOverride == false`.
  - `ReplenishmentService.generateProposal` counts `QUARANTINE`/`DAMAGED`/`EXPIRED`/`IN_TRANSIT`/`SCRAPPED` stock as available; negative `leadTimeDays` throws `NumberFormatException` (`NaN`).
  - `TraceabilityService.openRecall` overwrites prior `recallId`s and `closeRecall` unconditionally clears them; `releaseLot` allows `REJECTED -> RELEASED`.
  - `IntegrationService.getEvents` polls with strict `occurredAt > since` (skipping same-microsecond or out-of-order commits); `OutboxDomainEventPublisher` catches serialization exceptions silently and stores `String.valueOf(payload)` instead of JSON.
  - `Gs1Parser` NPEs on `null`, accepts empty/`FNC1`-only strings, does not reject `FNC1` inside fixed-length AIs, and `parseFlatGtin` ignores `GtinValidator` check-digit validation.

---

## 3. SOLID Principles Evaluation

| Principle | Current State in `Rider_IMS` | Concrete Evidence | Recommendation |
|---|---|---|---|
| **S — Single Responsibility** | **Mixed / Violated in orchestration & RBAC** | [`RbacService`](../src/main/java/com/railcab/ims/security/rbac/RbacService.java#L34-L246) handles Role CRUD, SoD evaluation, Assignments, Permission evaluation, SHA-256 E-Signatures, and Break-Glass elevation. [`OutboundOrderService`](../src/main/java/com/railcab/ims/outbound/OutboundOrderService.java) spans 342 lines across capture, allocation, picking, packing, manifesting, despatch, and cancellation. `RbacController` declares 7 inline DTO records. | Split `RbacService` into `RoleManagementService`, `AuthorizationEvaluationService`, `ElectronicSignatureService`, and `BreakGlassService`. Decompose `OutboundOrderService` into allocation, fulfilment/picking, and despatch services; extract request/response DTOs out of controllers. |
| **O — Open / Closed** | **Violated in strategy selection & error mapping** | [`CostingPortAdapter`](../src/main/java/com/railcab/ims/valuation/CostingPortAdapter.java#L52-L97) switches on `CostMethod`; `OutboundOrderService.findAllocationCandidate` hardcodes FEFO vs first-available; `ReplenishmentService` switches on `PolicyType`; [`GlobalExceptionHandler`](../src/main/java/com/railcab/ims/common/GlobalExceptionHandler.java#L25-L33) uses `instanceof` chains to attach extra `ProblemDetail` fields. | Introduce `CostingStrategy`, `AllocationStrategy`, and `ReplenishmentCalculationStrategy` bean maps keyed by enum. Let `ImsException` expose `Map<String, Object> details()` overridden by subclasses. |
| **L — Liskov Substitution** | **Violated across MySQL vs. Mongo adapters** | Swapping `railcab.ims.persistence.type` between `mysql` and `mongo` breaks contract assumptions: Mongo `$inc` on `BigDecimal` without `Decimal128`, Mongo `nulls first` vs JPA `nulls last` FEFO ordering, case-sensitive Mongo unique indexes vs case-insensitive MySQL collations, null-handling in `totalValue`, and field length enforcement. | Standardize adapter contracts (explicit `Decimal128`, normalized uppercase keys or collation, uniform null-ordering, and DTO-level validation) and run identical contract test suites against both adapters. |
| **I — Interface Segregation** | **Strong on cross-module ports; weak on use-case & repo interfaces** | Consumer-owned ports (`ItemStockStatusPort`, `LocationOccupancyPort`, `TrackingPort`, `CostingPort`) are clean and minimal. Conversely, `RbacServiceUseCase`, `OutboundOrderServiceUseCase`, and `LedgerServiceUseCase` are wide interfaces (`ReportingController` depends on full `LedgerServiceUseCase` including `post`/`reverse`). | Split read-query ports (`StockQueryUseCase`, `RoleQueryUseCase`) from write-command use cases (CQRS-lite) and segregate `RbacServiceUseCase` by sub-capability. |
| **D — Dependency Inversion** | **Good cross-module DIP; gaps on infra & concrete helpers** | Cross-module dependencies invert cleanly through interfaces. However, `LedgerService` injects concrete `AuditRecorder` and cross-module repositories (`ItemRepository`, `LocationRepository`, `LegalEntityRepository`); `OutboundOrderService` injects `ItemRepository`; services depend directly on static `Instant.now()`, `LocalDate.now()`, and `Ulid.next()`. | Inject `java.time.Clock` and an `IdGenerator` port; depend on an `AuditPort` interface rather than concrete `AuditRecorder`; replace cross-module repository injections with narrow consumer ports. |

---

## 4. OWASP Principles Analysis (Top 10:2021 & API Security Top 10:2023)

| OWASP Category | Observed Findings in `Rider_IMS` | Remediation |
|---|---|---|
| **A01 / API1 & API5: Broken Access Control** | • **Unauthenticated Actuator Exposure ([`SecurityConfig.java:30`](../src/main/java/com/railcab/ims/security/SecurityConfig.java#L30), [`application.properties:69-70`](../src/main/resources/application.properties#L69-L70)):** `heapdump` (`unrestricted`), `env`, `configprops`, `threaddump`, `loggers`, `mappings` are `.permitAll()`.<br>• **Missing Authorization / BFLA:** `RbacService.checkPermission` is never called by any endpoint; every authenticated JWT user can manage roles/SoD, review break-glass, read `/v1/audit-events`, and post movements.<br>• **RBAC Engine Flaws:** `BreakGlassElevation` never evaluated; `reviewBreakGlass` permits self-review; `RoleAssignment.coversEntity/coversSite` treats `null` scope arguments as wildcard passes; `scopeItemCategoryIds` ignored; `SoDRule` check is case-sensitive. | Restrict `.permitAll()` to `/actuator/health/**`; disable/restrict `heapdump`, `env`, `configprops`, `loggers`. Enforce permission + entity/site/category scope checks via Spring Security method/filter interceptor and register all endpoints in `privilege.json`. Fix `BreakGlass`, self-review, `null` scope checks, and case-insensitive `SoDRule`. |
| **A02: Cryptographic Failures** | • **Broken E-Signature Integrity ([`RbacService.java:194-215`](../src/main/java/com/railcab/ims/security/rbac/RbacService.java#L194-L215)):** Hashes nanosecond `Instant` while MySQL stores microsecond `datetime(6)`, breaking verification; `"|"` delimiter allows preimage collisions.<br>• **Plaintext Transport Defaults ([`application.properties:18,42,66`](../src/main/resources/application.properties#L18-L66), [`application-vault.properties:13`](../src/main/resources/application-vault.properties#L13)):** JDBC defaults to `useSSL=false&allowPublicKeyRetrieval=true`; Eureka, Keycloak/OIDC, and Vault default to `http://`. | Truncate signature timestamps to `ChronoUnit.MICROS` and use length-prefixed/canonical encoding. Enforce TLS (`useSSL=true`, `https://`) in non-local profiles and remove `allowPublicKeyRetrieval=true`. |
| **A03: Injection** | • **MongoDB Regex Injection / ReDoS ([`ItemMongoRepositoryAdapter.java:63-65`](../src/main/java/com/railcab/ims/item/repository/mongo/ItemMongoRepositoryAdapter.java#L63-L65)):** Unescaped user `query` passed to `.regex(query, "i")`.<br>• **Log Injection (CWE-117) ([`CorrelationIdFilter.java:34-39`](../src/main/java/com/railcab/ims/config/CorrelationIdFilter.java#L34-L39)):** Arbitrary `X-Correlation-ID` placed in MDC and response header without character/length validation. | Wrap Mongo regex input with `Pattern.quote(query)` (and escape `%`/`_` in JPQL `LIKE`). Validate `X-Correlation-ID` against `^[A-Za-z0-9\-_]{1,36}$` or regenerate. |
| **A04: Insecure Design & API4: Unrestricted Resource Consumption** | • **No Pagination Caps / Unbounded Queries:** `page`/`size` uncapped on `LedgerController.stock`, `ItemController.search`, `ReportingController.stockOnHand`, `IntegrationController.events`; unpaginated `findAll()`/list endpoints in `LegalEntityService`, `LocationService`, `RbacService`, `AuditEventController`, `IntegrationService`.<br>• **Race Conditions / Double-Spend:** Unserialized `validateAvailability` vs `applyDelta`, non-atomic idempotency checks, missing `@Version` locks, and `LedgerService.reverse` bypassing stock availability. | Enforce `@Min(0)`/`@Max(100)` page bounds on all list endpoints; paginate all collection endpoints; implement `FOR UPDATE` locking + `@Version` + DB-unique idempotency handling. |
| **A05: Security Misconfiguration** | • **Hardcoded Default DB Password ([`application.properties:44`](../src/main/resources/application.properties#L44)):** `spring.datasource.password=${IMS_MYSQL_PASSWORD:railcab_ims}`.<br>• **Missing `@Valid` & Incomplete Error Handling:** Unvalidated `@RequestBody` DTOs in 11+ controllers and missing exception handlers in `GlobalExceptionHandler` risk stack/SQL error leakage via default `/error` behavior.<br>• **Swagger/Stateless Gap:** `/swagger-ui.html` is not matched identically to `/swagger-ui/**`, and `SessionCreationPolicy.STATELESS` is not explicitly set. | Fail fast if `IMS_MYSQL_PASSWORD` is unset in non-dev profiles; add `@Valid` + field constraints everywhere; add fallback `@ExceptionHandler(Exception.class)` in `GlobalExceptionHandler` returning sanitized RFC 9457 `ProblemDetail`. |
| **A07: Identification & Auth Failures** | • **JWT `sub` Null Risk ([`ActorContext.java:17-23`](../src/main/java/com/railcab/ims/security/ActorContext.java#L17-L23)):** Client-credentials or custom JWTs lacking `sub` return `null`, causing DB `NOT NULL` errors on `actor_id` or audit gaps. | Validate `sub` (or fall back explicitly to `azp`/`client_id`) and reject unidentifiable tokens. |
| **A08: Software & Data Integrity Failures** | • **Outbox Silent Corruption ([`OutboxDomainEventPublisher.java:38-42`](../src/main/java/com/railcab/ims/integration/OutboxDomainEventPublisher.java#L38-L42)):** Swallows JSON serialization exceptions and writes `toString()` output.<br>• **Audit Trail Gaps:** Several state transitions (`releaseTransfer`, `closeTransfer`, `release`, `startPicking`, `recordPick`, `packLine`, `manifest`, `authoriseReturn`, `gradeReturn`, `closeReturn`, `planCount`, `assignCount`, `startCounting`, `submitRecount`, `amendProposal`) omit `auditRecorder.record(...)`, and `AuditEventController` reads are not self-audited. | Propagate serialization failures, wrap domain + outbox + audit writes in `@Transactional`, and add audit events to all state transitions. |
| **A09: Security Logging & Monitoring** | • `LoggingDomainEventPublisher` logs raw payloads; `ActorContext` returns `"system"` silently when unauthenticated; missing security alerting on failed authz or break-glass grants. | Structured security/audit logging with secret/PII redaction and break-glass alert hooks. |

---

## 5. SCA (Software Composition Analysis) & Supply Chain Considerations

Inspected in [`build.gradle`](../build.gradle), [`settings.gradle`](../settings.gradle), [`gradle-wrapper.properties`](../gradle/wrapper/gradle-wrapper.properties), and [`Dockerfile`](../Dockerfile):

1. **No Dependency Lockfile or Checksum Verification**
   - Neither `gradle.lockfile` (`dependencyLocking { lockAllConfigurations() }`) nor `gradle/verification-metadata.xml` exists. Transitive upgrades from `spring-boot` `4.1.0`, `spring-cloud-dependencies` `2025.1.0`, `springdoc-openapi-starter-webmvc-ui:3.0.1`, `mysql-connector-j`, `flyway-core`, and `jackson-databind` are unpinned across builds.
2. **Suppressed Spring Cloud Compatibility Check**
   - [`application.properties:15`](../src/main/resources/application.properties#L15) sets `spring.cloud.compatibility-verifier.enabled=false` to force `spring-cloud-dependencies:2025.1.0` onto Spring Boot `4.1.0`. This disables boot-time detection of incompatible/vulnerable Spring Cloud transitive APIs and Jackson 2 (`com.fasterxml.jackson.databind.ObjectMapper` in `OutboxDomainEventPublisher`) vs Jackson 3 (`tools.jackson`) mismatches in Boot 4.x.
3. **No Automated Vulnerability / SBOM Scanning in Build**
   - `build.gradle` lacks **OWASP Dependency-Check** (`org.owasp.dependencycheck`) and **CycloneDX** (`org.cyclonedx.bom`) plugins. Known CVEs in transitive libraries (e.g., `mysql-connector-j`, `springdoc-openapi` / Swagger UI static JS assets, `jackson-databind`, `netty`/`tomcat`, `commons-*`, `flapdoodle`) are not gated in CI.
4. **Docker Supply-Chain & Build Hygiene Issues**
   - `FROM eclipse-temurin:21-jdk-alpine` and `FROM eclipse-temurin:21-jre-alpine` use mutable tags without `@sha256:...` digests.
   - `RUN chmod +x gradlew && ./gradlew dependencies --no-daemon --quiet || true` silently masks dependency/network failures; `bootJar -x test` bypasses test verification.
   - `ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]` runs `sh` as PID 1 without `exec`, preventing `SIGTERM` graceful shutdown.

### Recommended SCA Controls
- Enable Gradle dependency locking (`dependencyLocking { lockAllConfigurations() }`) and dependency signature/checksum verification (`gradle/verification-metadata.xml`).
- Integrate `org.owasp.dependencycheck` (fail build on CVSS >= 7.0) and `org.cyclonedx.bom` SBOM generation, plus Trivy/Grype container scanning in Jenkins/CI.
- Pin Docker base images by digest, remove `|| true`, run tests before `bootJar`, and switch entrypoint to `exec java $JAVA_OPTS -jar /app/app.jar`.

---

## 6. SAST (Static Application Security Testing) & Code-Check Considerations

### 6.1 Current SAST Findings in Codebase
- **CWE-89 / CWE-943 (NoSQL Injection / ReDoS):** Unsanitized `query` in `ItemMongoRepositoryAdapter.search` `.regex(query, "i")`. (JPA queries use parameterized JPQL/SQL; native `UPSERT_SQL` in `StockBucketBalanceJpaRepositoryAdapter` uses positional `?1`..`?11` bindings, which is SQLi-safe.)
- **CWE-117 (Log Injection):** Unsanitized `X-Correlation-ID` header written directly to SLF4J MDC (`CorrelationIdFilter`).
- **CWE-200 / CWE-497 (Information Exposure):** `actuator/heapdump` (`unrestricted`), `env`, `configprops`, `threaddump` exposed without authentication; `GlobalExceptionHandler` missing generic fallback handler.
- **CWE-798 / CWE-259 (Hardcoded Credentials):** Default `railcab_ims` DB password in `application.properties` and `optional:vault://` + `http://` fallback in `application-vault.properties`.
- **CWE-362 (Race Condition):** Non-atomic check-then-act in `LedgerService` availability & idempotency, `ScanningService` idempotency, `TransferService` transit location creation, and missing `@Version` locks across all aggregates.
- **CWE-476 (Null Pointer Dereference):** Missing `@Valid` and null-guards on `.getAudit().touchedBy(...)`, `Gs1Parser`, `RbacService`, `ReturnService`, `OutboundOrderService`, `CountService`, `CostLayerMongoRepositoryAdapter`.
- **CWE-285 / CWE-862 (Missing Authorization):** Unwired RBAC enforcement across all REST controllers.

### 6.2 Recommended Static Analysis & Architectural Gates
Add the following automated checks to `build.gradle` and CI:

| Tool / Gate | Purpose | Key Rules to Enforce |
|---|---|---|
| **SpotBugs + FindSecBugs** | Bytecode SAST & bug detection | Detect null dereferences (`NP_*`), SQL/NoSQL injection (`SQL_INJECTION_*`, regex sinks), unclosed resources, swallowed exceptions, `Random` vs `SecureRandom`. |
| **ErrorProne + NullAway** | Compile-time bug prevention | Catch `BigDecimal` scale/equals pitfalls, missing `@Override`/return value checks, `@Nullable` NPEs, non-UTC `LocalDate.now()`. |
| **Semgrep / SonarQube** | SAST + OWASP + Code Smells | Flag `permitAll()` on `/actuator/**`, `allowPublicKeyRetrieval=true`, hardcoded passwords, missing `@Valid` on `@RequestBody`, unescaped `.regex(...)`, cognitive complexity > 15. |
| **Checkstyle / Spotless** | Maintainability & formatting | Enforce repo conventions (`CLAUDE.md`): no `@Autowired` field injection, no `@Data` on `@Entity`, no `System.out`/`printStackTrace`, consistent formatting. |
| **ArchUnit** | Hexagonal & layer enforcement | Verify `domain`/application classes never import `jakarta.persistence.*`, `org.springframework.data.mongodb.*`, or `org.springframework.web.*`; verify controllers never inject repositories directly; verify every `@Entity` with `version` has `@Version`. |
| **JaCoCo** | Mandatory coverage gate | Add `jacoco` + `jacocoTestCoverageVerification` (`coverage` task per `CLAUDE.md`: >= 70% minimum floor, >= 90% target for lines & branches). |

---

## 7. Prioritized Action Plan

1. **P0 — Immediate Security & Startup/Data-Corruption Blockers**
   - Lock down `/actuator/**` (permit only `/actuator/health/**`) and remove `heapdump`/`env`/`configprops`/`loggers` from exposure; enforce RBAC permissions + scopes on all controllers and register endpoints in `privilege.json`.
   - Fix `LocationEntity.locationType` (`nullable = true`) and reconcile all Flyway/JPA schema mismatches (`V10`, `V20`, `V30`, `V60`, `V190`, `V260`).
   - Add `@Version` to all versioned JPA entities and Mongo documents; remove `entityManager.clear()` from `StockBucketBalanceJpaRepositoryAdapter`; add pessimistic locking (`FOR UPDATE`) on source bucket availability checks and DB-conflict handling for idempotency keys.
   - Fix Mongo `Decimal128` mapping for `StockBucketBalanceDocument` (`$inc`) and `Pattern.quote(query)` in `ItemMongoRepositoryAdapter.search`.
2. **P1 — Correctness & Financial/Compliance Integrity**
   - Fix `LedgerService.reverse` (`TrackingPort`/`CostingPort` + availability check), make `Ulid.next()` monotonic within the same millisecond, and wrap all multi-write services in `@Transactional`.
   - Fix `CostingPortAdapter` (`WEIGHTED_AVERAGE` `siteId`, `STANDARD` null cost, currency propagation, scale alignment), `OutboundOrderService` (`lineIndex` idempotency key, `BACKORDER` recovery, `cancel` de-allocation, short-pick release), `RbacService` (`BreakGlass`, self-review, `null` scope bypass, microsecond e-signature hash, `addSoDRule` order), `CountService`, `ReceiptService`, `ReplenishmentService`, and `IntegrationService` (outbox cursor pagination + JSON error propagation).
3. **P2 — Maintainability, Testing & DevSecOps**
   - Add `@Valid` + constraints (`@Size`, `@Positive`, `@NotNull`) on all request DTOs, cap pagination (`size <= 100`), return response DTOs instead of domain aggregates, and complete `GlobalExceptionHandler`.
   - Inject `Clock` everywhere, extract shared `AuditInfo` mappers, replace `@Data` on `@Entity` classes, and refactor `CostingPortAdapter`/`OutboundOrderService`/`ReplenishmentService` switches to strategy beans.
   - Harden `build.gradle` and `Dockerfile` (JaCoCo, SpotBugs/FindSecBugs, ArchUnit, dependency lockfile, OWASP Dependency-Check, digest-pinned base images, `exec java`), and build a Testcontainers/Embedded-Mongo integration & unit test suite covering the 12 untested modules.
