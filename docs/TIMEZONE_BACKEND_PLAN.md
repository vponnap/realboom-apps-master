# Backend timezone audit and migration plan (PARTIAL DRAFT)

Status: all Rider_* services and matrimonial-api covered (sections 1-4b, 4c, 8; final sections 9-14 at the end). Sources: my own greps for Ride, Dispatch, Payment, AdminAPI (consumer side), NMS, Customer, Onboarding, UAM, Audit, Config, Gateway and all Dockerfiles; sub-agent reports (line citations only partly re-read by me, marked "agent") for Train, SearchAPI, SearchSync, Workflow, Wallet, DriverEarnings, Location, Pricing, DMS, matrimonial-api. Read-only analysis; nothing in the code was changed. "Not verified" marks inference.

## 1. Facts verified

* 14 services pin the JVM to Asia/Kolkata (Dockerfile `ENV TZ` + `-Duser.timezone`): AdminAPI, Audit, Customer, DMS, Dispatch, DriverEarnings, Location, NMS, Onboarding, Payment, Pricing, Ride, Wallet, Workflow (Pricing also `Dockerfile.ci`). No TZ setting (container default, UTC unless the base image says otherwise, not verified): ApiGateway, Config, SearchAPI, SearchSync, ServiceRegistry, Train, UAM, matrimonial-api. The Jenkinsfiles contain no timezone setting.
* No `spring.jackson.*` and no `hibernate.jdbc.time_zone` in any Rider_* properties file. matrimonial-api sets `hibernate.jdbc.time_zone=UTC` (application-postgresql.properties:9). Rider_RideService has its own ObjectMapper (`AppConfig`: JavaTimeModule, timestamps off). Spring Boot 3.3.5 (Ride; others not verified), `ddl-auto=validate`.
* Postgres `TIMESTAMP` (zone-less) columns hold values written by `LocalDateTime.now()` = IST wall-clock. The DB layer is zone independent; only `now()` in the JVM gives the meaning. Moving the JVM to UTC would write UTC wall-clock into the same columns next to old IST rows (5h30 discontinuity).
* Counts (src/main, `LocalDateTime` mentions across the services seen so far): Ride 36 files incl. tests / ~28 main; Dispatch ~25 main files; Payment ~45 main files; `LocalDateTime.now()`/`now(clock)` sites: Ride 14, Dispatch 9+, Payment ~35. Full totals pending.

## 2. Correctness-critical findings (fix first)

1. Rider_RideService scheduled rides mix zones. `ScheduledRideService` (lines 34-35, 72, 148, 178, 236-237) compares `scheduledAt` with `LocalDateTime.now(UTC clock)` ("clients must send UTC"), but Rider_CustomerApp sends `scheduledAt.toIso8601String()` of a local DateTime with no offset (`booking_repository.dart:216`; no `toUtc` in `cab_booking`). For an IST rider a 10:00 booking is treated as 10:00 UTC = 15:30 IST: activation and reminder are 5h30 late and the "must be in the future" check is wrong. Meanwhile `createdAt` in the same class is `LocalDateTime.now()` (IST). Risk H. Fix: define one rule (see section 5a).
2. `InternalAdminRideController:75-76` converts the admin `from`/`to` Instants with `ZoneOffset.UTC` against `createdAt` stored as IST wall-clock: admin ride lists/analytics windows are shifted 5h30. Dispatch `InternalAdminDriverService:55` uses `ZoneId.systemDefault()` (correct while IST). Risk H (existing bug), M.
3. Rider_PaymentService stores two meanings in one service: gateway-audit tables use `Clock.systemUTC()` (`AuditPublishConfig:43`, `WebhookAuditRecorder:78`, `GatewayCallRecorder:60`, `AuditOutboxWriter:34`, `AuditOutboxPublisher`) while payments, refunds, wallet top-ups, payouts use `LocalDateTime.now()` (IST). `AdminGatewayCall:18` and `PaymentAdminService:173` read UTC; `AdminPayment:63-68` and `PaymentLifecycleService:38` use `ZoneId.systemDefault()`. Flipping the JVM to UTC silently breaks the second group. Risk H on flip.
4. Rider_DispatchService clock is `Clock.systemDefaultZone()` (`SchedulerLockConfig:33-36`) used with `LocalDateTime.now(clock)` for offers, sweeps, online-time ("start of day" in `DriverOnlineTimeService:56-57`), so "today" is the IST day. Changes with the JVM zone. Risk H on flip.
5. Business-day logic using the JVM zone: Payment `DriverIncentiveService:45-47` (week start Monday, IST), `PaymentSettlementService:34-36`; AdminAPI `AnalyticsService:83-85,152,168,334-337,603,649`, `AnalyticsController:85,96`, `FinanceService:56-57,165,207`, `AdminUserProxyService:245`, `NotificationProxyService:98,232` (all `ZoneId.systemDefault()`); AdminAPI `AuditService:126` and `RideController:70` use UTC for "today"/file name; matrimonial `AnalyticsRangeService:462` and `ProfileSearchClauses:42` use UTC, `AgeCalculator:12` and `MatchingService:89-90` use the JVM zone (UTC in that container, not verified). All of the JVM-zone sites change result if the zone moves.
6. Retention: NMS `RetentionCleanupScheduler:37-43` and `TemplateService` use `LocalDateTime.now()` (IST, low risk, days granularity).
7. Server-formatted text: Ride reminder variable `scheduledAt` is `String.valueOf(LocalDateTime)` (`ScheduledRideService:226`), i.e. a zone-less ISO string given to NMS templates (no DateTimeFormatter in Ride/Payment/Dispatch main code). Others pending.
8. `new Date()` in Workflow (Flowable due dates, callbacks, change requests: moments, safe, zone independent), JWT issue/expiry in Ride/Onboarding/Workflow/matrimonial/AdminAPI (moments, safe).

## 3. Consumer compatibility (verified so far)

