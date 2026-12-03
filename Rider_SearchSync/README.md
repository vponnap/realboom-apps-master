# Rider_SearchSync

A one-shot batch application (Spring Boot 4.1, Spring Batch 6, Java 21, Gradle) that bulk-syncs the platform's source databases
(MongoDB, PostgreSQL, MySQL and any other JDBC database) into the shared Elasticsearch search index `railcab-search` that
Rider_SearchAPI owns. It writes documents that are indistinguishable from the ones SearchAPI writes from the Redis stream, so
SearchAPI queries and its organization scoping work on them unchanged.

It has no web server, no HTTP endpoint, no `privilege.json` entry and no screen. It is started by a Kubernetes CronJob or
Jenkins, runs, pushes its metrics and exits; the exit code is the result. Design, rules, failure semantics and drift risks:
[docs/DESIGN.md](docs/DESIGN.md).

## Run it

```
java -jar rider-search-sync.jar --job=uam-user-mongo --mode=FULL
java -jar rider-search-sync.jar --job=uam-user-mongo,uam-role-mongo --mode=INCREMENTAL
java -jar rider-search-sync.jar --job=dms-document-mongo --mode=FULL --dry-run
java -jar rider-search-sync.jar --job=uam-user-mongo --mode=DATE_RANGE --from=2026-03-01 --to=2026-04-01
java -jar rider-search-sync.jar --job=uam-user-mongo --mode=RECONCILE            # report only
java -jar rider-search-sync.jar --job=uam-user-mongo --mode=RECONCILE --confirm  # delete, within the safety limits
java -jar rider-search-sync.jar --job=uam-user-mongo --mode=PARITY
java -jar rider-search-sync.jar --list-jobs
```

| Argument | Meaning |
|---|---|
| `--job=a,b` | Job name(s) from the configuration, run one after the other. |
| `--mode=` | `FULL` (default), `INCREMENTAL`, `DATE_RANGE`, `RECONCILE`, `PARITY`. |
| `--dry-run` | Read, transform and validate only. Writes, deletes and advances nothing. Valid with every mode. |
| `--from=` `--to=` | `DATE_RANGE` window, `[from, to)`, an ISO instant or a date (start of day UTC); at most 31 days. |
| `--tenant=<org id>` | Restrict the run to one organization's rows and documents (needs a job with a tenant column). |
| `--confirm` | `RECONCILE` only: really delete. Without it (or with `--dry-run`) reconcile only reports. |
| `--run-key=<key>` | Names the run. Re-launching a FAILED run with the same key resumes it at its last committed chunk. The key is also the run id in the log and in `searchsync_rejected`. |

Exit codes: `0` ok, `1` failed, `2` invalid options or job (nothing read or written), `3` finished with rejected records or missing
documents, `4` safety abort (reconcile over its limit), `5` parity mismatch. `scripts/run-sync.sh` prints what each means;
`ops/jenkins/Jenkinsfile` maps `3` to UNSTABLE.

Every log line carries `[run=<id> job=<name>]`.

## Modes

| Mode | What it does | Rules |
|---|---|---|
| FULL | Upserts every source row. Creates the index only if it is absent (same mapping and default settings as SearchAPI). | Never deletes or recreates an index. Records the first watermark. |
| INCREMENTAL | Upserts rows with `updated-at >= watermark - overlap` (10 minutes). | Needs the stored watermark (run FULL first), an existing index and an index on the updated-at column. The watermark moves only after a clean run. |
| DATE_RANGE | Upserts rows with `updated-at` in `[from, to)`. | Window at most 31 days; refuses to create an index; needs exactly one concrete target index; checks the supporting source index. Does not touch the watermark. |
| RECONCILE | Finds documents of the job's model (and `--tenant`) whose source row is gone and deletes them. | Dry run unless `--confirm`; aborts (exit 4) above `max-deletions` (1000) or above 10% of the scanned documents. Only ever touches the job's own model. |
| PARITY | Compares the first N source rows with what the index holds. | Exit 5 above the tolerance. Use it after a service changes its mapping. |

## Configuration

Everything is under `searchsync.*` (validated at start-up) in `application.properties` and the shipped job files; override with
environment variables, `config/searchsync-local.yml` (not committed) or `--searchsync.*=` arguments.

