# Rider_SearchSync - design

Status: implemented in this module. This document was written before the code; where the implementation had to
deviate, the deviation is listed in section 19.

## 1. Goals and non-goals

Goals

- Bulk-load (and keep reconciled) the platform's single Elasticsearch search index (`railcab-search`, owned by
  Rider_SearchAPI) from the databases that are the source of truth: MongoDB, PostgreSQL, MySQL and any other JDBC
  database.
- Fill the gaps of the event path. Services publish index events to the Redis stream after a save; anything saved
  before search ran, while Redis was down, or deleted without an event is missing or stale. Each service has a
  `SearchReindexService` that re-publishes through Redis one record at a time; this module writes directly and in
  bulk, restartably, with a measurable result.
- Be config-driven: adding an entity is configuration (plus at most one registered transformer), never a new module.
- Write documents that are indistinguishable from the ones Rider_SearchAPI writes: same index, id scheme, field names
  and types, mapping, tenant field, so SearchAPI queries and its tenant scoping behave identically on them.

Non-goals

- No HTTP endpoint, no screen, no `privilege.json` entry. It is a one-shot process (Kubernetes CronJob / Jenkins).
  An ops-triggerable API (start a run, see a run) is listed as follow-up in section 18.
- It does not replace the event path. Real time stays with Redis and SearchAPI.
- It does not do zero-downtime rebuild into a new index (section 12).

## 2. Context: what SearchAPI stores (read from Rider_SearchAPI, the contract this module must keep)

| Aspect | SearchAPI behaviour | Where |
|---|---|---|
| Index | `railcab-search` (`railcab.search.index-name`), one index for all models | `ElasticsearchDocument` `@Document(indexName=...)` |
| Document id | `model.toLowerCase() + ":" + modelKey` e.g. `user:6620...` | `SearchIndexService.compositeId`, `ElasticsearchSearchIndexProvider.compositeId` |
| Shape | EAV slots: `ownerKey`, `text1..15` (text + `.keyword` sub-field), `amount1..5` (double), `number1..5` (long), `date1..5`, `datetime1..5`, `createdAt`, `updatedAt` (date), plus `model`, `modelKey` (keyword) | `ElasticsearchDocument`, `SearchDocument` |
| Built from | the slot-keyed map a service published (`getSearchIndexFields()`): `createdAt` from the payload or now, `updatedAt` now, numbers/dates coerced | `SearchDocumentAssembler` |
| Tenant | `ownerKey` = organization id for organization-owned models; filter `ownerKey == caller tenant` (OWN) or `ownerKey == tenant OR ownerKey empty` (OWN_OR_SHARED) | `TenantScopedSearch`, `TenantScopingProperties` |
| Upsert | `elasticsearchOperations.save(entity)` = index (full replace) by id | `ElasticsearchSearchIndexProvider.index` |
| Delete | `elasticsearchOperations.delete(id)` | `ElasticsearchSearchIndexProvider.delete` |
| Index creation | `indexOps.createWithMapping()` when absent (mapping from the annotations, default settings) | `ensureIndexExists` |

The Spring Data converter also writes a `_class` type hint (the fully qualified name of the stored class) and the `id` into each
document; both are part of what SearchAPI stores.

Consequences for this module:

1. The stored JSON is produced by the same Spring Data Elasticsearch converter from an annotated class that is a copy
   of `ElasticsearchDocument` (adapter `ElasticsearchStoredDocument`). A test (`SearchApiContractTest`) compares that
   class's field list and annotations with the sibling source file in the monorepo and fails when they drift. The class carries
   `@TypeAlias("com.railcab.search.provider.elasticsearch.ElasticsearchDocument")`, so the `_class` it writes is SearchAPI's own
   class name (otherwise it would name a class SearchAPI does not have); the contract test checks the alias against the package of
   the sibling source.
2. The slot map is turned into a document by a port of `SearchDocumentAssembler` (`SlotDocumentAssembler`), including
   its coercions. A test pins its behaviour with the same inputs.