| Producer field | Consumer | Deserialisation | Breaks if wire becomes offset/Z? |
|---|---|---|---|
| Ride `RideResponse.createdAt/scheduledAt` | AdminAPI `RideServiceClient.date` (lines 148-156) | `JsonNode`, then `LocalDateTime.parse(text)` | YES (offset rejected) |
| Ride `RideResponse` | Dispatch `RideDetails` | no time fields | no |
| Ride `RideResponse` | Customer `RideDetailResponse.createdAt` (String), Payment `RideDetailsResponse` (not checked), DriverEarnings `RideSummary.createdAt` (String) | String | no (but DriverEarnings may parse the string: not verified) |
| Ride lifecycle Kafka event `occurredAt` | Dispatch `RideLifecycleEventConsumer` | `readTree`, field not read | no |
| Ride `ride-created` topic | Dispatch `RideCreatedEventConsumer` | `readTree` | no |
| Ride `ScheduleRideRequest/RescheduleRideRequest.scheduledAt` (inbound) | Customer app / web | `LocalDateTime` in the record | YES: Jackson 2.x rejects `+05:30` (a trailing `Z` is accepted leniently and the zone is dropped; not verified for this Jackson version) |
| Dispatch `DriverResponse.*At`, Payment `PaymentResponse` etc. | web, Flutter; AdminAPI proxies | not verified for AdminAPI proxy classes | pending |
| AdminAPI own `ResponseObject.timestamp`, Onboarding `ResponseObject.timestamp` | web | wall-clock string | clients show as written |

Only two Kafka consumers exist in the Rider services, both tolerant (JsonNode). Redis streams: NMS `SearchEventPublisher` and matrimonial `ProfileIndexer` publish string maps (consumer SearchSync: pending).

## 4. Notes for the strategy

* A field typed `Instant` on a Postgres `timestamp` column fails `ddl-auto=validate` (Hibernate 6.5 maps Instant to timestamptz). Use an `AttributeConverter<Instant, LocalDateTime>` that applies `railcab.time.legacy-zone` (default Asia/Kolkata), so no stored row changes and the JVM zone no longer matters.
* AdminAPI is the only reader that parses Ride times as `LocalDateTime`; give it a tolerant parser (accept `Z`/offset/array/zone-less) before any wire change.

## 4b. Group 1: UAM, Audit, Config, Gateway, Registry, Train, SearchAPI, SearchSync, ResilientClient

Source: my own greps (Dockerfiles, UAM/Audit/Config/Gateway) plus a subagent report whose line citations I spot-checked only partly (marked "agent" where I did not re-read the code).

Effective JVM zone: only Rider_AuditService sets Asia/Kolkata. UAM, Gateway, Config, SearchAPI, SearchSync, Registry, Train Dockerfiles use `eclipse-temurin:21-jre-alpine` with no TZ/`user.timezone` in JAVA_OPTS (verified in the Dockerfiles), so the JVM is UTC unless an orchestrator sets TZ (no TZ in repo compose/infra/Jenkinsfiles; production not verified). matrimonial-api uses `bellsoft/liberica-openjdk-alpine:21`, `JAVA_TOOL_OPTIONS` without a zone: UTC (not verified at runtime). Consequence: the platform already runs two zones. UAM wall-clock `LocalDateTime` values are UTC, Ride/Payment/Dispatch/etc. wall-clock values are IST, and the web contract shows both "as written".

| Service | Time-typed state | Kind / stored | Risk |
|---|---|---|---|
| Rider_UAM | ~60 `LocalDateTime` fields in JPA entities, Mongo documents and domain models (`AuditInfo` created/updated/deleted, UserSession, RefreshToken, UserLoginSecurity, UserCredential, UserMfa, UserDevice, ApplicationAccess, TenantMembership, TenantApplication, AuditLog, SecurityPolicy, UamRole effective window); 53 zone-less `LocalDateTime.now()` (`LoginSessionService:121,140,143,203,245`, `UserLoginSecurityService`, `UserMfaService`, `UamUserService`, `TenantService`, ...); `now(clock)` in ApplicationAccess/TenantMembership/TenantApplication services (Clock.systemUTC fallback) | wall-clock (UTC in container); Postgres `timestamp(6)`; a few `timestamptz` (OTP, login attempts) backed by `Instant`; no `@Scheduled` | H if the JVM zone ever differs from the zone that wrote the rows |
| UAM `UamRole.effectiveFrom/Until` | `LocalDateTime`, converted with `ZoneId.systemDefault()` to the search index date1/date2 (agent: `UamRole.java:115,118`) | wall-clock to moment | H |
| UAM `DeviceLocationService:51,92` | `LocalDateTime.now().toInstant(ZoneOffset.UTC)` | correct only while JVM is UTC | M |
| UAM org structure | "today" = `LocalDate.now(clock.withZone(UTC))` (`OrgStructureService:361`, `OrgImportService:140`, clock = `Clock.systemUTC`); JDBC stores bind `Timestamp.from(instant)` into zone-less columns | date-only boundary in UTC, should be the organization zone (`Tenant.timeZone`, returned on login) | M |
| UAM `UamUser.joiningDate/relievingDate`, `TenantApplication.validUntil` | `LocalDate` | date-only; `validUntil` expiry uses `LocalDate.now(clock)` (UTC) | M |
| Rider_AuditService | `Instant` + `timestamptz`, `Clock.systemUTC` (`ClockConfig`), 0 LocalDateTime | moment | L (reference design); CSV file name uses UTC date |
| Rider_ConfigService | `Instant` + `timestamptz`, strict `Instant.parse` for effectiveFrom, UTC clock | moment | L |
| Rider_ApiGateway | `Clock.systemUTC`, audit `occurredAt` = Instant string, JWT expiry via `Date` | moment | L |
| Rider_ServiceRegistry, ResilientClient | no time types / Instant only | n/a | L |
| Rider_TrainService | explicit IST constants for business days (`BookingConstants.IST`, `CancellationConstants.IST`, `SearchConstants.INDIA_ZONE`), `journeyDate` `LocalDate` (date-only, wire `yyyyMMdd`), `OffsetDateTime` + `timestamptz` for moments | moment + date-only, already zone-explicit | L; but admin report buckets days in UTC while the dashboard uses IST (`AdminReportService:140-169`), report job `to_date` default is a UTC date (`ReportJobService:55`), CSV file names use JVM-zone `LocalDate.now()` (`AdminReportController:75`, `AdminBookingController:64`) (all agent) |
| Rider_SearchAPI | `Instant` fields, strict `Instant.parse` on input | moment | L; rejects zone-less producer strings |
| Rider_SearchSync | reads source `timestamp` columns with `Calendar.getInstance(TimeZone.getTimeZone(zone))` (`JdbcSourceReaderFactory:213-214`), zone per connection `${UAM_SOURCE_ZONE:UTC}`, `DMS/NMS/MATRIMONY_SOURCE_ZONE` default UTC (`searchsync-jobs.yml`, agent) | reads wall-clock as UTC | H: NMS, Dispatch-style IST-written sources would be indexed 5h30 off; env vars not set anywhere in the repo |