| Variable | Purpose |
|---|---|
| `ELASTICSEARCH_URL`, `ELASTICSEARCH_USERNAME`, `ELASTICSEARCH_PASSWORD` | Same variables as Rider_SearchAPI. |
| `SEARCH_INDEX_NAME` | Must equal SearchAPI's `railcab.search.index-name` (`railcab-search`). |
| `SEARCHSYNC_DB_URL`, `SEARCHSYNC_DB_USER`, `SEARCHSYNC_DB_PASSWORD` | The persistent PostgreSQL batch metadata database. |
| `SEARCHSYNC_BATCH_SCHEMA` | `always` (default) creates Spring Batch's tables on start; `never` once a DBA owns the schema. |
| `OTLP_METRICS_ENDPOINT`, `SEARCHSYNC_METRICS_ENABLED` | OTLP metrics collector URL; switch export off. |
| `UAM_MONGODB_URI` / `UAM_MONGODB_DATABASE`, `UAM_POSTGRES_URL` / `_USERNAME` / `_PASSWORD` | UAM sources (the same names UAM uses). |
| `DMS_MONGO_URI` / `DMS_MONGO_DATABASE`, `DMS_POSTGRES_JDBC_URL` / `_USERNAME` / `_PASSWORD` | DMS sources. |
| `NMS_MONGO_URI` / `NMS_MONGO_DATABASE`, `NMS_DB_URL` / `NMS_DB_USER` / `NMS_DB_PASSWORD` | NMS sources. |
| `MATRIMONY_MONGODB_URI` / `_DATABASE`, `MATRIMONY_SQL_URL` / `_USERNAME` / `_PASSWORD`, `MATRIMONY_JVM_ZONE` | matrimonial-api sources; the zone is the time zone of that service's JVM (birth dates in MongoDB). |
| `*_SOURCE_ZONE` | Zone used to read `timestamp without time zone` columns; must match the zone the owning service wrote them in. Defaults per source: see "Source zones" below (UAM `UTC` unconfirmed, DMS `UTC`, NMS `Asia/Kolkata`, matrimony `UTC`). |

Secrets come from the environment or a secret store only; a connection whose variable is unset fails only the jobs that use it,
with a message naming it. Give every source a read-only account: the JDBC pools are opened read-only, but the account is the real
protection.

The batch metadata database holds Spring Batch's job and step tables (run history, restart cursors) plus two tables of this
service: `searchsync_watermark` and `searchsync_rejected` (`classpath:db/searchsync-schema.sql`, idempotent, created at start).
PostgreSQL is the default. H2 is allowed only for the `dev` profile (`--spring.profiles.active=dev`, an in-memory database that
loses history and watermarks on exit) and the tests.

### Jobs shipped

| Service | Model | Mongo job | SQL job | Write mode |
|---|---|---|---|---|
| UAM | USER | `uam-user-mongo` | `uam-user-postgres` | MERGE (UAM adds `text9`/`text10` from other tables) |
| UAM | ROLE | `uam-role-mongo` | `uam-role-postgres` | INDEX |
| UAM | TENANT | `uam-tenant-mongo` | `uam-tenant-postgres` | INDEX |
| UAM | APPLICATION | `uam-application-mongo` | `uam-application-postgres` | INDEX |
| UAM | API_CLIENT | `uam-api-client-mongo` | `uam-api-client-postgres` | INDEX |
| UAM | SECURITY_POLICY | `uam-security-policy-mongo` | `uam-security-policy-postgres` | INDEX |
| DMS | DOCUMENT | `dms-document-mongo` | `dms-document-postgres` | INDEX (no updated-at: FULL only) |
| NMS | NOTIFICATION_TEMPLATE | `nms-template-mongo` | `nms-template-sql` | INDEX |
| matrimonial-api | MATRIMONY_PROFILE | `matrimony-profile-mongo` | `matrimony-profile-sql` | INDEX |

Jobs are in `src/main/resources/searchsync-jobs.yml`; each states which service class it ports. UAM's MySQL profile needs
`GROUP_CONCAT` in place of `string_agg` in the two aggregated queries (the jobs file shows how).

### Indexes for incremental runs

INCREMENTAL and DATE_RANGE read ordered by `(updated-at, key)`. A table or collection job checks that an index starts with the
updated-at column and refuses to run without it. Create them once (a DBA task):