3. Ids use `model.toLowerCase(Locale.ROOT) + ":" + key`. (The reference module in `tou-backend` used `model-key`; this
   platform's scheme wins.)

## 3. Architecture

Clean architecture inside one Gradle module, dependencies pointing inward only:

```
                       +--------------------------- config (wiring only) --------------------------+
                       |  SearchSyncProperties (@ConfigurationProperties, validated)                |
                       |  beans: ConnectionRegistry, SourceReaderRegistry, ES gateway, stores,      |
                       |         metrics, JobFactory                                                 |
                       +----------------------------------------------------------------------------+
   adapter.in                          application                              domain
 +---------------------+      +-----------------------------+      +--------------------------------+
 | cli: SyncRunner     | ---> | JobPlanner / RunOptions     | ---> | JobSpec, SourceSpec, FieldMap  |
 |  (args -> exit code)|      | DocumentFactory (mapping)   |      | SyncMode, Ownership, Tuning    |
 | batch: JobFactory   |      | BoundedBulkSender           |      | SearchDocument, IndexAction    |
 |  steps / reader /   |      | ReconcileService            |      | ports: SourceReaderFactory,    |
 |  processor / writer |      | ParityService               |      |   SearchIndexGateway,          |
 +---------------------+      | WatermarkPolicy, ExitCodes  |      |   WatermarkStore,              |
                              +-----------------------------+      |   RejectedRecordStore, Clock   |
   adapter.out                                                     +--------------------------------+
 +-------------------------------------------------------------+
 | mongo: MongoSourceReaderFactory      jdbc: JdbcSourceReaderFactory + KeysetSql                  |
 | elasticsearch: ElasticsearchIndexGateway (bulk, lifecycle, scan), ElasticsearchStoredDocument   |
 | metadata: JdbcWatermarkStore, JdbcRejectedRecordStore (tables in the batch metadata database)   |
 +-------------------------------------------------------------+
```

- `domain`: plain Java. Job definitions (immutable records that Boot can bind directly), the `SearchDocument`, the
  ports, pure rules (ownership, retry policy, key/identifier validation, transforms).
- `application`: use cases and policies. Imports the domain only. Spring Batch types do not appear here.
- `adapter.in.batch`: the Spring Batch job assembly (steps, reader/processor/writer adapters). Batch is
  infrastructure; it drives the application layer.
- `adapter.in.cli`: argument parsing, run orchestration, exit code.
- `adapter.out.*`: MongoDB, JDBC, Elasticsearch, metadata persistence. Only these import driver/client types.
- `config`: properties and bean wiring.

Source adapters are an SPI: any Spring bean implementing `SourceReaderFactory` is picked up by `SourceReaderRegistry`
(bean discovery). A new source type (for example a REST API or a CSV drop) is one class plus the type name in
`source.type`; the engine, the job config and the batch assembly do not change.

## 4. Job lifecycle

Launch: `java -jar app.jar --job=<name>[,<name2>] [--mode=FULL|INCREMENTAL|DATE_RANGE|RECONCILE|PARITY]
[--dry-run] [--from=..] [--to=..] [--tenant=<id>] [--confirm] [--run-key=<key>]`. Several comma-separated jobs run one
after the other in the one process, each as its own batch job instance; the exit code is the worst of them.

Per job, `JobPlanner` first validates the job definition and the run options (nothing is read or written before this
passes, section 5), then `JobFactory` builds a Spring Batch job:

```
FULL / INCREMENTAL / DATE_RANGE
  prepareTarget  -> verify/create the index (rules per mode), verify source index (INCREMENTAL/DATE_RANGE)
  [read:archive] -> optional, runs first so the active record wins on duplicate ids
  read:active    -> chunk step: reader (keyset) -> processor (map+assemble) -> writer (byte-bounded bulk)
  validate       -> refresh, rejected == 0, count gap within tolerance, advance watermark, log target count

RECONCILE  prepareTarget -> reconcileScan (count stale, abort over threshold) -> reconcileDelete (confirmed only)
PARITY     prepareTarget -> parityCompare
```

The batch metadata (job/step executions, reader cursor in the step execution context) is a persistent JDBC
JobRepository: PostgreSQL by default, H2 only for the `dev`/test profile. Re-launching with the same
`--run-key` after a FAILED run restarts the same job instance: finished steps are skipped and the failed read step
resumes from the last committed cursor.

Exit codes (`ExitCodes`):

| code | meaning |
|---|---|
| 0 | completed (including a dry run and a reconcile dry run) |
| 1 | failed (infrastructure, retries exhausted, mapping/auth error from Elasticsearch, skip limit exceeded) |
| 2 | invalid options or job definition (rejected before any read or write) |
| 3 | finished but rejected records exist (or count gap above tolerance) |
| 4 | safety abort (reconcile over the deletion threshold, or deletion requested without `--confirm`) |
| 5 | parity mismatch above the tolerance |

## 5. Options validation (before any read or write)

Mirrors the reference `SyncOptions`: every knob is bounded, mode-specific inputs are checked, unknown combinations are
errors, not silent defaults.

| Knob | Range | Default |
|---|---|---|
| `tuning.chunk-size` | 1..5000 | 1000 |
| `tuning.fetch-size` | 1..5000 | 1000 |
| `tuning.max-bulk-bytes` | 1 KiB..20 MiB | 5 MiB |
| `tuning.retry-limit` | 0..8 | 3 |
| `tuning.skip-limit` | 0..1000 | 10 |
| `tuning.backoff-initial` / `backoff-max` | 50 ms..60 s | 250 ms / 5 s |
| `tuning.count-tolerance` | 0..1 | 0.0 (any missing document fails) |
| `reconcile.max-deletions` | 1..1,000,000 | 1000 |
| `reconcile.max-deletion-ratio` | 0..1 | 0.10 |
| `incremental.overlap` | 0..7 days | 10 minutes |
| `date-range.max-span` | 1 minute..92 days | 31 days |

Mode rules:

- FULL: no `--from/--to`. Creates the index if absent (same mapping as SearchAPI), otherwise upserts into the live
  index. Never deletes or recreates an index.
- INCREMENTAL: needs `source.updated-at`, a stored watermark (FULL records the first one) and an existing target;
  reads `updated-at >= watermark - overlap`. The overlap re-reads a small window so that rows committed late are not
  missed; re-reading is harmless (idempotent ids).
- DATE_RANGE: `--from` inclusive, `--to` exclusive, both required, from < to, span <= `date-range.max-span`; needs
  `source.updated-at`; refuses to create an index and requires exactly one concrete existing target; requires a
  source index whose first column/field is the updated-at column (checked for Mongo and for table sources, for
  custom SQL it must be asserted with `source.index-check: SKIP`).
- RECONCILE: see section 9.
- PARITY: sample size from `parity.sample-size` (default 200, max 5000).
- `--dry-run` is global: valid with every mode, never writes to Elasticsearch, never advances a watermark, never
  deletes; reads, transforms, validates and reports counts.
- `strategy: REBUILD_ALIAS` is rejected as not implemented (section 12).

## 6. Idempotency

- The document id is deterministic (`model:key`), the action is an index (full replace) or a partial merge
  (section 7.3) by that id, so running any job twice yields the same index content (except `updatedAt`, which SearchAPI
  also sets to "now" on every write, and `createdAt` when a job does not map it).
- Keyset reading, not offsets: a restarted step continues strictly after the last committed key (or
  `(updated-at, key)` pair), it does not skip or double-read.
- Retries only re-send the same ids. Reconcile deletes by id and treats "not found" as done.

## 7. Writer

`BoundedBulkSender` (application) over the `SearchIndexGateway` port; `ElasticsearchIndexGateway` implements it with the
`ElasticsearchClient` that Boot auto-configures from `spring.elasticsearch.*` (the same properties as SearchAPI).

1. Each action's size is `action line + source bytes + 2 newlines`, computed exactly. A bulk request is cut when adding
   the next action would exceed `max-bulk-bytes`; a single action above the limit, or an id above 512 bytes (the
   Elasticsearch `_id` limit), is rejected into the rejected-record store (stage `WRITE`) and not sent.
2. Retry classification (`RetryPolicy`, pure): request-level 429, 502, 503, 504 and I/O or timeout errors are
   transient; item-level 429 and 503 retry just those items. Backoff is exponential with full jitter,
   `initial * 2^attempt` capped at `backoff-max`, at most `retry-limit` retries. Other item failures (for example a
   400 `mapper_parsing_exception` for one bad value) are recorded as rejected (stage `BULK`) and the run continues
   until the skip limit is hit; request-level 400/401/403 and anything non-transient fail the run immediately
   ("fail on mapping/auth errors").
3. Write modes (`write-mode` per job): `INDEX` (default; full replace, identical to SearchAPI) and `MERGE` (bulk
   `update` with `doc_as_upsert`; the job's mapped slots are set, including explicit `null` to clear a slot, and every
   other field is left alone). `MERGE` exists because some documents are completed by another writer after the
   service's own mapping: users get `text9` (applications) and `text10` (department) from Rider_UAM enrichers that need
   cross-table logic. A full replace would erase them and break the department visibility rule that SearchAPI
   consumers apply. USER jobs therefore ship in `MERGE` mode (section 15 has the drift consequences).
4. After the last chunk the validate step issues `refresh`.

## 8. Incremental and the watermark

Read order for INCREMENTAL/DATE_RANGE is `(updated-at, key)` ascending with a tuple keyset, so the last row read is the
maximum `updated-at` read. The watermark candidate is that maximum, capped at the run start (a row dated in the future
must not move the mark past "now"). It is stored per job (and per tenant when `--tenant` is used) in
`searchsync_watermark` in the metadata database, and only by the validate step, i.e. never on a failed, rejected or
dry run. Rows with a null `updated-at` are only reached by FULL. Metric `searchsync.watermark.lag` is
`now - watermark` in seconds.

## 9. Reconcile (stale documents)

Finds documents of this job's model (and, when `--tenant` is given, only that `ownerKey`) whose source row no longer
exists, and deletes them. Services do not publish deletes for soft or hard deletions of most models, so stale entries
accumulate.

- Pages through the index with `search_after` on `modelKey` for `model == <this model>` (and `ownerKey == tenant`),
  filter and sort are on keyword fields; each page of ids is checked against the source with a bound `key IN (...)` /
  `$in` lookup (bounded memory, no collation assumptions). A document is stale when the key is absent from the active
  source and the archive source. The source's base filter applies to the existence check.
- Safety: pass 1 only counts and collects up to `max-deletions + 1` ids. If the stale count exceeds `max-deletions` or
  `max-deletion-ratio` of the scanned documents (also if the source is empty while the index is not) the run aborts
  with exit 4 and deletes nothing. RECONCILE is a dry run by default: it scans and reports. It deletes only
  when `--confirm` is given and `--dry-run` is not; `--confirm` with an over-threshold count still aborts (exit 4).
- It can only ever touch documents whose `model` is the job's model and, when scoped, whose `ownerKey` is the tenant:
  both are in the query filter and are re-checked on every returned hit before an id is queued for deletion.

## 10. Parity check (`--mode=PARITY`)

Samples N source rows (first N by key, deterministic), builds the documents exactly as a sync would, reads the same ids
from Elasticsearch (as SearchAPI would see them) and compares every mapped slot (the not-mapped slots, `updatedAt` and
an unmapped `createdAt` are ignored). Reports `compared/matching/missing/different` with the first differing slots and
exits 5 above `parity.tolerance`. Use it after changing a service's mapping to catch drift (section 15).

## 11. Tenant handling

- Every job declares `ownership`: `TENANT` (organization id required), `TENANT_OR_SHARED` (organization id, null =
  shared with everyone, like system roles and shared notification templates), `OWNER` (a per-owner key that is not an
  organization, matrimony profiles: the user id), or `SYSTEM` (explicit marker: not organization data, no `ownerKey`).
- `source.tenant` names the column/field that carries `ownerKey`. The engine maps it into `ownerKey` itself (a job
  cannot map `ownerKey` by hand): the same value, as a string, that the owning service puts there. It must be present
  for every ownership except `SYSTEM`, and must be absent for `SYSTEM`.
- Guard by model: `ModelOwnershipRules` encodes which SearchAPI models are organization data
  (`TenantScopingProperties` built-ins plus DMS documents): such a model cannot be declared `SYSTEM`. Roles and
  notification templates must be `TENANT_OR_SHARED`, matrimony profiles `OWNER`. The engine refuses to run a job
  that breaks this (exit 2).
- Organization is never taken from a request argument as an authority: `--tenant` only narrows a sync/reconcile to one
  organization's rows (a filter on the declared tenant column), it never relabels data.
- Tests prove the value is carried for every shipped job and that reconcile never touches another model or tenant.

## 12. Index lifecycle and the rebuild strategy

- FULL creates the index only if it does not exist, with the mapping of `ElasticsearchStoredDocument` (the same
  annotations as SearchAPI) and default settings (`index.shards`/`index.replicas` only when configured). It never
  deletes an index.
- `REBUILD_ALIAS` (write a new versioned index, validate, swap the alias atomically, keep the previous one) is NOT
  implemented. Reason: the index is shared by every model, so a per-entity job cannot build a complete replacement; it
  would need a "group run" of all jobs into one new index, a write freeze or catch-up pass for events arriving during the
  rebuild, and a one-time migration of the live concrete index `railcab-search` into an alias (an alias cannot share a
  name with an index). Listed as future work; `strategy: REBUILD_ALIAS` is rejected with that message.

## 13. Failure and restart semantics

| Failure | Behaviour |
|---|---|
| Source unreachable | step fails, job FAILED (exit 1); restart resumes at the cursor |
| Invalid record (no key, id too long, bad value for a slot) | skipped (up to `skip-limit`), stored in `searchsync_rejected` with run id, stage `PROCESS`; job ends exit 3 |
| Oversize document / id | rejected, stage `WRITE`; exit 3 |
| ES 429/503 | retried with backoff; exhausting retries fails the step (exit 1) |
| ES item 400 (one bad doc) | rejected, stage `BULK`; exit 3 |
| ES 401/403/400 request-level | step fails immediately (exit 1) |
| Skip limit exceeded | step fails (exit 1) |
| JVM killed | step marked failed on next launch with the same `--run-key`; resumes at last chunk commit |
| Count gap | validate fails the job (exit 3) when `source - target > count-tolerance` (FULL, no archive) |

The reader cursor is committed with each chunk (Spring Batch step execution context), so work between the last commit
and the crash is redone, which idempotent ids make harmless.

## 14. Observability

Micrometer, pushed over OTLP (a one-shot process cannot be scraped; no Pushgateway is used, matching the platform's services
that push OTLP to a collector with `service.name` as the `service_name` label). `management.otlp.metrics.export` is enabled with a
15 s step, connect/read timeouts of 2 s / 5 s and `service.name=rider-search-sync`. The Boot 4.1 OTLP registry is only
auto-configured when `spring-boot-starter-opentelemetry` is on the class path.

Final flush, found by experiment rather than assumed: `OtlpMeterRegistry.close()` publishes a last interval only for DELTA
aggregation; with the default CUMULATIVE temporality it publishes nothing, and `publish()` is protected with no public flush. So
`OtlpFinalFlush` (a `DisposableBean`, destroyed before the registry) calls `publish()` by reflection when the context closes, and
`main` leaves through `SpringApplication.exit(...)`, which closes the context before `System.exit`. A failed push is logged and never
changes the exit code; the timeouts bound the delay when the collector is down (about 5 s measured). Choosing delta temporality
would make `close()` do it natively but needs a delta-to-cumulative step in the collector, which is the platform's decision.
`StartupAndMetricsFlushTest` proves that nothing is pushed while the job runs (step one hour) and that the metrics arrive at
close, and would fail if a Micrometer upgrade broke the reflection. Metric list: README section "Metrics".

## 15. Parity with the owning services and drift risks

Each shipped job has a golden-fixture test (`JobParityGoldenTest`): a sample source row in the storage shape of the
service (Mongo document shape and SQL row shape), run through the job's mapping, compared with a Java port of the
owning service's `getSearchIndexFields()` computed from the same logical entity, then assembled with the port of
`SearchDocumentAssembler` under a fixed clock and serialised with the real converter.

Exact parity is proven for fields that are a function of the single source row. Known gaps (drift risks):

1. USER `text9` (applications the user may open) and `text10` (department ids) are computed by Rider_UAM enrichers from
   other tables (access grants, org structure). The job cannot reproduce them; it runs in `MERGE` mode so it neither
   erases nor overwrites them. Consequence: a user that was never indexed by the event path has no `text9`/`text10`
   after the sync; the UAM re-index (which runs the enrichers) remains the way to complete them.
2. `createdAt`: SearchAPI sets it to "now" when the event carries none, and the services' maps carry none, so after an
   event the stored `createdAt` is the index time. The jobs map `createdAt` from the row's own created timestamp
   (documented deviation: still the same field and type, and the sort order by `createdAt` stays meaningful). Remove
   the mapping to get the exact event-path behaviour.
3. Date columns without a time zone (`timestamp`) are read as UTC unless the connection says otherwise
   (`zone`); the services convert with the JVM default zone. A mismatch shifts `date1/date2` by the zone offset.
4. SQL table/column names assume Spring Boot's default naming strategy for DMS (snake_case); UAM and NMS names were
   checked against their Flyway schema, DMS against its entity only. Verify DMS in your database.
5. Soft-deleted rows (UAM `deleted` audit flag) are synced like the service does when it saves them; the jobs do not
   filter them. Use `source.where` to filter if the deployment indexes only live rows.
6. MySQL variants of the UAM user/role jobs need `GROUP_CONCAT` instead of `string_agg`; a commented variant is in the
   jobs file.
7. The Matrimony profile mapping is a port of `ProfileSearchSlots` (the matrimonial-api class is not a
   `SearchIndexable`, it is the same idea); Mongo stores `dateOfBirth` as a date at midnight in the JVM zone of that service.

The mitigation is `--mode=PARITY` (section 10) against the live index and a CI run of `JobParityGoldenTest`. Neither
catches a change made to a service after this module was written unless someone updates the port; the pair of
tests names the files to compare in their Javadoc.

## 16. Configuration reference

```yaml
searchsync:
  index:
    name: railcab-search            # SEARCH_INDEX_NAME, must equal SearchAPI railcab.search.index-name
    shards: 0                       # 0 = leave to Elasticsearch defaults (what SearchAPI does)
    replicas: -1                    # -1 = Elasticsearch default
  connections:                      # named source databases; secrets only from env / Vault placeholders
    uam-mongo:     { type: mongodb, uri: "${UAM_MONGO_URI}", database: "${UAM_MONGO_DB:railcab_uam}" }
    uam-postgres:  { type: jdbc, url: "${UAM_PG_URL}", username: "${UAM_PG_USER}", password: "${UAM_PG_PASSWORD}", zone: UTC }
  retention: { rejected-days: 30 }
  incremental: { overlap: PT10M }
  date-range: { max-span: P31D }
  reconcile: { max-deletions: 1000, max-deletion-ratio: 0.10 }
  parity: { sample-size: 200, tolerance: 0.0 }
  jobs:
    <job-name>:
      model: USER                    # a Rider_SearchAPI SearchModel
      ownership: TENANT              # TENANT | TENANT_OR_SHARED | OWNER | SYSTEM
      write-mode: INDEX              # INDEX | MERGE
      source:
        type: mongodb                # mongodb | jdbc | <SPI type>
        connection: uam-mongo
        entity: uam_users            # collection or table
        query: null                  # jdbc only: a SELECT (no semicolon) instead of a table; wrapped in a subquery
        columns: []                  # jdbc table only; empty = *
        where: null                  # trusted static filter fragment (jdbc) / JSON filter (mongodb)
        key: _id                     # unique, indexed; keyset column
        tenant: tenantId             # carries ownerKey
        updated-at: audit.updatedAt  # for INCREMENTAL / DATE_RANGE
        index-check: ENFORCE         # ENFORCE | SKIP
        archive: { entity: uam_users_arch }   # optional, read first
      fields:                        # target slot <- source field(s) with a transform
        - { to: text1, from: userName }
        - { to: text3, from: [phoneNumber.countryCode, phoneNumber.number], transform: PHONE_DIGITS }
      tuning: { chunk-size: 1000, fetch-size: 1000, max-bulk-bytes: 5242880, retry-limit: 3, skip-limit: 10 }
```

Transforms: `COPY` (stringified for text slots), `TO_STRING`, `LOWERCASE`, `UPPERCASE`, `TRIM`, `CONCAT` (with
`separator`), `PHONE_DIGITS` (country code + number, digits only), `FULL_NAME` (first, middle, last), `JOIN` (list or
delimited string to comma list), `FIRST`, `TO_INSTANT` (ISO-8601 instant string, `zone` for zone-less values),
`START_OF_DAY_UTC` (a date as the instant at the start of that day, UTC), `MASK` (keep the last `keep` characters),
`CONSTANT` (`default` only), `LOOKUP` (a `lookup` map from the source value as text to the slot value, for an enum ordinal column or a boolean to a label), `CUSTOM` (a registered `ValueTransformer` bean named by `custom`). Every mapping also
takes `default` (used when the result is null/blank).

Launch arguments are listed in section 4. Environment: `spring.elasticsearch.*` (`ELASTICSEARCH_URL`, `ELASTICSEARCH_USERNAME`,
`ELASTICSEARCH_PASSWORD`), `SEARCHSYNC_DB_URL/USER/PASSWORD` (batch metadata), the connection variables of the jobs
you run, `OTLP_METRICS_ENDPOINT`.

Batch metadata: Spring Batch's own tables are created by `spring.batch.jdbc.initialize-schema` (`always` in the default
profile so the first run on an empty PostgreSQL works; set `never` once a DBA owns the schema; the DDL is in the
`spring-batch-core` jar `org/springframework/batch/core/schema-postgresql.sql`). The module's own tables
(`searchsync_watermark`, `searchsync_rejected`) are created by `classpath:db/searchsync-schema.sql` through
`spring.sql.init` (idempotent `CREATE ... IF NOT EXISTS`, portable between PostgreSQL and H2).