Jackson / framework: agent reports Spring Boot 4.1.0 in UAM, Audit, SearchAPI and Train (Jackson 3 defaults), not verified by me; Ride is 3.3.5 (verified). Mixed major versions matter for the consumer analysis (section 3): Jackson 3's `LocalDateTime` handling and `ADJUST_DATES_TO_CONTEXT_TIME_ZONE` defaults must be tested per consumer, not assumed.

## 4c. Group 2: NMS, Customer, Onboarding

| Service | Time-typed state | Kind / stored / wire | Consumers | Risk |
|---|---|---|---|---|
| Rider_NMS (Boot 4.1.0, JVM IST; sub-agent counts: 76 `LocalDateTime` fields = 23 domain + 23 JPA + 23 Mongo + 7 DTO, 22 `LocalDateTime.now()` without clock, 9 `now(clock)`, 0 formatters; custom `NmsBeans` ObjectMapper writes zone-less ISO strings; all Postgres columns `TIMESTAMP`) | 23 domain `LocalDateTime` fields (Template 2, Message 3, Log 1, EventDefinition 2, Attempt 3, InApp 1, DeviceToken 2, Broadcast 4 incl. `scheduledAt`, AuditOutbox 5), duplicated in Mongo documents and JPA entities (~45 more field declarations); `Clock.systemDefaultZone()` bean (`NmsBeans:53-54`) used by `ChannelResilienceDecorator` and audit publisher | wall-clock IST; zone-less on the wire (web classes them wall-clock) | web NMS screens; AdminAPI `NotificationProxyService` (parses with `LocalDateTime.parse(...).atZone(systemDefault)` line 232, and writes `scheduledAt` as `LocalDateTime.ofInstant(.., systemDefault)` line 98); SearchSync reads `nms_templates.created_at` directly with zone `${NMS_SOURCE_ZONE:UTC}` | H on a zone flip; SearchSync mismatch H today |
| NMS `NotificationTemplate.toSearchFields` | `createdAt.atZone(ZoneId.systemDefault()).toInstant()` (lines 102,105) | correct while IST | search index | M on flip |
| NMS `DeliveryReceiptController:221` | provider epoch seconds to `LocalDateTime.ofInstant(.., clock.getZone())` | wall-clock IST | stored attempt times | M on flip |
| NMS `RetentionCleanupScheduler:35-43` | cron `0 30 2 * * *` without `zone` (JVM zone) and `LocalDateTime.now()` cutoffs | day-granular retention | none | L (cron moves 02:30 IST to 08:00 IST under UTC) |
| NMS `BroadcastDispatchScheduler:41` | fixedDelay, compares `scheduledAt` with `now()` (IST) | scheduled broadcast time = IST wall-clock | AdminAPI creates it from an Instant via `systemDefault` | H on flip (a broadcast would fire 5h30 late/early if rows predate the flip) |
| NMS server text | no `DateTimeFormatter`; template variables are strings built by producers (Ride reminder passes raw ISO `scheduledAt`) | n/a | SMS/WhatsApp/push/email bodies | M (producer-side, see section 9.4) |
| Rider_CustomerService (JVM IST) | 12 `LocalDateTime` fields (Customer createdAt/updatedAt/suspendedUntil, CorporateAccount 2, CorporateEmployee enrolledAt, SearchHistory, TrustedContactAlert, PromoCode validFrom/validUntil, PromoCodeUsage, SupportTicket 2, DriverRatingFeedback); ~17 `LocalDateTime.now()`; `AdminCustomerService:60-61` and `AdminCustomerResponse:44` convert with `ZoneId.systemDefault()` (documented in code as "zone the TIMESTAMP columns are written in") | wall-clock IST, `TIMESTAMP` | web admin (via AdminAPI), Flutter customer app (profile) | H on flip: `suspendedUntil`, promo validity vs `now()` (`OfferService:25`) |
| Customer `AuditPublishConfig:32` | `Clock.systemUTC()` used only for audit publishing | moment | AuditService | L |
| Customer `InvoiceService:38` | `DateTimeFormatter("yyyyMM")` for an invoice month key, JVM zone (not verified which clock feeds it) | text key | invoice numbers | M (month key could change at a zone flip near month end) |
| Rider_OnboardingService (JVM IST) | `Instant` + `Timestamp.from(Instant.now())` (zone-safe); only `ResponseObject.timestamp = LocalDateTime.now()` (zone-less envelope) | moment | web | L |

## 5. Recommended order (summary; per-service backlog still to complete)

a. Fix correctness first: pick the scheduled-ride rule (accept offset input and convert to the legacy zone; zone-less input is treated as legacy zone, not UTC, to match what the apps send today; make the clock and `createdAt` agree), correct the admin from/to conversion to the legacy zone, make Payment/Dispatch clocks explicit (`Clock.system(legacyZone)` bean) without changing behaviour. Effort S-M each, risk M.
b. Tolerant `LocalDateTime` parsing in AdminAPI (S, L). Then an opt-in per-field emitter (`@JsonSerialize` legacy-zone to offset string) only for web/mobile-facing DTOs; the clients already convert strings with an offset (contract doc).
c. Per service: replace `LocalDateTime.now()` by an injected `Clock` and move fields to `Instant` with the converter above; no data rewrite.
d. Only when no `LocalDateTime.now()`, `systemDefault()` or `systemDefaultZone()` is left, set the images to UTC. Rollback at every step is a revert of the service image; data is untouched.

