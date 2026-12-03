# Migration status (resume checklist)

Source: 2026_RailCab_ReportAPI (read-only). Target: Rider_ReportService. Port chosen: 9122 (9120 = matrimony api, 9121 = wallet).

- [x] Source surveyed; sibling conventions read (DMS GatewayAuthFilter, gateway headers X-User-Id/X-User-Role/X-User-Roles/X-Tenant-Id/X-User-Elevated/X-Gateway-Token)
- [x] Sources, tests, docs copied (keystoreDB.pkcs12 NOT copied, target/build excluded)
- [x] build.gradle / settings.gradle / wrapper (8.14.3) written
- [ ] Baseline compile of copied code
- [ ] Rename Toucan references, base path /api/reports/v1 -> /api/v1/reports
- [ ] Auth removal + gateway-trust filter + report ACL rule
- [ ] Tenant isolation (domain, adapters mongo+jpa, async propagation) + tests
- [ ] Properties externalised (secrets)
- [ ] Dockerfile, Jenkinsfile, k8s, README, .gitignore
- [ ] Gateway route (disabled) + tests
- [ ] PRIVILEGES_PROPOSAL.md, SECRETS_TO_ROTATE.md, MIGRATION.md
- [ ] Quality gates

## Progress notes (baseline)
- DONE: baseline compile of copied source OK (Gradle 8.14.3, Boot 3.4.6); security replaced (GatewayAuthFilter, ReportsPrincipal, SecurityConfig, ReportAccessScopeService, ES access filter + tenant filter); old auth classes + uam package deleted; paths renamed to /api/v1/reports/**; Dockerfile, k8s, Jenkinsfile, .gitignore written; tenant package (TenantContext, TenantOwned, TenantConstants, TenantContextTaskDecorator) written.
- TODO baseline: fix compile after security removal (WebSocket interceptor/config, ChatWebSocketController, NotificationController/Service tenant topics, AuditLoggingInterceptor, AESUtil legacy key externalisation, LogoUpload, JwtClaimExtractor refs), add ownerTenantId to models+JPA entities+adapters, Mongo template tenant scoping (Core/ReportsMongoTemplate), cache keys, async executors decorator, properties rewrite, tests port, gateway route, docs.

## PHASE 2 (user instruction, AFTER baseline gates pass; report baseline first)
Use platform services behind switches railcab.reports.integration.<dms|nms|uam|search|audit>.mode=PLATFORM|LEGACY (port + 2 adapters, validated property, default PLATFORM in platform profiles, keep legacy adapters, list removal candidates). Calls via Rider_ResilientClient ResilientCaller, correlation id + X-Tenant-Id, service token (see Onboarding DmsClient, matrimonial DmsClient, NMS/Workflow clients).
1 DMS: upload generated files (POST /api/v1/dms/documents category `reports`), keep doc id on job/metadata, downloads via DMS download-url/token; keep S3/SFTP/email customer delivery; legacy read-compat.
2 NMS: platform notifications via /api/v1/nms/notify with origin fields; add REPORT_* events + default templates; check attachment support (if none: link via DMS; attachment email delivery stays legacy SMTP).
3 UAM: user/org lookup via UAM internal endpoints, never store users.
4 AUDIT: domain events via DB outbox mirroring Rider_DMS centralaudit; keep local audit log dual write; property for read-side switch.
5 SEARCH: inventory ES usage; SearchIndexable + redis stream publisher; SearchAPI SearchModel + SearchSync contract; endpoints delegate to SearchAPI only if same response shape else keep legacy.
6 tests per integration; run suites of every touched service. 7 docs/PLATFORM_INTEGRATION.md.

## ADDITIONAL BASELINE REQUIREMENT (user): DB-agnostic persistence
Mongo default + `railcab.reports.persistence.type=jpa` (PostgreSQL primary, jdbc:postgresql default; MySQL only if free). (1) inventory ALL @Document classes vs JPA entity+adapter, gaps in MIGRATION.md; (2) close gaps: every repository port has both adapters, identical behaviour (ordering, paging, filters incl tenant, unique/idempotency, optimistic locking), JSON in jsonb; (3) jpa profile defaults postgres, REPORTS_DB_URL/USER/PASSWORD (no default pwd), Hikari like UAM application-postgres.properties; (4) Flyway V1__ migrations, ddl-auto=validate, indexes (tenant leading), unique keys mirroring Mongo; (5) abstract repository contract test on BOTH adapters (embedded Mongo + embedded Postgres as Rider_AuditService AbstractAuditModeTest), plus Flyway migration test; (6) doc Mongo->Postgres data move; (7) report table port/mongo/jpa/contract test, migration files, counts. Phase-2 audit outbox also needs both adapters.

## STATUS SNAPSHOT (verified on disk, compileJava green)
DONE: scaffold+build.gradle; sources/docs/tests copied (keystore excluded); renames + /api/v1/reports paths; Dockerfile, ops/k8s, ops/jenkins/Jenkinsfile, .gitignore; security (GatewayAuthFilter, ReportsPrincipal, SecurityConfig, ReportAccessScopeService fail-closed policy, ES access+tenant filter, WebSocket interceptor per-tenant topics); old Keycloak/JWT/UAM code deleted; AES legacy key externalised; LogoUpload opt-in; tenant package (TenantContext, TenantSweeper, TenantDirectory mongo/jpa, TenantScopedMongoTemplate wired in MongoConfigurations, Hibernate resolver); ownerTenantId on Mongo models + JPA entities (@TenantId); workers/schedulers swept per tenant; ReportRedisService now cache-only tenant-keyed; @Cacheable keys tenant-aware; ES docs carry ownerTenantId.
PARTIAL: archival (hot/archive templates scoped, cold manifest not); global search (indexer/service still raw Mongo); ReportLockService (raw Mongo, no tenant prefix, no JPA).
NOT DONE: JPA parity (jsonb, Flyway, validate, new ports lock/globalsearch/searchconfig, ES sync hooks), properties rewrite (application*.properties still the copied originals WITH SECRETS - must be replaced), tests port + new tests, gateway route + tests, PRIVILEGES_PROPOSAL, SECRETS_TO_ROTATE, MIGRATION.md, README, quality gates, then phase 2.

## Batch notes
- properties rewritten (no secrets), profiles dev/jpa/vault, V1__reports_schema.sql, jsonb via @JdbcTypeCode, ports+adapters for lock/global-search/search-config, existing tests compile & mostly green (ArchitectureRules fixed). NEXT: JpaModeContextTest (embedded PG) to find bean gaps in jpa mode, then contract tests, Mongo-mode context test.
