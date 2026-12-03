# Best Ride performance report

**Date:** 2026-11-02
**Scope:** all Rider services, the API gateway, and the parts of the customer and driver apps that drive backend load.
**Evidence:** code, configuration and migrations were read. Nothing was load-tested and no production metrics were available, so impact ratings are reasoned, not measured. Line numbers are as of commit `c643fe61`.

## Summary

Do not remove Kafka or Redis. Neither is the bottleneck: requests do not wait on Kafka, and Redis is the only store for live driver locations.

The largest limits are:

1. Events leave the database one at a time, at about 4 events per second.
2. Services run with very small CPU and JVM settings.
3. Network calls are made while database transactions are open, against a pool of 5 connections.
4. Driver matching makes Redis calls one at a time, and some background sweeps grow with history.

Most of the top fixes are small. Measure first (see [Measure before and after](#measure-before-and-after)) so each change can be proved.

## Current settings

| Setting | Value |
|---|---|
| Virtual threads | On everywhere except SearchAPI |
| Hikari pool (default) | 5: Ride, Dispatch, Customer, Payment, Earnings, Pricing, Onboarding, Workflow, NMS. 10: Wallet, Franchise. 20: Reports, IMS |
| Production CPU | Ride 0.5; gateway 1.0 |
| JVM (15 of 26 Dockerfiles) | `ActiveProcessorCount=1`, `UseSerialGC`, `TieredStopAtLevel=1` (no C2 compiler) |
| Ride, Dispatch outbox | Polls every 250 ms, sends 1 row |
| Kafka | Listener concurrency 1, 3 partitions, replication 1 (NMS: 6 partitions, replication 3 in production) |
| Client calls | Call timeout 3 s, bulkhead 25, attempts 2-3 |
| Gateway retry | 2 retries on GET |

## Priority findings

| # | Problem | Where | Fix | Impact | Effort | Risk |
|---|---|---|---|---|---|---|
| 1 | The outbox sends 1 event per 250 ms, about 4 events/s. At about 17 events per ride, Ride sustains roughly 14 rides a minute, and new rides queue behind everything else. A transaction stays open during the Kafka send (up to 10 s). | `Rider_RideService/.../events/DurableEventOutbox.java:41-57`; same in Dispatch and Payment | Send batches of about 200, keeping the per-ride ordering check. Keep the batch time under `lockAtMostFor`. | High | S | Medium (ordering on partial failure) |
| 2 | Ride has 0.5 CPU in production, and the JVM runs without C2. | `Rider_RideService/Dockerfile:26-33`; Production Ride Jenkinsfile line 21 | Load-test without `TieredStopAtLevel=1`, and with 1 CPU on Ride, Dispatch and Location. | High (to measure) | S | Medium (memory use rises) |
| 3 | Accepting a ride makes 3 calls to Ride while holding a connection and row locks. Worst case is about 27 s, on a pool of 5. | `Rider_DispatchService/.../dispatch/service/DispatchService.java:87-89,276-317`; `RideCreatedEventConsumer.java:22` | Do reads before the transaction. Split accept into claim transaction, remote calls, finish transaction, with compensation. | High | L | High (rollback behaviour) |
| 4 | Matching calls Redis once per H3 cell (127, 331 or 1027 for 5, 10, 20 km), once per driver, and again inside the sort comparator. No candidate limit is passed. | `DispatchRanker.java:32`; `DispatchService.java:578-590`; `RedisH3GeoIndex.java:57-58`; `DriverLocationService.java:119-120` | Pipeline or MGET, calculate scores before sorting, pass a limit, use a coarser H3 level for wide searches. | High | M | Low |
| 5 | The offer sweep runs every 10 s and loads all old `OFFERED` rows, with one query per row, in one transaction. | `OfferTimeoutService.java:83-125` | Use a recent window with an anti-join, add the index below, filter due searches in SQL. | High | M | Low |
| 6 | Every online driver, even idle, causes a database read every 5 s. The relay then reads the ride again. | `Rider_DriverApp/lib/core/location/location_task_handler.dart:93-105`; `DriverLocationRelayService.java:78` | App keeps the ride id from ride events. Server caches ride to driver and status for 5-10 s, cleared on lifecycle change. | High | M | Low |
| 7 | Routing fetches full geometry when only distance and time are needed. The default host is the public OSRM demo. Inner timeouts (5-10 s) exceed the caller's 3 s. Maps circuit-breaker properties exist but no breaker is wired. | `OsrmRouteProvider.java:41`; `AbstractRouteProvider.java:31` | Use `overview=false`, your own OSRM host, aligned timeouts, wired breakers, and a Redis route cache with rounded coordinates and a 10-minute TTL. | Medium-high | S | Low |
| 8 | The admin dashboard pages through all ride history, 100 at a time, to count today's rides. | `Rider_AdminAPI/.../analytics/service/AnalyticsService.java:79,90` | Add an aggregate endpoint on Ride and a short cache. | High | M | Low |
| 9 | Payment polling holds one transaction across an unbounded list and sequential gateway calls. It pins 1 of 5 connections, and a run past 5 minutes can overlap. | `PaymentStatusPollingService.java:63,139` | Bounded page, one transaction per payment, gateway call outside it, capped concurrency. | High | M | Medium (money state) |
| 10 | The wallet settlement job uses `fixedDelay`, so a slow wallet run can stall that instance's event sending. | `RideWalletSettlementScheduler.java:15` | Use `fixedRate`; ShedLock already prevents overlap. | High | S | Low |
| 11 | Gateway HTTP client settings use an old property name and are ignored. Connect and response timeouts do nothing, and the pool has no idle or lifetime limit. | `Rider_ApiGateway/.../application.properties:34-35,148-151` | Rename to `spring.cloud.gateway.server.webflux.httpclient.*`. The mTLS keys move too. | High | S | Low |
| 12 | One failed call can become 12-18 attempts across services. Gateway retry also covers every GET 5xx, including the fallback's 503. | `RouteConfig.java:972-981`; `ResilientCaller.java:78` | Retry at one layer, clear the retry series, pass a deadline header. | High during outages | M | Medium |
| 13 | Role cache misses run duplicate queries under load. | `RolePrivilegeCacheService.java:46-53` | Use a `LoadingCache` with `refreshAfterWrite`. | High for p99 | S | Low |
| 14 | Dispatch consumers process one message at a time. | `RideCreatedEventConsumer.java:23` | Raise concurrency to 3, only after findings 3 and 4. | Medium-high | S | Medium (pool pressure) |

## Other findings

### Ride, Dispatch, Location, Pricing

- **Location pings:** 11-12 Redis commands every 5 s per driver (`LocationFilterService.java:47,88-93`, `RedisH3GeoIndex.java:31-38`, `RedisDriverLocationRepository.java:22-33`). Use one Lua script.
- **Live updates:** the Redis listener has no executor set, and every instance parses every message, with repeated JSON work (`RedisConfig.java:79-85`, `WebSocketRelayListener.java:40-42`). Use a bounded executor, skip when there are no local subscribers, and forward the raw JSON.
- **Ride lock:** Redis round trips happen while a connection is held, and the lock is released before commit, so it does not protect the commit (`RideService.java:255,393,621`). Lock outside the transaction, or remove it and rely on `@Version` and unique indexes.
- **Wallet settlement retries:** runs are sequential and oldest first, so 50 retrying rides can hold back newer ones for up to 48 hours (`RideWalletSettlementService.java:48-52`). Add `next_attempt_at`, then bounded parallel calls. The idempotency key already makes this safe.
- **Fare estimates:** configuration is read uncached, and the app requests one vehicle type at a time (`FareCalculationService.java:160`, `booking_repository.dart:135-137`). Use a 30-60 s cache per organization, and `Future.wait` or a batch endpoint. Never cache promo usage.
- **Lifecycle consumer:** each releasing status calls Ride inside a transaction (`RideLifecycleEventConsumer.java:47,65`). Put `driverId` in the event.
- **Lifecycle logger:** loads the full ride history per event (`RideLifecycleLogger.java:48,89`). Query only the last row.

### Gateway and login

- **JWT:** parsed about 6 times per request (`HmacJwtAuthProvider.java:169-194`). Parse once and cache the key.
- **Privilege matching:** a linear scan over 1,043 entries, filtered by method and service first (`PrivilegeBasedAccessFilter.java:207`). Index by service and method. Low-medium impact.
- **Audit capture:** asynchronous, so a slow audit service causes dropped events, not slower requests. Driver pings are captured every 5 s (`AuditEventPublisher.java:81`, `AuditEventQueue.java:45`). Excluding location paths needs compliance approval.
- **Audit ingest:** row by row with identity ids (`AuditEventJpaAdapter.java:63-70,88-97`). Use sequence ids, batching, and bulk `ON CONFLICT DO NOTHING`.
- **Login:** bcrypt strength 11 on a pool the size of the CPU count, giving about 8 logins/s against a global limit of 10 (`PasswordService.java:72-76`). Reserve a core and set the limit to 8.

### Customer, Payment, Wallet, Earnings, Admin, NMS

- **Payment outbox:** same 4 events/s limit, and it has no ShedLock, so the limit is per instance (`Rider_PaymentService/.../events/DurableEventOutbox.java:35`).
- **Wallet contention:** consume, settlement, capture, refund and offline collection lock `SYS_APP_REVENUE`, per organization and app. Accounts are locked in id order, so a revenue lock can be held while waiting on a busy customer wallet (`PostingService.java:347,376-377,433,529,949`). Lock party accounts first, then system accounts, and skip the revenue lock on zero-fee settlements. Deferred system balances would help more but need a reconciliation redesign.
- **Wallet lock timeout:** `SET LOCAL` runs once per account (`AccountJpaAdapter.java:63`). Set it once.
- **Wallet lots:** all open lots load under lock, and each wallet ride adds a lot for the driver (`CreditLotJpaRepository.java:15`). Fetch only until the amount is covered.
- **Earnings:** the same 500-ride page is fetched twice per request (`DriverEarningsService.java:36,54`). Reuse it, then add a date-range sum endpoint on Ride.
- **Driver performance:** three independent sequential calls (`DriverEarningsService.java:80-85`). Run in parallel on virtual threads.
- **Admin:** per-vendor and per-status counts (`AnalyticsService.java:289,315`), full tables filtered in memory (`FinanceService.java:76-83,181-185,231`), `findAll` for expiries (`VehicleService.java:90`). Use grouped and filtered SQL.
- **Remote calls in transactions:** `CustomerService.java:303,361`, `OnboardingSubmissionService.java:135,201,233`. Move them before the transaction.
- **Broadcasts:** sequential, with no lock, so a restart or second instance resends (`BroadcastDispatchScheduler.java:43-57`). Use persisted per-recipient work with bounded concurrency.
- **Offers:** one usage count per promo plus an EAGER collection (`OfferService.java:33`, `PromoCodeEntity.java:64`). Batch with GROUP BY.
- **DMS:** whole files are read to check a sample or digest (`BasicScanProvider.java:24`, `DocumentValidationService.java:159`). Stream them.
- **Reports:** files are fully buffered (`ReportFileGeneratorImpl.java:314`, `XLSXGenerator.java:164`). Stream to a temp file.
- **Unpaged lists:** `RatingController.java:41`, `SupportController.java:41`, `InternalAdminRatingController.java:24`. Adding paging changes the API for clients.

Already healthy: open-in-view is off in the audited services (unset in NMS), SearchAPI caps page size, and Payment sends NMS notifications through the outbox.

## Threads, async and CompletableFuture

**Keep as is:** `.block()` in `ResilientCaller` is bounded and parks virtual threads. No service needs a move to reactive code.

**Run in parallel:**

- `getDriverPerformance`
- Fare estimates per vehicle type (in the app)
- Payment status polling, after each payment has its own transaction
- Wallet settlements, with a concurrency cap

**Use batching, not threads:** Redis work in matching and pings, and outbox sends.

**Async does not help:** route before pricing at ride creation, and the read, claim, assign and accept order at acceptance. Each step needs the previous result.

**Keep synchronous or durable:**

- Wallet postings, including journal, lots and commission
- Payment state changes, capture and refunds
- Payout validation
- Outbox writes, which stay in the business transaction
- Lifecycle audit rows and payment results
- Onboarding provisioning
- Welcome-credit date marking, which must follow the grant

Fire-and-forget is acceptable only for location relays and WebSocket hints, where REST remains the source of truth.

**Connection pool:** do not raise it yet. Virtual threads and bulkhead 25 can exceed a pool of 5, but fix findings 3 and 6 first, then size from `hikaricp_connections_pending`.

**Pinning:** `RideSignalingService.java:95` holds `synchronized` around a socket send. Check with JFR `jdk.VirtualThreadPinned`.

## Kafka

| Topic | Flow | If removed | Decision |
|---|---|---|---|
| `ride-created` | Ride to Dispatch | No search starts | Keep. Could become a relay to HTTP, with no speed gain |
| `ride-lifecycle` | Ride to Dispatch | Drivers stay busy | Keep |
| `ride-payment-results` | Payment to Ride | Payment state stalls | Keep; must not be lost |
| `railcab-notification-events` | Ride, Dispatch, Payment to NMS | Async notifications stop | Keep; buffers slow providers |
| `wallet-journal-posted` | Wallet to nobody | Nothing today | Can be turned off with `relay-enabled=false` |

No service consumes its own events. Nothing reads the dead-letter topics, so failed events currently go unnoticed.

## Redis

| Service | Use | If Redis is down | Decision |
|---|---|---|---|
| Location | Only store for driver locations | No pings, no dispatch | Keep; use Lua and pipelining |
| Ride, Dispatch | Live updates and offers | Live updates stop; REST works | Keep |
| Dispatch | Driver cache, availability marker, scores | Dispatch fails | Keep; check whether idle drivers lose the 6-hour marker |
| Ride | Idempotency, 24 hours | Requests with the key fail | Keep, or move to Postgres |
| Ride | Ride lock, 10 s | Transitions fail | Can go, see above |
| Gateway | Rate limits | Expected to allow traffic (verify) | Keep |
| SearchAPI | Rate limit, non-atomic | Uncaught error | Fix |
| UAM, NMS, DMS, Reports | Search stream, no length limit found | Events dropped | Fix with `MAXLEN` or use the outbox |
| Reports | Cache, some entries with no TTL | Cache degraded | Fix TTL, or use local memory |
| Config | Pub/sub with no subscriber | Nothing | Remove |

## Serialization and compression

- **Formats:** JSON is fine. Payloads are small, Java serialization is not used in Redis or Kafka, and binary formats are not worth the cost.
- **Compression:** only Audit, Config, Franchise and Train set `server.compression`. The tracked nginx config has no gzip (`Devops/Jenkins-files/realboom/nginx-ops-pasupukumkuma.conf:87`). Check the server's own `nginx.conf`, then enable gzip in nginx with `gzip_proxied any` and JSON types, so the gateway does not have to inflate bodies.
- **Repeated work:**
  - Location relay makes 5 JSON passes per update (`WebSocketRelayPublisher.java:52-53`).
  - Dispatch parses a full driver for each candidate to read `tenantId` (`DispatchService.java:579`).
  - NMS parses each message twice (`NotificationKafkaConsumer.java:75-77`).
- **EAGER collections to review:** `UamUserEntity.java:120`, `FareConfigEntity.java:41`, `PromoCodeEntity.java:74`, `BroadcastEntity.java:63,73`.

## Database indexes

Run with `CONCURRENTLY`, outside Flyway transactions.

### Confirmed missing

```sql
-- Dispatch
CREATE INDEX CONCURRENTLY idx_drivers_phone ON drivers(phone_number);
CREATE INDEX CONCURRENTLY idx_drre_type_created ON driver_ride_request_events(event_type, created_at);

-- Payment
CREATE INDEX CONCURRENTLY idx_payments_status_updated ON payments(status, updated_at);
CREATE INDEX CONCURRENTLY idx_payments_status_gateway ON payments(status, gateway);
CREATE INDEX CONCURRENTLY idx_payments_created ON payments(created_at DESC, internal_payment_id DESC);
CREATE INDEX CONCURRENTLY idx_topup_status_gateway ON wallet_topup_sessions(status, gateway);
CREATE INDEX CONCURRENTLY idx_wtx_legacy_refund ON wallet_transactions(reference_id)
    WHERE source = 'REFUND' AND idempotency_key IS NULL;

-- UAM
CREATE INDEX CONCURRENTLY idx_user_sessions_user ON user_sessions(user_id, active);
CREATE INDEX CONCURRENTLY idx_audit_tenant_created ON audit_logs(tenant_id, created_at DESC);
CREATE INDEX CONCURRENTLY idx_audit_user_created ON audit_logs(user_id, created_at DESC);
CREATE INDEX CONCURRENTLY idx_audit_entity ON audit_logs(entity_type, entity_id);
CREATE INDEX CONCURRENTLY idx_password_history_user ON password_history(user_id);
CREATE INDEX CONCURRENTLY idx_uam_users_tenant_created ON uam_users(tenant_id, created_at DESC);
CREATE INDEX CONCURRENTLY idx_uam_user_roles_role ON uam_user_roles(role_code, user_id);

-- NMS, Postgres mode only (the production persistence mode was not confirmed)
CREATE INDEX CONCURRENTLY idx_nms_log_corr ON nms_logs(correlation_id);
CREATE INDEX CONCURRENTLY idx_nms_log_event ON nms_logs(event);
CREATE INDEX CONCURRENTLY idx_nms_log_channel ON nms_logs(channel, success);
CREATE INDEX CONCURRENTLY idx_nms_msg_corr ON nms_messages(correlation_id);
CREATE INDEX CONCURRENTLY idx_nms_msg_status ON nms_messages(status);
CREATE INDEX CONCURRENTLY idx_nms_attempt_log ON nms_delivery_attempts(log_id);
CREATE INDEX CONCURRENTLY idx_nms_inapp_unread ON nms_in_app_notifications(user_id, created_at DESC) WHERE read = false;
```

### Confirm with EXPLAIN on real data first

```sql
CREATE INDEX CONCURRENTLY idx_outbox_due ON integration_outbox(id) WHERE published_at IS NULL;
CREATE INDEX CONCURRENTLY idx_customers_status ON customers(status);
CREATE INDEX CONCURRENTLY idx_payments_tenant_created ON payments(tenant_id, created_at DESC);
CREATE INDEX CONCURRENTLY idx_org_employee_prefix ON org_employee(tenant_id, lower(full_name) text_pattern_ops);

-- For unanchored %x% search
CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE INDEX CONCURRENTLY idx_customers_trgm ON customers
    USING gin (lower(name) gin_trgm_ops, lower(phone_number) gin_trgm_ops, lower(email) gin_trgm_ops);
CREATE INDEX CONCURRENTLY idx_drivers_trgm ON drivers
    USING gin (lower(name) gin_trgm_ops, lower(phone_number) gin_trgm_ops, lower(vehicle_number) gin_trgm_ops, lower(email) gin_trgm_ops);
```

Also confirm that `idx_ride_requests_wallet_settlement` (Ride V9) is used. The query compares `lower(:paymentMethod)`, which may not match the partial index condition (`JpaRideRequestRepository.java:47`). If it does not, pass the lowercase literal.

### Other database issues

- **Tenant filter:** `tenant_id = ? OR tenant_id IS NULL` (`TenantSpecifications.java:27`, also NMS and UAM) stops `(tenant_id, created_at DESC)` serving sorted lists. Backfill tenants, then drop the `OR`.
- **Possibly redundant indexes (confirm with `pg_stat_user_indexes`):** `idx_driver_incentives_driver_id`, and the driver, customer and tenant indexes on `trip_history`.
- **No cleanup job found:** `integration_outbox`, `integration_inbox`, `wallet_outbox`, `driver_ride_request_events`, `ride_lifecycle_entries`, `payment_gateway_calls`, `payment_webhook_events`, `audit_logs`, `user_sessions`, `nms_in_app_notifications`. Add retention. Partition the wallet ledger rather than purge it, because it is a financial record.
- **Admin lists:** COUNT plus OFFSET on every page (`InternalAdminRideController.java:70-73`). Use keyset paging on large tables.

## Bugs found during the review

- **Driver earnings:** all-time earnings stop at 500 rides, so `availableForPayout` is understated for long-serving drivers (`EarningsCalculator.java:83`, `DriverPayoutService.java:44`). Fixing this changes payable amounts.
- **Deactivated users:** UAM tokens skip the status check, so deactivated users keep access until the token expires, up to 60 minutes (`HmacJwtAuthProvider.java:154-157`). Confirm whether this is intended.
- **Audit batcher (unconfirmed):** `AuditBatcher.java:116-123` catches only `RuntimeException`. A stack overflow in the `PAIR` regex (`AuditConstants.java:24`) on a long string could stop audit sending. Test with a 16 KB string value.

## Recommended order

1. **Measure:** add the dashboards below and record a baseline.
2. **Quick, low risk:** findings 1, 10, 11, 13, gzip, confirmed indexes, and `overview=false`.
3. **Load-test:** finding 2.
4. **Medium:** findings 4, 5, 6, 8, 9, the Redis Lua script, and the Ride-side retry and wallet locking changes.
5. **Later, needs design:** findings 3 and 12, data retention, tenant backfill, and deferred wallet balances.

## Measure before and after

- Outbox backlog age and Kafka consumer lag
- `hikaricp_connections_pending` and connection acquire time
- p50 and p99 for fare estimate, ride creation, accept and ping
- Time from ride creation to first driver offer
- Redis time per ping, and per matching round
- Postgres lock waits, and wallet `BUSY` rate per app
- Payment poller run time against the 5-minute limit
- Gateway audit `queue.dropped`
- Response sizes before and after gzip
- Table sizes and `EXPLAIN` for the items above
- C1 against C2 under load, and JFR `jdk.VirtualThreadPinned`