Test strategy: golden JSON per migrated field, converter round-trip in Asia/Kolkata, UTC, America/New_York, `Pacific/Kiritimati`; a consumer contract test per table row in section 3; a guard test that fails on new `LocalDateTime.now()`.

## 6. Decisions needed from the user

1. Treat zone-less scheduled-ride input as legacy IST (recommended) or require clients to send an offset (also needed long term).
2. Keep `railcab.time.legacy-zone=Asia/Kolkata` as the single business zone for day boundaries until organizations carry a zone (recommended).
3. Approve fixing the 5h30 admin-filter shift as a bug fix.
4. Accept converter-based `Instant` fields with no data migration (recommended).

## 7. Open questions
Base image zone of services without TZ; Payment/other client DTO types; Jackson version in every service; production DB server `TimeZone`; remaining services listed at the top.

## 8. Addendum: matrimonial-api, Workflow, Wallet, DriverEarnings, Location, Pricing, DMS

Collected after sections 1-7 (read-only sub-audits; "not verified" marks inference). Remaining unaudited at the time of this addendum: UAM, ApiGateway, Audit, Config, NMS, Customer, Onboarding, Train, SearchAPI, SearchSync, ServiceRegistry.

### 8.1 Risk if the JVM zone moves from IST to UTC

| Service | Risk | What breaks |
|---|---|---|
| DriverEarnings | H | "Today / week / month" windows and stored `LocalDateTime` values |
| Pricing | H | Night-fare window, promo validity, stored `TIMESTAMP` values |
| Workflow | H | `TIMESTAMP` (no zone) columns read and written through `java.sql.Timestamp` use the JVM zone; existing rows shift by 5.5 h on read |
| matrimonial-api | M (conditional) | MySQL profile has no jdbc time zone; Mongo `LocalDate dateOfBirth` is stored at JVM-default midnight |
| Wallet | L | UTC-explicit throughout (but see 8.3: its day boundaries are UTC, not the business zone) |
| DMS | L | `Instant` and `Clock.systemUTC()`; one cron without `zone=` moves from 02:00 IST to 07:30 IST |
| Location | L | Epoch millis and a UTC clock only |

### 8.2 Per-service findings

**DriverEarnings (H).** `DriverPayoutEntity.requestedAt/processedAt`, `DriverIncentiveEntity.awardedAt` are moments stored as IST wall-clock in `TIMESTAMP` columns and sent as zone-less `LocalDateTime.toString()` strings; `weekStartDate` is date-only. `EarningsCalculator.java:65-76` and `DriverIncentiveService.java:50,91` build today/week/month starts from the JVM zone and compare them with a zone-less string parsed from the rides service (`LocalDateTime.parse`, `EarningsCalculator.java:59`); that parse fails (caught, returns false) if Ride ever adds an offset. 6 `.now()` sites. Consumers: Flutter driver app wallet screen (`wallet_screen.dart:825-833`, now `formatInZone`, which shows zone-less strings as written).

**Pricing (H).** `PromoCodeEntity.validFrom/validUntil` and `PromoCodeUsageEntity.usedAt` are `LocalDateTime` on `TIMESTAMP` (IST wall-clock), compared with `LocalDateTime.now()` (`PromoCodeService.java:50-56`). The night fare window 22:00-06:00 uses `LocalTime.now()` (`FareCalculationService.java:47-48,152-156`): it would shift 5.5 h. `FareConfigEntity.effectiveFrom` and `GeoZoneEntity.createdAt/updatedAt` are `Instant` on `TIMESTAMP` columns (works today only through the JVM/Hibernate zone mapping; not verified). No DTO exposes the promo fields.

**Workflow (H).** About 22 `java.util.Date` fields (moments) on `TIMESTAMP` columns written/read through `new Timestamp(date.getTime())` and `rs.getTimestamp` (14 sites in `ChangeRequestRepository`, `CallbackRepository`, `DefinitionProposalRepository`, `SchedulerLock`); the `DEFAULT CURRENT_TIMESTAMP` on `updated_at` is a third zone dependence (DB session zone). The wire form is zone-explicit ISO UTC (Boot default), so clients are safe; the problem is only the storage/read zone. Flowable's own ACT_* tables not inspected. `WorkflowReportService.DAY_ZONE` is hard-coded `Asia/Kolkata`; `TaskNotifier.java:292` formats due dates in `workflow.notifications.zone` (default Asia/Kolkata) - explicit, but not the organization zone.

**Wallet (L, M for business correctness).** All persisted moments are `Instant` on `TIMESTAMPTZ`; one cron with `zone="UTC"` (reconciliation 02:30 UTC = 08:00 IST). Day boundaries are UTC days, not business days: daily agent load limit (`PostingService.java:266`) resets at 05:30 IST; period close (`PeriodCloseService.java:47,61-62`, `PeriodGuard.java:45`) closes a period ending 2026-10-01 at 05:30 IST on 02 Oct; report date filters (`WebInputs.java:46-47`) treat a date as a UTC day. Unchanged by a JVM move, but a business-correctness decision for IST operations.

**DMS (L).** Everything `Instant`/UTC. One `@Scheduled(cron)` without `zone=` (`DocumentRetentionJob.java:48`, default `0 0 2 * * *`): runs 02:00 in the JVM zone, so it would move to 07:30 IST under UTC (behavioural only; the cutoff is zone-safe). Lifecycle `from`/`to` params require ISO instants.

**Location (L).** Epoch millis and `Clock.systemUTC()` only; no cron.