## 17. Reference module (`tou-backend/tsr000`): kept and fixed

Kept: prepare -> read -> validate job shape; options validated before work; FULL upserts into the live index and never
deletes it; DATE_RANGE refuses to create an index and needs a supporting source index; deterministic ids; bounded chunks;
byte-bounded bulk with 429/503 backoff and a rejected-record store; skip limit with run id; validate fails on rejected
records; archive first; delete tasklet (here: reconcile).

Fixed: persistent JobRepository (was embedded H2); source behind an SPI (was Mongo only); config-driven jobs (was a class
per entity chosen by environment variable); one module for all entities; typed `@ConfigurationProperties` (was
environment variables only); no `System.out`; no reflection-heavy processor (typed transforms); metrics; k8s CronJob
descriptors and a run script.

Deviations found during implementation are listed in section 19.

## 18. Runbook, limits, open questions

Runbook (details in README): first load `--job=<name> --mode=FULL`; schedule `INCREMENTAL` every 5-15 minutes (or run
nightly); weekly `RECONCILE` (dry run, read the counts, then `--confirm`); after a service mapping change run `PARITY`;
failed run: read the log line `run=<id>`, query `searchsync_rejected where run_id = '<id>'`, fix, re-launch with the same
`--run-key` to resume.

Limits: one process per job at a time is assumed (no distributed lock; the CronJob uses `concurrencyPolicy: Forbid`);
the count check is skipped when an archive source is configured (ids may exist in both); a custom SQL `query` runs as a
subquery so the database must be able to plan `key > ?` over it; a bulk request is bounded by bytes with a small
estimate error; Elasticsearch `_id` limit 512 bytes.