```sql
CREATE INDEX idx_uam_users_updated_at ON uam_users (updated_at, id);          -- also the query jobs, which cannot be checked
CREATE INDEX idx_uam_roles_updated_at ON uam_roles (updated_at, id);
CREATE INDEX idx_tenants_updated_at ON tenants (updated_at, id);
CREATE INDEX idx_applications_updated_at ON applications (updated_at, id);
CREATE INDEX idx_api_clients_updated_at ON api_clients (updated_at, id);
CREATE INDEX idx_security_policies_updated_at ON security_policies (updated_at, id);
CREATE INDEX idx_nms_templates_updated_at ON nms_templates (updated_at, id);
CREATE INDEX idx_profiles_updated_at ON profiles (updated_at, id);
```

```js
db.uam_users.createIndex({ "audit.updatedAt": 1, _id: 1 })   // likewise uam_roles, tenants, applications, api_clients, security_policies
db.nms_templates.createIndex({ updatedAt: 1, _id: 1 })
db.profiles.createIndex({ updatedAt: 1, _id: 1 })
```

## Metrics

Pushed over OTLP (`management.otlp.metrics.export.*`, resource attribute `service.name=rider-search-sync`, which is meant to become the
`service_name` label). Tags are only `job`, `model` and (on run metrics) `result`.

| Metric | Type | Meaning |
|---|---|---|
| `searchsync.records.read` | counter | Rows read from the source. |
| `searchsync.records.transformed` | counter | Documents built. |
| `searchsync.records.written` | counter | Documents acknowledged by Elasticsearch. |
| `searchsync.records.rejected` | counter | Records stored in `searchsync_rejected`. |
| `searchsync.records.skipped` | counter | Invalid records Spring Batch skipped. |
| `searchsync.records.without_owner` | counter | Documents of an owner-keyed job written with no owner (for example a platform administrator user). |
| `searchsync.bulk.retried` | counter | Actions re-sent after a 429/503/I-O failure. |
| `searchsync.bulk.latency` | timer | One bulk request. |
| `searchsync.bulk.bytes` | summary | Bytes of one bulk request. |
| `searchsync.reconcile.stale` / `.deleted` | counter | Stale documents found / deleted. |
| `searchsync.watermark.lag` | gauge (s) | Now minus the stored watermark, after a clean run. |
| `searchsync.run.duration` | timer | Whole run, tag `result` (success, failed, invalid, rejected, aborted, mismatch). |
| `searchsync.run.result` | counter | Runs by `result`. |

Final flush: the process lives for seconds or minutes, so the periodic push (every 15 s) would lose the last interval.
Micrometer's `OtlpMeterRegistry.close()` publishes a last interval only for delta temporality, never for the default cumulative
one, and has no public flush. `OtlpFinalFlush` (a `DisposableBean`) therefore calls the registry's `publish()` when the context
closes, and `main` exits through `SpringApplication.exit(...)`, which closes the context before the JVM stops. The collector's
connect and read timeouts (2 s / 5 s) bound the delay when it is unreachable; a failed push is logged and never changes the exit
code. `StartupAndMetricsFlushTest` proves nothing is pushed while running (step set to one hour) and the metrics arrive on close.

## Add an entity, a source or a transformer

* **An entity**: add a `searchsync.jobs.<name>` block (model, ownership, source, fields) to a jobs file. No code. The planner
  refuses a job with an unknown model, a model whose ownership contradicts SearchAPI's scoping, an organization-owned job without
  `source.tenant`, a date slot without `TO_INSTANT`, and so on. Add a golden case to `GoldenCases` / `ReferenceLogic` when the
  entity belongs to a service in this repository.
* **A source type**: implement `SourceReaderFactory` and register it as a Spring bean; the registry discovers it. Use
  `source.type: <your type>` and a connection of that type.
* **A transformer**: implement `ValueTransformer`, register it as a bean, use `transform: CUSTOM` and `custom: <name>`.
* **Another JDBC database**: put its driver jar in `/app/drivers` (the image runs with `-Dloader.path=/app/drivers`; locally
  `SYNC_DRIVERS=./drivers scripts/run-sync.sh ...`) and give the connection its `url`; set `options.driver-class-name` if the
  driver does not self-register.