**matrimonial-api (M, conditional).** Moment-based: 0 `LocalDateTime`, 0 `@Scheduled`, 0 server-formatted time text; `Clock` bean is `Clock.systemUTC()`. The Dockerfile sets no TZ (so the JVM is probably UTC; not verified against compose/K8s). Conditional risks: (1) the MySQL profile has no `jdbc.time_zone` while columns are `datetime(6)` (Postgres profile sets `hibernate.jdbc.time_zone=UTC`; default profile is Mongo); (2) Mongo stores `LocalDate dateOfBirth` as JVM-default midnight (a JVM zone change on populated data would shift DOBs by a day; not verified which zone wrote the data); (3) age is computed with the JVM default zone (`AgeCalculator.java:12`, `MatchingService.java:89,90`) while search and analytics use UTC (`ProfileSearchClauses.java:42`, `AnalyticsRangeService.java:462,646-662`) - they can disagree by 5.5 h/day if the JVM is IST; analytics day/week/month buckets use UTC days rather than IST ops days. Other expiry logic is rolling-duration based and zone-safe.

### 8.3 New risks to add to the top-risk list
11. Workflow `TIMESTAMP` + `java.sql.Timestamp` JVM-zone dependence (H on a zone flip).
12. DriverEarnings today/week/month windows vs. a zone-less string from Ride (H).
13. Pricing night window and promo validity in JVM zone (H).
14. Wallet day boundaries are UTC, not the business zone (M, business correctness).
15. matrimonial-api age/DOB zone inconsistency; MySQL profile without jdbc zone (M/conditional).
16. DMS purge cron without `zone=` (M, behavioural).

### 8.4 Counts (these services only)
LocalDateTime fields: DriverEarnings 3, Pricing 3, others 0. `java.util.Date` fields: Workflow about 22. `.now()`/`new Date()` sites: Workflow about 22, DriverEarnings 6, Pricing 7, DMS about 10, Wallet 1, matrimonial-api 82 `Instant.now()` + 5 `LocalDate.now` + 1 `new Date()`. `@Scheduled(cron)`: Wallet 1 (zone=UTC), DMS 1 (no zone). Server-formatted time text: Workflow 1, others 0.

---

# Final sections (merged analysis)

## 9. Totals, consumers, boundary sites, server text

Counts are approximate (grep-based, domain/DTO declarations counted once; JPA/Mongo duplicates counted separately in 9.1).

### 9.1 Totals
* Zone-less `LocalDateTime` declarations: about 180 distinct fields (Ride 20, Dispatch 12, Payment ~36, NMS 23, UAM ~60, Customer 15, DriverEarnings 3, Pricing 3, Onboarding 1, AdminAPI ~6); about 280 declarations if NMS and UAM Mongo/JPA copies are counted. `LocalDate` date-only fields: ~12 (incentive weekStart, joining/relieving, journeyDate, validUntil, DOB, ...). `java.util.Date` moment fields: ~22 (Workflow). Zone-less `.now()` calls on the JVM zone: about 140 (Payment ~35, UAM 53, Customer ~17, Ride 14, Dispatch ~12, NMS ~10, Workflow ~22 `new Date()`).
* Fields that cross a service or client boundary as zone-less strings: Ride 4 (RideResponse createdAt/scheduledAt out, ScheduleRideRequest/RescheduleRideRequest scheduledAt in), Dispatch 3 (DriverResponse), Payment ~12 (Payment/Receipt/WalletTopup/Payout/Incentive/Earnings responses), NMS ~20 (all domain models shown in the web), UAM ~40 (sessions, devices, lockout, audit logs), Customer ~6, AdminAPI `ResponseObject.timestamp`, Onboarding `ResponseObject.timestamp`: about 90 fields reach web/Flutter, which already treat zone-less as wall-clock.
* Service-to-service parse of a zone-less time as `LocalDateTime` (break on an offset). CORRECTION after the NMS/AdminAPI sub-agent report: verified by me only `RideServiceClient:155` (plain `LocalDateTime.parse`, no fallback). `AnalyticsService:587,700`, `FinanceService:253,281`, `NotificationProxyService:232` fall back to `Instant.parse` (tolerant, agent); `MongoRideAdminSource:402` and `AdminUserProxyService:245` not checked. Also DriverEarnings `EarningsCalculator:59` (failure caught, silently wrong totals), Customer `InvoiceService:98` (strict parse, failure swallowed, invoice number `RC-000000-...`), NMS inbound `DeliveryReceipt.occurredAt`, `GenericReceiptRequest.occurredAt`, `CreateBroadcastRequest.scheduledAt` (strict, unverified). Definite breakers: 1 verified plus 2 silent-failure consumers; the rest need a check. Tolerant consumers: Dispatch (`JsonNode`, no time fields), Customer `RideDetailResponse.createdAt` (String), DriverEarnings `RideSummary.createdAt` (String field, then parsed above), Payment `RideDetailsResponse` (not verified), Train (`JsonNode`). Kafka: only 2 consumers (Dispatch), both `readTree`. Redis streams (NMS, matrimonial to SearchAPI/SearchSync): string maps; SearchAPI uses strict `Instant.parse` (zone-less rejected).
* Boundary-logic sites (today/week/month/day windows, cron, expiry, retention): about 65 (Ride 5, Dispatch 4, Payment 5, AdminAPI ~20, NMS 3, Customer 3, UAM 4, Train 4, DriverEarnings 3, Pricing 2, Workflow 2, Wallet 4, DMS 1, matrimonial ~6).
* Server-formatted time text: 8 known: Ride reminder variable (raw ISO), Workflow `TaskNotifier:292` (explicit zone), Customer invoice month key, CSV file names (AdminAPI `RideController:70` UTC, Audit UTC, Train x2 JVM zone), Audit CSV `occurredAt` (UTC Instant). No `DateTimeFormatter` in NMS, Ride, Payment, Dispatch, Wallet (so SMS/WhatsApp/push times depend on what producers pass as variables: not verified for the other producers).