Open questions for the owner: (1) should the jobs map `createdAt` from the row (current) or leave it to "now" for
exact event-path parity; (2) which roles may start the CronJobs / who owns the credentials of the read-only source users
(a read-only database account per source is assumed); (3) is the REBUILD_ALIAS group run worth building (needs the
one-time alias migration); (4) an ops API/screen to start and observe runs (needs `privilege.json` entries and an
audit screen key) is not built; (5) should USER documents get `text9/text10` computed here (needs the org-structure and
access-grant tables of UAM readable by the sync account).

## 19. Deviations of the implementation from the text above

1. Step transactions: the steps use Spring Batch's resource-less transaction manager, so no metadata transaction is held open across
   an HTTP call or a source read (section 3 of the Spring Boot rules in CLAUDE.md). The job repository records step state in its own
   transactions. The rejected-record store writes in `REQUIRES_NEW` transactions.
2. Chunk step: the Spring Batch 6 `ChunkOrientedStep` builder (`chunk(int)`), not the deprecated `chunk(int, tx)` one.
3. Run id: an explicit `--run-key` is also the run id, so a restarted run keeps the id its rejections were stored under; the
   validate step counts rejections from the store, not only from the current attempt.
4. The incremental read window is derived again when the reader opens (from the watermark, or `--from` for DATE_RANGE) because the
   prepare step is not repeated when a failed run is restarted.
5. The Elasticsearch document class carries `@TypeAlias` so the `_class` hint equals SearchAPI's (section 2).
6. JDBC pools are `autoCommit=false` + read-only: PostgreSQL only enforces read-only inside a transaction (verified by a test that a
   `DELETE` on the pool fails).
7. Embedded MongoDB uses the flapdoodle core artifact, not `spring4x` (which would auto-configure an embedded server inside the
   batch application context).
8. `REBUILD_ALIAS` stays unimplemented (section 12); the strategy is rejected with that message.
9. Items that could not be verified in this environment: a real Elasticsearch cluster (the tests use a stub that speaks the HTTP
   endpoints used), MySQL and other JDBC databases (only PostgreSQL ran), a real OTLP collector, the Docker image build, the Jenkins
   and Kubernetes descriptors, and DMS/NMS SQL column names against live schemas (taken from entity classes and migrations).