## Operate

* First load: `--mode=FULL` per job, then schedule `INCREMENTAL` (every 10 minutes), `FULL` nightly for the jobs without an
  updated-at, and a weekly `RECONCILE` report (`ops/k8s/cronjob.yaml`; a manual Job is in `ops/k8s/job-manual.yaml`).
* A FAILED run: find `run=<id>` in the log, read `select * from searchsync_rejected where run_id = '<id>'`, fix the cause and
  launch again with `--run-key=<id>`.
* Rejected records (exit 3) are never silently dropped: the run finished everything else, the watermark did not move, and the
  next run retries them after the cause is fixed. Rows are kept 30 days.
* `RECONCILE` exit 4 means more documents look stale than allowed: check the source connection and filter before raising limits.
* Jenkins: `ops/jenkins/Jenkinsfile` (parameterised) and `scripts/run-sync.sh` (argument whitelist, exit-code messages).

## Build and test

```
./gradlew test      # 208 tests, about 3 minutes (embedded MongoDB and PostgreSQL start once; no Docker)
./gradlew build
docker build -t railcab-search-sync .
```

No Testcontainers: MongoDB (flapdoodle, 7.0.5, the version Rider_AuditService caches) and PostgreSQL (zonky) are native
binaries; Elasticsearch is a local HTTP stub that speaks the few endpoints used, driven by the real Elasticsearch Java client.

## Deviations

Where the build differed from the design text, and what could not be verified here: docs/DESIGN.md section 19.

## Source zones

A `timestamp without time zone` column holds a wall-clock value; the zone that wrote it is the JVM zone of the owning service (its legacy zone, `railcab.time.legacy-zone` in that service). SearchSync reads such a column in the connection's `zone`. Defaults in `searchsync-jobs.yml`, with the evidence:

| Connection | Default | Evidence |
|---|---|---|
| `uam-postgres` (`UAM_SOURCE_ZONE`) | `UTC`, UNCONFIRMED | UAM columns are `timestamp(6)` written by `LocalDateTime.now()`. UAM's image (`eclipse-temurin:21-jre-alpine`) pins no zone, so the JVM is UTC unless the orchestrator sets `TZ` (not verifiable from the repo). Confirm with `docs/TIMEZONE_UAM_LEGACY_ZONE_CHECK.md` in the monorepo root and set `UAM_SOURCE_ZONE` and UAM's `RAILCAB_TIME_LEGACY_ZONE` to the result. |
| `dms-postgres` (`DMS_SOURCE_ZONE`) | `UTC` (zone irrelevant) | `dms_documents` fields are `java.time.Instant` (`createdAt`, `retentionUntil`, ...) and the schema is created by Hibernate (`hbm2ddl=update`), which maps `Instant` to `timestamp with time zone`; the driver returns the right moment whatever the zone. DMS's image pins IST, which does not matter here. Re-check if a DBA created the table by hand with `timestamp`. |
| `nms-sql` (`NMS_SOURCE_ZONE`) | `Asia/Kolkata` | `nms_templates.created_at/updated_at` are `TIMESTAMP` (Flyway V1), mapped to `LocalDateTime` and set with `LocalDateTime.now()` (`TemplateService`), in an image pinned to `Asia/Kolkata` (`ENV TZ` and `-Duser.timezone`). Before this change the default `UTC` indexed them 5h30 off. |
| `matrimony-sql` (`MATRIMONY_SOURCE_ZONE`) | `UTC` | `profiles.created_at/updated_at` are `Instant`; the PostgreSQL profile sets `hibernate.jdbc.time_zone=UTC` (`application-postgresql.properties`). The MySQL profile (`datetime(6)`) has no `jdbc.time_zone`, so values follow the matrimonial-api JVM zone, UTC in its image (not verified at runtime). `date_of_birth` is a `LocalDate` (no zone involved). |
| `MATRIMONY_JVM_ZONE` (Mongo birth date) | `UTC` | Spring Data Mongo stores `dateOfBirth` as midnight in the JVM zone of matrimonial-api, whose image pins none. Unchanged. |

Mongo sources need no zone: BSON dates are real instants. The tests (`JobParityGoldenTest`, `ShippedJobsValidationTest`, `ShippedJobZonesTest`) pin these defaults, so a change must be deliberate.