### 9.2 Jackson settings per consumer (verified from build files unless noted)
* Boot 3.3.5 (Jackson 2.17.2, present in the local Gradle cache): Ride, Payment, Dispatch, Workflow, Customer. Boot 3.3.4: AdminAPI, matrimonial-api. Boot 4.1.0 (Jackson 3 line, not verified): NMS, UAM, Audit, SearchAPI, Train.
* No `spring.jackson.*` anywhere; Ride has a custom ObjectMapper (JavaTimeModule, timestamps off); UAM `MapperUtils` (JavaTimeModule, timestamps off); Config/Audit/Gateway/Train `findAndRegisterModules()`. Boot default (timestamps off) elsewhere. No `@JsonFormat` and no custom date (de)serializers found in the services scanned.
* Risk 8 check (Ride inbound `scheduledAt`): Ride resolves Jackson 2.17.x. In the 2.17 `LocalDateTimeDeserializer`, a string longer than 10 characters ending in `Z` is accepted only when the mapper is lenient (default true) and then the `Z` is dropped, so the instant is read as local wall-clock with no conversion; an explicit offset such as `+05:30` is not parsed by `ISO_LOCAL_DATE_TIME` and fails with a 400. This is from my knowledge of the 2.x source, not from decompiling the cached jar: unverified. Test it with a contract test before relying on it.

### 9.3 Business-day sites that change if the JVM moves from IST to UTC
Ride (`createdAt`, OTP lock, stale and SOS thresholds `RideService:349,586`, `SosEscalationScheduler:39`); Dispatch (everything on `systemDefaultZone`, driver online-time "today"); Payment (polling and settlement cutoffs, incentive week start, `AdminPayment`, `PaymentLifecycleService`); Customer (suspension, promo validity, admin conversion); NMS (clock, retention cron, broadcast schedule, search fields, receipt time); DriverEarnings (today/week/month); Pricing (night window `LocalTime.now()`, promo validity); Workflow (`TIMESTAMP` through `java.sql.Timestamp`); AdminAPI (about 20 `systemDefault` sites: analytics, finance, proxies); DMS (cron without zone); matrimonial AgeCalculator and MatchingService. Sites already UTC and independent of the flip: Wallet, Audit, Config, Gateway, Train (IST explicit), Location, SearchAPI.
Sites that should use the organization or business zone but use UTC or the JVM zone: Wallet daily limit and period close (UTC days), UAM org-structure "today" and subscription expiry (UTC), Train admin report buckets and report-job default date (UTC vs IST dashboard), matrimonial analytics buckets (UTC), Workflow notification zone (property, not organization).

### 9.4 Server-formatted text list
Ride `ScheduledRideService:226` (raw zone-less ISO into the NMS reminder template; also lifecycle metadata `from/to`), Workflow `TaskNotifier:292` (zone from `workflow.notifications.zone`, default Asia/Kolkata), Customer `InvoiceService:38`, AdminAPI `RideController:70` CSV name (UTC date), Audit CSV (UTC) and file name, Train `AdminReportController:75` and `AdminBookingController:64` (JVM zone), UAM `KeycloakIdentityProviderSyncService:112` (zone-less `LocalDateTime.toString()` into a Keycloak attribute). Train ticket HTML carries only `journeyDate`.

## 10. Full top-risk list
1. Ride scheduled rides: UTC clock vs zone-less local input from the apps (5h30 late).
2. Ride admin from/to window uses UTC against IST-stored `createdAt` (5h30 shift).
3. Payment mixes UTC audit tables and IST business tables; admin readers use `systemDefault`.
4. Dispatch clock `systemDefaultZone` drives offers, sweeps, driver "today".
5. AdminAPI ~20 `systemDefault` sites plus `AdminUserProxyService:245` parsing UAM (UTC) wall-clock as IST (existing 5h30 error on user dates).
6. Payment incentive week and settlement windows on the JVM zone.
7. Strict `LocalDateTime` consumers break on an offset wire form: AdminAPI `RideServiceClient:155` (verified), DriverEarnings `EarningsCalculator:59` and Customer `InvoiceService:98` (silent failures), NMS inbound receipts/broadcast (strict, unverified). Most other AdminAPI parsers fall back to `Instant.parse` (sub-agent report).
7b. Existing mixed-zone writes: AdminAPI `MongoRideAdminSource:164,209` writes `LocalDateTime.now()` into ride documents; NMS `Broadcast.scheduledAt` is an IST wall-clock contract between AdminAPI (`NotificationProxyService:98`) and NMS (`BroadcastDispatchScheduler:43`): both must change zone together or become an Instant.
7c. Onboarding `Instant` fields on zone-less `TIMESTAMP` columns with no `jdbc.time_zone`: stored wall-clock zone depends on Hibernate behaviour (not verified), and `SqlSubmissionAnswerStore` mixes JVM-zone writes with `default now()` (DB session zone).
8. Ride inbound `LocalDateTime scheduledAt` rejects offsets (see 9.2, unverified).
9. Ride reminder passes a raw zone-less string to NMS templates.
10. `Instant` on `timestamp` columns fails `ddl-auto=validate`; converter needed.
11. Workflow `TIMESTAMP` plus `java.sql.Timestamp` JVM-zone dependence (H on flip).
12. DriverEarnings windows vs a zone-less Ride string (H).
13. Pricing night window and promo validity on the JVM zone (H).
14. Platform already mixed: UAM and other no-TZ images are UTC, 14 others IST; UAM wall-clock fields are UTC while the web shows all zone-less values as written (UTC times displayed as if local).
15. SearchSync reads zone-less source columns as UTC (`*_SOURCE_ZONE` unset), so NMS, Customer-type IST sources are indexed 5h30 off; UAM sources are fine only while UAM is UTC.
16. UAM `UamRole` effective window and `DeviceLocationService:92` depend on the JVM zone being UTC (`systemDefault`, `ZoneOffset.UTC`).
17. NMS broadcast `scheduledAt` and retention cron move with the JVM zone.
18. Customer `suspendedUntil` and promo windows on the JVM zone.
19. Wallet, UAM org structure, Train report, matrimonial analytics use UTC days instead of the business zone (correctness, not a flip risk).
20. DMS cron without `zone=` (02:00 JVM becomes 07:30 IST under UTC).
21. matrimonial MySQL profile has no `jdbc.time_zone`; Mongo `LocalDate` DOB at JVM midnight (conditional).

## 11. Per-service ordered backlog (effort, risk)
Phase A, correctness without changing storage (do first):
1. Ride (M, M): decide the `scheduledAt` rule (decision 1), make `ScheduledRideService` and `createdAt` use one clock, fix `InternalAdminRideController` window zone, give the reminder a formatted/zoned variable. Add a `LegacyZone` clock bean (`railcab.time.legacy-zone`, default Asia/Kolkata) in `Rider_ResilientClient` or a small shared module (S).
2. AdminAPI (M, M): one `TolerantDateTimeParser` (accepts zone-less, `Z`, offset, array) replacing the 8 `LocalDateTime.parse` sites; treat UAM zone-less as UTC (verify) instead of `systemDefault`.
3. DriverEarnings (S, L): use the tolerant parser at `EarningsCalculator:59`; explicit zone for windows.
4. SearchSync (S, M): set `*_SOURCE_ZONE` per source (NMS, Customer-like sources Asia/Kolkata; UAM UTC) via env, no code change.
Phase B, explicit clocks, no behaviour change (per service, S each, risk L): Dispatch, Payment, Pricing, Customer, NMS, Workflow, Onboarding, UAM: replace `LocalDateTime.now()` and `Clock.systemDefaultZone()`/`systemDefault()` with an injected `Clock` pinned to the legacy zone for legacy wall-clock columns (same values as today).
Phase C, wire emitter and Instant conversion (M/L each, risk M): opt-in offset serializer for client-facing DTOs only after Phase A parsers ship (Ride, Dispatch, Payment, NMS first, they drive the web screens); then per entity `Instant` with `AttributeConverter<Instant, LocalDateTime>` (legacy zone) on existing `timestamp` columns; Workflow: pass the legacy zone calendar to `Timestamp` calls (M). UAM: decide zone of existing rows (open question) before touching.
Phase D: business-zone corrections (decisions 3 and 5): Wallet day boundaries, UAM org "today" (use `Tenant.timeZone`), Train report buckets, matrimonial analytics buckets, DMS cron `zone=`.
Phase E (L): flip images to UTC only when a repo-wide guard test finds no `LocalDateTime.now()`, `systemDefault()`, `systemDefaultZone()`, zone-less cron, and SearchSync zones are explicit.

## 12. Test strategy
Golden JSON per migrated field (legacy zone-less in, offset out, round trip); converter tests in Asia/Kolkata, UTC, America/New_York, Pacific/Kiritimati, Australia/Lord_Howe (IST has no DST, so DST bugs only show in the other zones); consumer contract tests per row of section 3 (AdminAPI parser accepts `2026-10-18T10:00:00`, `...Z`, `...+05:30`, array); Ride scheduled-ride test for an IST client sending zone-less and offset values; a guard test (ArchUnit or grep) that fails on new `LocalDateTime.now()`/`systemDefault()`; JVM-zone matrix run (`-Duser.timezone` IST and UTC) of each service's time tests before Phase E; slice tests with Testcontainers Postgres for `ddl-auto=validate` with the converter.

## 13. Rollout, rollback, monitoring
Rollout: one service per release in the order of section 11; consumers first (tolerant parsers), producers second, flag `railcab.time.emit-offset=false` default per service then enabled per environment. Rollback: revert the image or flip the flag; no data is rewritten in phases A to D, so rollback is safe. Phase E rollback: restore `TZ`/`-Duser.timezone` in the image (rows written under UTC in the meantime would be 5h30 off, so run phase E in a window and keep the flip reversible only before new rows are written; this is why E comes last).
Monitor: scheduled-ride activation lag (scheduledAt vs activated time), reminder send time, offer expiry counts, payment polling and settlement counts per run, AdminAPI parse failures (log count of tolerant-parser fallbacks), SearchSync rejected records and watermark lag, 400s on `/rides/scheduled`, retention purge counts, audit event gap by hour.

## 14. Decisions needed from the user (max 8)
1. Scheduled-ride input: treat zone-less as legacy IST for now and require/accept an offset going forward (recommended).
2. Single legacy business zone `railcab.time.legacy-zone=Asia/Kolkata` until organizations carry a zone (recommended).
3. Fix the admin ride/driver window 5h30 shift and the `AdminUserProxyService` zone error as bug fixes (recommended: yes, behind tests).
4. `Instant` fields via converter on existing `timestamp` columns, no data migration (recommended).
5. Business-zone semantics for Wallet daily limit/period close, Train report, matrimonial analytics (recommended: organization or IST zone from `Tenant.timeZone`; wallet period close needs finance sign-off).
6. SearchSync source zones: set per source via env now (recommended) vs wait for conversion.
7. Whether UAM rows were ever written under IST (decides if UAM needs a one-off per-range correction; recommended: check created_at vs wall-clock on a few production rows before any UAM change).
8. Flip target and timing for UTC images (recommended: only after Phase D, one service at a time, none before the guard test passes).

## 15. Open questions not answerable from code
Production TZ of each container (orchestrator may set it); which zone wrote existing UAM rows; DB server `TimeZone` and Flyway `DEFAULT CURRENT_TIMESTAMP` columns (Workflow, UAM seed); Jackson 3 behaviour for NMS/UAM/Audit/SearchAPI/Train on offset input (Boot 4.1.0, not verified); Payment `RideDetailsResponse` type; whether the web/Flutter screens that read UAM zone-less times expect UTC or IST; Mongo BSON storage of `LocalDateTime` (JVM-zone conversion by Spring Data, inferred); matrimonial profile column types; Flowable ACT_* tables.


## 16. Stage A.2 delivered (Ride)
Scope: the two verified Ride correctness bugs, with no change to any response format, the storage format, the JVM zone or the Dockerfile. No data migration.

**Verified in code before changing:** (1) `ScheduledRideService` compared `scheduledAt` with `LocalDateTime.now(clock)` where the `ClockConfig` clock was `Clock.systemUTC()`, while `createdAt` was `LocalDateTime.now()` (IST JVM); the Flutter customer app sends `scheduledAt.toIso8601String()` of a local DateTime (no offset, `booking_repository.dart:216`). Confirmed: an IST booking activated, reminded and passed the "in the future" check 5h30 late. (2) `InternalAdminRideController` converted the `from`/`to` `Instant` params with `ZoneOffset.UTC` against `createdAt` (zone-less, written under the IST JVM). Confirmed: windows shifted by 5h30. Columns are `LocalDateTime` on `timestamp` (`scheduled_at`, `created_at`). Risk 8: Jackson 2.17.2 (Boot 3.3.5) drops a trailing `Z` and rejects `+05:30` on a `LocalDateTime`; handled by a field-level deserializer (below).

**What changed**
* `railcab.time.legacy-zone` (`RideTimeProperties`, env `RAILCAB_TIME_LEGACY_ZONE`, default Asia/Kolkata, an invalid id stops startup). The `Clock` bean is now `Clock.system(legacyZone)`; constants in `RideTimeConstants`; conversions in the pure `LegacyZoneTime` helper (package `com.rider.rideservice.time`).
* `ScheduledRideService`: "now" is the clock instant expressed in the legacy zone, used for the future check, the reschedule window, activation, reminder cutoff and the new ride's `createdAt` (same value as before under the IST JVM). The reminder variable `scheduledAt` is still `String.valueOf(LocalDateTime)`, byte-identical.
* Inbound `scheduledAt` on `ScheduleRideRequest` and `RescheduleRideRequest` only (`@JsonDeserialize(LegacyZoneLocalDateTimeDeserializer)`, zone injected through the mapper's `InjectableValues` in `AppConfig`, no global change): zone-less is stored as written, `Z` or an offset is converted to the legacy zone before storing, anything else is left to the stock deserializer (still 400).
* `InternalAdminRideController` list: `from`/`to` are accepted as text; an instant/offset is converted to the legacy zone, a `yyyy-MM-dd` date means that whole legacy-zone day (lower bound 00:00:00, upper bound 23:59:59.999999), zone-less is used as written; garbage is 400. Request and response shape unchanged (AdminAPI keeps sending ISO instants).

**Behaviour change users will see:** scheduled rides now activate and remind at the rider's local time (they were 5h30 late) and a booking in the past in local time is now rejected; admin ride lists and every AdminAPI analytic or finance figure built on `/internal/admin/rides?from&to` now cover the correct IST window, so the numbers move by 5h30 at the window edges (day totals change, and become correct). Finance and operations must be told before release.

**Not touched (same class, different services or not a request-time conversion):** Dispatch `InternalAdminDriverService:55` (`systemDefault`, correct while IST), AdminAPI `ZoneId.systemDefault()` sites, other Ride `LocalDateTime.now()` sites (`RideService`, `SosService`, `ChatService`, `DriverLocationRelayService`, `RideLifecycleLogger`, `SosEscalationScheduler`: IST-JVM wall-clock, unchanged until the JVM zone moves).

**Follow-ups:** the customer app should send an offset (or UTC) for `scheduledAt`; the NMS reminder variable should become a formatted, zoned string (needs a template change); the remaining Ride `LocalDateTime.now()` sites should take the legacy-zone clock before any JVM flip; AdminAPI `RideServiceClient.date` still needs its tolerant parser before Ride emits offsets.


## Stage A.1 delivered: explicit legacy zone per service, UAM zone check, SearchSync source zones

* Property `railcab.time.legacy-zone` (env `RAILCAB_TIME_LEGACY_ZONE`, IANA id, validated; an unknown id stops the start) in a small `time` package of Rider_UAM, Rider_ApiGateway, Rider_ConfigService, Rider_TrainService (default `UTC`) and Rider_NMS, Rider_DMS, Rider_AuditService (default `Asia/Kolkata`, matching their images): `LegacyZoneProperties`, `LegacyZoneConstants`, `LegacyZoneConfiguration`, `LegacyZoneStartupCheck`, identical in every service. Not used by business logic yet; images, JVM zones, wire formats and stored data are unchanged.
* On `ApplicationReadyEvent` the check logs one INFO line (JVM zone, legacy zone, both current offsets) and a WARN `JVM zone X differs from railcab.time.legacy-zone Y: stored zone-less timestamps written by this service are read as Y` when the offsets differ; gauge `railcab.time.legacy_zone.mismatch` (1/0) when a `MeterRegistry` exists. It never fails the start.
* `docs/TIMEZONE_UAM_LEGACY_ZONE_CHECK.md`: read-only Postgres and Mongo procedures to find the zone that wrote UAM's zone-less rows (sessions and refresh tokens against Rider_AuditService events, JWT `iat`, direct row against `date -u`), decision table and what to do with the answer (open question in section 15 and decision 7 in section 14 stay open until someone runs it).
* Rider_SearchSync `searchsync-jobs.yml` defaults: `UAM_SOURCE_ZONE` UTC (unconfirmed, see the check above), `DMS_SOURCE_ZONE` UTC (Instant/timestamptz, zone irrelevant), `NMS_SOURCE_ZONE` now `Asia/Kolkata` (was UTC: `nms_templates` are `TIMESTAMP` written by `LocalDateTime.now()` in an IST image), `MATRIMONY_SOURCE_ZONE` and `MATRIMONY_JVM_ZONE` UTC (Instant-based). Evidence and the "Source zones" table are in `Rider_SearchSync/README.md`; pinned by `ShippedJobZonesTest`. Operational effect: after deploying, NMS template `date1/date2/createdAt` move by 5h30 in the index on the next sync, and the stored incremental watermark was computed under the old UTC reading (reasoned from the design, not tested), so run a FULL sync (or reset the watermark) for `nms-template-*` once before relying on incremental runs; otherwise rows changed in the last 5h30 before the first incremental run could be skipped.
