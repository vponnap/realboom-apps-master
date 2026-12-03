# QA automation dashboard: design and API contract

Status: in build (started 2026-10-26). Extends System > QA automation (`docs/TEST_AUTOMATION_PLAN.md`, `realboom-qa/README.md`).
Everything here is platform-wide data (no `tenant_id`), exactly like the existing QA runs and code coverage.

## 1. What it is
A separate **QA Automation** section in the Rider_Web menu (own menu group, own screens), fed by the Cucumber runs that Jenkins already
publishes (`realboom-qa/scripts/qa-publish.mjs`). It shows quality over time and per test case, lets staff define **test sets** and start
a Jenkins run of one from the portal.

Two **workspaces**, switched at the top of every screen: `UI` (browser tests, `qa-ui`) and `API` (`qa-api`).

## 2. Naming (RealBoom's own, no tool-specific ids)
| Thing | Rule | Example |
|---|---|---|
| Test case number (`tcId`, "ROU" = RealBoom) | `ROU_<APP>_<number>`, assigned in the screen catalog / carried as a `@ROU_...` tag; stable, never reused or renumbered. UI apps: `ROU_RW` (Rider_Web), `ROU_AW` (admin portal), `ROU_WW` (wallet portal), `ROU_RP` (reports portal), `ROU_MO` (matrimony ops), `ROU_MC` (matrimony customer web). API scenarios have none yet, so it is empty for them. | `ROU_RW_036` |
| Test case key (`testKey`) | UI: `<app>:<screenKey>` (the screen's audit key). API: `<area>:<feature-file-name>:<scenario-slug>`. Never renamed. | `riderweb:wallet.agent_load`, `uam:login:rejected-when-the-password-is-invalid` |
| Module | the area tag of the scenario (`uam`, `wallet`, `matrimony`, `platform`, `config`, ...); `general` when it has none | `wallet` |
| Sub-module | UI: the screen key; API: the feature file name | `wallet.agent_load`, `login` |
| Suite | `REGRESSION` (tag `@regression`), `SMOKE` (tag `@smoke`), else `OTHER`. A scenario tagged both counts in both. | |
| Release | `<ENV>_<SUITE>_<MMMDD>_R<n>`: environment code upper case, suite code `REG` / `SMOKE` / `CUSTOM`, date of the run, round = the Nth run of that environment+suite that day | `QA_REG_OCT26_R2` |
| Workspace | `UI` or `API` | |
| Failure category | `ASSERTION`, `TIMEOUT`, `ELEMENT_NOT_FOUND`, `ENVIRONMENT`, `SCRIPT_ERROR`, `OTHER` (worked out by the server from the failure message) | |
| Status | `PASSED`, `FAILED`, `SKIPPED` (as today) | |
| Screen keys of the new screens | `qa.overview`, `qa.suite_regression`, `qa.suite_smoke`, `qa.failures`, `qa.executions_test_cases`, `qa.executions_test_sets`, `qa.executive_summary`, `qa.test_cases`, `qa.test_sets`, `qa.runs` (the existing `system.qa` screen keeps its key) | |
| i18n namespace | `adminQa.*` is NOT used (this is Rider_Web): use `qaDashboard.*`; menu labels `nav.items.qa*`, section `nav.sections.qaAutomation` | |
| Privileges | `CONFIG_QA_<WHAT>_<ACTION>` with the action word last (see CLAUDE.md) | `CONFIG_QA_OVERVIEW_READ` |

## 3. Data model
Existing `config_qa_run` gains (new Flyway migration V7, never edit V6): `release varchar(64)`, `suite varchar(16)`, `workspace varchar(8)`,
`test_set_id varchar(36) null`, `triggered_by varchar(100) null`, `report_url varchar(500) null` (all with defaults for old rows: release `LEGACY`, suite `OTHER`, workspace `API`).
Scenarios keep living in the run's JSON and gain `tcId`, `testKey`, `app`, `module`, `subModule` (old scenarios: derived on read from feature and tags).

New aggregate **test case** (one per `workspace + environment + testKey`; table `config_qa_test_case` / Mongo `config_qa_test_case`):
`id (uuid)`, `workspace`, `environment`, `tcId` (nullable), `testKey`, `name`, `app`, `module`, `subModule`, `suites (set)`, `latestStatus`, `runCount` (the "iteration"),
`passCount`, `failCount`, `skipCount`, `lastDurationMs`, `lastRunAt`, `lastRunId`, `lastRelease`, `lastReportUrl`, `lastFailureMessage`, `failureCategory`, `firstSeenAt`.
Updated when a run is recorded. A repeat upload of the same build (idempotent replace) must not count twice: it only refreshes the rows whose `lastRunId` is that run.
Unique key `(workspace, environment, test_key)`; indexes for every filter used below.
**Run idempotency key** is `environment + jenkinsJob + jenkinsBuildNumber + workspace` (one Jenkins build publishes two runs, one per workspace): V7 drops the old unique index and creates the new one; old rows keep working with workspace `API`.
**Release is optional** on `POST /runs`: when missing or blank the server derives it with the release-name builder. If a run with the same environment+job+build already exists (the other workspace) its release is reused; otherwise round = 1 + the number of distinct releases already stored for the same environment + suite + UTC calendar day.

New **test set** (`config_qa_test_set`): `id`, `name` (unique, 3-100), `workspace`, `suite`, `tagExpression` (Cucumber tag expression, validated: only `@a-z0-9_.:-`, `and or not ( )`, spaces, max 300),
`description` (max 500), `createdBy`, `createdAt`, `updatedAt`, `version` (optimistic lock).

Both adapters (JPA/postgres and Mongo) are needed for every new repository, like the existing QA classes (`railcab.config.persistence.type`).

## 4. API (all under `/api/v1/config/qa`, gateway privilege per endpoint, response in `CommonResponseObject`)
Common filters: `workspace` (UI|API, default UI), `environment`, `release`, `from`/`to` (ISO dates, on run start), `suite`, `module`, `subModule`, `status`, `q` (text in name/testKey), paging `page`,`size` (size capped at 50).

| Method + path | Purpose | Operation / privilege |
|---|---|---|
| `GET /runs` (existing) | adds filters `workspace`, `suite`, `release` and returns them in each summary | LIST (existing) |
| `POST /runs` (existing) | accepts optional `reportUrl` (http(s) link to the run's Allure HTML report, max 500 chars, validated like `jenkinsUrl` plus the scheme; a repeat upload that leaves it out keeps the stored one); idempotent on environment + job + build + workspace; accepts optional `release` (derived when blank), `suite`, `workspace`, `testSetId`, `triggeredBy` and per-scenario `tcId`, `testKey`, `app`, `module`, `subModule` | CREATE (existing) |
| `GET /overview?mode=overall\|unique` | KPI tiles, per-release pass/fail, per-day trend | READ `CONFIG_QA_OVERVIEW_READ` |
| `GET /filters` | facets for the filter bars: modules with sub-modules, environments, releases (newest 50), suites | READ `CONFIG_QA_FILTER_READ` |
| `GET /test-cases` | the table (Regression/Smoke screens via `suite`, inventory without it) with totals | LIST `CONFIG_QA_TEST_CASE_LIST` |
| `GET /test-cases/{id}` | one test case + its last 20 results (from the runs) | READ `CONFIG_QA_TEST_CASE_READ` |
| `GET /test-cases/export` | CSV of the filtered table, at most 5000 rows | READ `CONFIG_QA_TEST_CASE_EXPORT_READ` |
| `DELETE /test-cases/{id}` | forget a test case (the row action) | DELETE `CONFIG_QA_TEST_CASE_DELETE` |
| `GET /failures` | failure analysis | READ `CONFIG_QA_FAILURE_READ` |
| `GET /executions/test-sets` | latest run of each test set | LIST `CONFIG_QA_EXECUTION_LIST` |
| `GET /executive-summary` | the one-page summary | READ `CONFIG_QA_EXECUTIVE_SUMMARY_READ` |
| `GET/POST /test-sets`, `GET/PUT/DELETE /test-sets/{id}` | manage test sets | LIST/CREATE `CONFIG_QA_TEST_SET_*`, READ, UPDATE, DELETE |
| `POST /test-sets/{id}/run` and `POST /runs/trigger` | start a Jenkins run (see section 6) | CREATE `CONFIG_QA_RUN_TRIGGER_CREATE` |

"Execution summary, test case based" is the `GET /test-cases` table with a run-count column; "test set based" is `GET /executions/test-sets`.
Data is never invented: a screen with no runs shows an empty state.

### 4.1 Shapes (JSON, camelCase; times are ISO-8601 UTC strings)
```
Totals            { total, passed, failed, skipped, successPct, failurePct, skippedPct, avgDurationMs }
GET /overview     { mode, totals: Totals,                                  // unique = latest status of each distinct test case; overall = every executed scenario in the range
                    releases: [ { release, workspace, suite, environment, startedAt, passed, failed, skipped, total } ],   // oldest -> newest, at most 12
                    trend:    [ { date, passed, failed, skipped, runs } ],   // per day, at most 90 days
                    volume:   [ { date, cumulativeScenarios } ] }
GET /filters      { modules: [ { module, subModules: [ string ] } ], environments: [string], releases: [string], suites: [string] }
GET /test-cases   { totals: Totals-like {total, passed, failed, skipped},
                    items: [ { id, tcId, testKey, name, app, module, subModule, environment, suites, status, iteration, passCount, failCount, skipCount,
                               durationMs, lastRunAt, lastRunId, release, reportUrl, failureCategory, failureMessage } ],
                    page, size, totalElements, totalPages }
GET /test-cases/{id}  { testCase: <the row above>, history: [ { runId, release, startedAt, status, durationMs, failureMessage, reportUrl } ] }   // newest first, at most 20
GET /failures     { totalFailed, byCategory: [ { category, count } ], byModule: [ { module, failed, total } ],
                    topFailing: [ { id, tcId, testKey, name, module, failCount, runCount, failureCategory, failureMessage, lastRunAt } ],
                    flaky: [ { id, tcId, testKey, name, module, passCount, failCount } ] }          // flaky = has both passes and failures in its history; at most 20 each
GET /executions/test-sets  [ { testSetId, name, suite, workspace, lastRun: RunSummary|null (includes reportUrl), totals } ]
GET /executive-summary     { generatedAt, workspace, release, environment, totals: Totals, previousRelease: { release, totals }|null,
                             headline: ['...codes, not text...'], topRisks: [ failing test case rows, at most 10 ], slowest: [ at most 5 ], modules: [ { module, passed, failed, total } ] }
TestSet           { id, name, workspace, suite, tagExpression, description, createdBy, createdAt, updatedAt, version }
POST /test-sets/{id}/run  body { environment }  ->  202 { release, queued: true, queueUrl|null }
POST /runs/trigger        body { workspace, suite, environment, tagExpression }  ->  same
```
`headline` holds codes (for example `ALL_GREEN`, `FAILURES_UP`, `FAILURES_DOWN`, `NO_RUNS`) that the web app translates; the server never returns user-facing English.

## 5. Rules for the code
Follow CLAUDE.md in full: package `com.railcab.config.qa` with domain / application / adapter in-out layers, constants files, helper classes, `@ConfigurationProperties`,
paginated and capped lists, indexes, Flyway V7, dual persistence, tests (90% target on new code, tenant isolation does not apply because the data is platform-wide, privilege checks do),
`privilege.json` in `Rider_ApiGateway` and `Rider_UAM` byte-identical (`cmp`), `PrivilegeCatalogConventionsTest`, new privileges granted to nobody but SUPER_ADMIN (list them in the hand-over),
ROLE_ACCESS_AREA_BY_SEGMENT already covers `config`.

## 6. Starting a run from the portal (Jenkins)
`railcab.config.qa.jenkins.*` (`enabled=false` by default, `base-url`, `user`, `token`, job names per workspace, `connect-timeout`, `read-timeout`).
When enabled the token must exist (fail at startup if not). The call goes through `Rider_ResilientClient` (`ResilientCaller`), never retried (a POST that starts a build is not idempotent), a downstream failure is a 503 `DownstreamUnavailableException`.
The server builds the release name (section 2), checks the environment is not `live`/`production` and the tag expression is valid, and calls Jenkins `buildWithParameters` with
`TAGS`, `TEST_ENV`, `RELEASE`, `SUITE`, `TEST_SET_ID`, `TRIGGERED_BY`. The Jenkinsfiles pass `RELEASE`, `SUITE`, `WORKSPACE`, `TEST_SET_ID` on to `qa-publish.mjs`.
Never start a run against production; the only environments allowed are `dev`, `qa`, `uat`, `local`, `pilot`.

## 7. API endpoint inventory (API workspace)
Shows which documented API endpoints the automated API tests actually call, how often, and by which test cases, plus the endpoints that were hit but are not documented. "Documented" = the gateway privilege catalog (`privilege.json`, one entry per endpoint, with its `module` and `submodule`).

### 7.1 Where the data comes from
- **Catalog sync:** `qa-publish.mjs` reads `Rider_ApiGateway/src/main/resources/privilege.json` (added to the Jenkins sparse checkout) and sends it to `POST /endpoints/sync` on every publish (idempotent upsert; an entry no longer in the catalog becomes `documented=false`, it is never deleted so the history stays). There is no sync button in the portal: the screen shows `lastSyncedAt`.
- **Hits:** each API scenario records the calls it made (method + path, no query, no body, ids replaced by `{id}`) and the publish script sends them as `scenario.endpoints: [ { method, path, count, status[] } ]` in `POST /runs`. The server matches every call to a catalog entry (method by operation: CREATE=POST, READ/LIST=GET, UPDATE=PUT or PATCH, DELETE=DELETE, MANAGE=any; the most specific path pattern wins, `{x}` = one segment, `**` = rest); no match = an undocumented endpoint (created with `documented=false`).
- A replaced upload (same environment + job + build + workspace) does not count again.

### 7.2 Data model (`config_qa_endpoint`, dual persistence)
`id` (uuid), `method`, `path` (the catalog pattern, or the normalised path when undocumented), `privilegeName` (nullable), `privilegeId` (nullable), `service`, `module`, `subModule`, `operation`, `description`, `documented` (bool), `hitCount` (number of scenario executions that called it), `callCount` (number of calls), `lastHitAt`, `lastHitRunId`, `mappedTestKeys` (the test case keys that hit it, newest first, at most 50), `firstSeenAt`, `syncedAt`. Unique key `(method, path)`. Indexes for module, sub_module, documented, hit_count.

### 7.3 API (under `/api/v1/config/qa`, platform-wide)
| Method + path | Purpose | Privilege |
|---|---|---|
| `POST /endpoints/sync` | body `{ source, entries: [ { privilegeId, privilegeName, method[], path, service, module, subModule, operation, description } ] }`, at most 5000 entries, 2 MB | CREATE `CONFIG_QA_ENDPOINT_SYNC_CREATE` |
| `GET /endpoints` | filters `module`, `subModule`, `method`, `tested` (true/false), `documented` (true/false), `q` (path, module, sub-module, privilege name), paging (size cap 50) | LIST `CONFIG_QA_ENDPOINT_LIST` |
| `GET /endpoints/{id}` | one endpoint with the test cases that hit it (`testKey`, name, last status) | READ `CONFIG_QA_ENDPOINT_READ` |
| `GET /endpoints/export` | CSV of the filtered list, at most 5000 rows | READ `CONFIG_QA_ENDPOINT_EXPORT_READ` |
| `GET /endpoints/filters` | modules with sub-modules and methods for the filter bar | READ `CONFIG_QA_ENDPOINT_FILTER_READ` |

```
GET /endpoints  { coverage: { documented, tested, untested, coveragePct, undocumentedTested, totalEndpoints, modulesCovered, subModulesCovered,
                              mappedScenarios, lastSyncedAt },
                  items: [ { id, method, path, privilegeName, module, subModule, documented, hitCount, callCount, lastHitAt, mappedTestKeys: [string], mappedCount } ],
                  page, size, totalElements, totalPages }
GET /endpoints/{id}  { ...item, description, operation, tests: [ { id (test case id), tcId, testKey, name, status, lastRunAt } ] }
GET /endpoints/filters  { modules: [ { module, subModules: [string] } ], methods: [string] }
```
`tested` = `hitCount > 0`. Coverage counts only documented endpoints (`tested / documented`). `mappedScenarios` = distinct test case keys that hit at least one endpoint.
Screen key `qa.endpoint_inventory`, screen permission `view_qa_endpoint_inventory`, route `/qa/endpoint-inventory` (API workspace only: the UI workspace switch hides it, the route shows the empty state when opened with workspace UI), label `nav.items.qaEndpointInventory`.

## 8. Test Case Studio (API workspace): write API tests in the portal
Staff define single-request API test cases in a form (no code). The Jenkins QA job pulls the enabled cases, turns each into a Cucumber scenario and runs it with the same API test framework, so the results, reports, endpoint hits and test-set runs work exactly like every other test.

### 8.1 A studio case
```
StudioCase { id (uuid), tcId ("ROU_ST_001", assigned by the server: max number + 1, never reused, immutable), name (3-150), description (max 500),
             module (an area tag: uam, wallet, ...), subModule (max 100), suite (REGRESSION | SMOKE), enabled (bool),
             auth (NONE | QA_ADMIN | CUSTOMER_A | CUSTOMER_B),
             method (GET | POST | PUT | PATCH | DELETE), path (starts with /api/, at most 300, no "..", no scheme or host, no query),
             query { name: value } (at most 20), headers { name: value } (at most 10; Authorization, Cookie, Host, X-Forwarded-* and Content-Length are refused),
             body (string, valid JSON, at most 16 KB, or null; only with POST/PUT/PATCH),
             assertions [ at least 1, at most 20 ],
             version (optimistic lock), createdBy, createdAt, updatedBy, updatedAt }
Assertion { type: STATUS | JSON_PATH_EXISTS | JSON_PATH_EQUALS | JSON_PATH_CONTAINS | HEADER_CONTAINS | MAX_TIME_MS,
            path (JSON_PATH_*: "$.responseObject.id", at most 200), name (HEADER_CONTAINS), expected (STATUS: array of 1-5 codes 100-599;
            MAX_TIME_MS: 1-60000; the others: a string up to 500) }
```
A case with `STATUS` is required (every case must say which status it expects). Values never hold secrets: sign-in is only by the `auth` profile, whose
credentials come from the Jenkins credential of that environment (`QA_ADMIN_*`, `QA_CUSTOMER_A_*`, `QA_CUSTOMER_B_*`); the form refuses a header or query/body value
that looks like a bearer token, JWT or password field.

### 8.2 API (under `/api/v1/config/qa`, platform-wide)
| Method + path | Purpose | Privilege |
|---|---|---|
| `GET /studio/cases` | filters `module`, `subModule`, `suite`, `enabled`, `q`; paging (size cap 50) | LIST `CONFIG_QA_STUDIO_CASE_LIST` |
| `GET /studio/cases/{id}` | one case | READ `CONFIG_QA_STUDIO_CASE_READ` |
| `POST /studio/cases` | create (server assigns `tcId`) | CREATE `CONFIG_QA_STUDIO_CASE_CREATE` |
| `PUT /studio/cases/{id}` | replace (needs the current `version`, 409 on a stale one) | UPDATE `CONFIG_QA_STUDIO_CASE_UPDATE` |
| `PATCH /studio/cases/{id}/enabled` | switch on or off | UPDATE `CONFIG_QA_STUDIO_CASE_ENABLE_UPDATE` |
| `DELETE /studio/cases/{id}` | delete (the number is never reused) | DELETE `CONFIG_QA_STUDIO_CASE_DELETE` |
| `GET /studio/cases/export` | every enabled case, at most 2000, for the Jenkins runner | READ `CONFIG_QA_STUDIO_CASE_EXPORT_READ` |
Every change is also written to the audit trail as a domain event with before/after (the audit service's existing mechanism).
List item = the case without `body` and `assertions` but with `assertionCount`; the detail has everything.
Screen: key `qa.test_case_studio`, permission `view_qa_test_case_studio` (maps to `CONFIG_QA_STUDIO_CASE_LIST`), route `/qa/test-case-studio` (list) and `/qa/test-case-studio/new`, `/qa/test-case-studio/:id` (editor), label `nav.items.qaTestCaseStudio`; every create/edit/enable/delete control behind its privilege. The path field offers suggestions from `GET /endpoints?q=` (the endpoint inventory) and fills module/sub-module from the chosen endpoint; free text stays allowed.

### 8.3 Running them
- `realboom-qa/scripts/studio-sync.mjs` (Jenkins stage "Studio cases", before the API tests, only when `RUN_STUDIO`/the tag filter includes `@studio`): signs in as the QA admin, calls `GET /studio/cases/export`, and writes `qa-api/src/test/resources/features/studio/studio-cases.feature` (generated, not committed), one scenario per case:
  `@studio @ROU_ST_001 @<module> @regression|@smoke` with the steps `Given I am signed in as the QA admin` (or customer A/B; none for `NONE`), `When I send the studio request` (doc string: method, path, query, headers, body) and `Then the studio response meets the assertions` (doc string: assertions).
- `StudioSteps` (qa-api) sends the request to `gateway.url` with REST Assured and the `EvidenceFilter` (secrets masked, endpoint recorded), checks every assertion and reports ALL failed ones together.
- Safety, checked again in the runner: refused on `live`/`production`; the path must start with `/api/` and contain no `..`, scheme or host; forbidden headers refused; body at most 16 KB; at most 2000 cases; a case that needs a missing account is skipped, not failed.
- Studio cases are published like any scenario: their `testKey` is `<module>:studio:<tcId>`, workspace API. Test sets run them with the tag expression `@studio` (or `@studio and @smoke`).

## 9. Detail pages that need an id (screen tests)
Screens whose address holds an id (`/admin/change-requests/{id}`, `/wallet/admin/journals/{id}`, `/matrimony/subscription-plans/{id}/edit`, ...) are test cases like every other screen, listed in the same catalogs. Two columns follow `area` in a catalog line: `access` (`member`, always for these) and `idSource`:
`ROU_RW_044,access_management.user_detail,/access-management/users/{id},nav.items.users,uam,member,GET /api/v1/uam/users?page=0&size=1 | $.responseObject.content[0].id`

- **`path`** holds `{id}` exactly once; a line has an `idSource` if and only if its path has `{id}`. **`idSource`** = `GET <gateway path under /api/, with its query> | <JSON path of the id>`. Only a read-only GET is accepted (`IdSource` in qa-core and the generator both refuse anything else, a host, `..`, or a path outside `/api/`).
- **Scenario** (tag `@detail`, never `@live`, because the page would show a real record): sign in, `When I open the staff portal screen "<path>" using the id from "<idSource>"` (customer app: `the customer web app screen`), then the usual `... opened without a problem` step. The step signs in through the API as the QA admin (staff portals) or customer A (customer app), calls the list, takes the id of the first record, opens the screen with it and applies the usual checks (not the sign-in page, no error text, no untranslated key, scripts loaded). The report names the screen by its template (`/x/{id}`), never by the record.
- **Never creates data.** No record in the list: the scenario is SKIPPED with the reason (not failed). The list call answering a non-2xx status, or an answer that is not the expected shape, or an id that is not plain (`[A-Za-z0-9._:-]{1,100}`): the scenario FAILS with the status or the reason; the answer itself is never quoted in a message. No credentials configured: SKIPPED.
- The sweep "every screen of the staff portal sidebar" and the sidebar check (`check-screen-catalog.mjs`) ignore detail pages (they cannot be opened without an id); the duplicate-path check counts `{id}` paths like any other.
- Numbers and screen keys work as for the other screens. Where the app has its own screen key it is used (for example `admin.wallet.user-detail`, `admin.change-requests.detail`, `document_management.lifecycle_detail`); keys may have several dots and hyphens.
- Not covered yet: see "Detail pages not covered" in `realboom-qa/README.md` (each with its reason). Adding one later is one catalog line.

## 10. API documents (QA Automation > API documents)
A place to keep one markdown document per API area (module), next to the endpoint inventory.
- Documents (`config_qa_document`) gain `category` (`QA` default, or `API`) and `module` (nullable; an area tag or service name, pattern `^[a-z][a-z0-9-]*$`); name for API documents is `api-<module>`. `GET /documents?category=API`; `POST /documents` accepts `category` and `module` (existing uploads stay `QA`); new `DELETE /documents/{name}` (DELETE `CONFIG_QA_DOCUMENT_DELETE`; 404 when missing). Existing privileges stay: LIST/READ/CREATE.
- Screen: key `qa.api_documents`, route `/qa/api-documents`, permission `view_qa_api_documents` -> `CONFIG_QA_DOCUMENT_LIST`, label `nav.items.qaApiDocuments`. Left: the modules (from `GET /endpoints/filters`, plus every API document), each with its endpoint count and a "No document yet" state; right: the markdown (rendered safely with the existing `marked` setup, no raw HTML), an editor with live preview (create/replace behind CREATE, delete behind DELETE), the module's endpoints as a short table (method, path, tested yes/no) from the inventory, and links to the existing Swagger and Javadoc screens (`/api-docs`, `/api-docs/java-doc`).

## 11. Evidence (screenshots) per test in the portal
- The UI tests attach ONE screenshot per scenario to the Cucumber result (the final state of the scenario; on a failure that one is the failure screenshot), as `image/png` embedding named `screen` or `failure`. Personal data is blurred first on environments that mask (existing `ScreenshotMask`); `live` never uploads.
- `qa-publish.mjs` uploads each to the DMS (category `qa-evidence`, owner = the QA admin; at most 600 per run, largest 2 MB each, others skipped with a warning), removes the image data from the run payload and sends `evidence: [ { documentId, kind: "SCREEN"|"FAILURE", name } ]` (at most 3) on the scenario in `POST /runs`.
- The backend stores `evidence` in the scenario JSON (validated: documentId pattern `^[A-Za-z0-9-]{1,100}$`, kind enum, name at most 100) and returns it in the run detail and in `GET /test-cases/{id}` results. No new privilege: opening needs the DMS read privileges the run PDF already needs.
- Rider_Web shows the evidence as small "Screenshot" / "Failure screenshot" links on scenario rows (run detail) and in the test case detail, opened with the existing `rou-open-file` document opener; never inlined as HTML.

## 12. Response field names as built (what the web app reads)
Every answer is the standard envelope `{ success, message, responseObject, errorCode, ... }`; the shapes below are the `responseObject`. Times are ISO-8601 UTC strings, ids are strings, `null` fields are present (not omitted).
If this section and sections 4, 7 or 8 differ, this section is the real one.

```
Run summary (POST /runs answer, items of GET /runs, executions.lastRun):
  { id, environment, tags, status, total, passed, failed, skipped, durationMs, startedAt, jenkinsJob, jenkinsBuildNumber, jenkinsUrl,
    documentId, createdAt, release, suite, workspace, testSetId, triggeredBy, reportUrl }
GET /runs      { content: [Run summary], totalElements, totalPages, size, number, numberOfElements, first, last, empty }   (the older Spring page shape)
GET /runs/{id} Run summary + scenarios: [ { feature, name, tags, pilotId, status, durationMs, failureMessage, tcId, testKey, app, module, subModule,
                                            evidence: [ { documentId, kind (SCREEN|FAILURE), name } ] } ]

Test case item (GET /test-cases items, executive summary topRisks and slowest):
  { id, tcId, testKey, name, app, module, subModule, environment, suites: [string], status, iteration, passCount, failCount, skipCount,
    durationMs, lastRunAt, lastRunId, release, reportUrl, failureCategory, failureMessage }
GET /test-cases       { totals: { total, passed, failed, skipped }, items: [Test case item], page, size, totalElements, totalPages }
GET /test-cases/{id}  { testCase: Test case item,
                        history: [ { runId, release, startedAt, status, durationMs, failureMessage, reportUrl, evidence: [ { documentId, kind, name } ] } ] }

GET /overview  { mode, totals: Totals,
                 releases: [ { release, workspace, suite, environment, startedAt, passed, failed, skipped, total } ],
                 trend:    [ { date, passed, failed, skipped, runs } ],
                 volume:   [ { date, cumulativeScenarios } ] }
Totals         { total, passed, failed, skipped, successPct, failurePct, skippedPct, avgDurationMs }
GET /filters   { modules: [ { module, subModules: [string] } ], environments: [string], releases: [string], suites: [string] }

GET /failures  { totalFailed, byCategory: [ { category, count } ], byModule: [ { module, failed, total } ],
                 topFailing: [ { id, tcId, testKey, name, module, failCount, runCount, failureCategory, failureMessage, lastRunAt } ],
                 flaky: [ { id, tcId, testKey, name, module, passCount, failCount } ] }
GET /executions/test-sets  [ { testSetId, name, suite, workspace, lastRun: Run summary | null, totals: { total, passed, failed, skipped } } ]
GET /executive-summary     { generatedAt, workspace, release, environment, totals: Totals, previousRelease: { release, totals: Totals } | null,
                             headline: [code], topRisks: [Test case item], slowest: [Test case item], modules: [ { module, passed, failed, total } ] }
                           headline codes: NO_RUNS, ALL_GREEN, FAILURES_PRESENT, FAILURES_UP, FAILURES_DOWN, FAILURES_SAME, NO_PREVIOUS_RELEASE

Test set        { id, name, workspace, suite, tagExpression, description, createdBy, createdAt, updatedAt, version }   (GET/POST/PUT /test-sets, list = array)
Trigger result  { release, queued, queueUrl }                                                                          (POST /runs/trigger, POST /test-sets/{id}/run)

Endpoint inventory (GET /endpoints):
  { coverage: { documented, tested, untested, coveragePct, undocumentedTested, totalEndpoints, modulesCovered, subModulesCovered, mappedScenarios, lastSyncedAt },
    items: [ { id, method, path, privilegeName, module, subModule, documented, hitCount, callCount, lastHitAt, mappedTestKeys: [string], mappedCount } ],
    page, size, totalElements, totalPages }
GET /endpoints/{id}       the item fields + { description, operation, tests: [ { id, tcId, testKey, name, status, lastRunAt } ] }
GET /endpoints/filters    { modules: [ { module, subModules: [string] } ], methods: [string] }
POST /endpoints/sync      { received, created, updated, retired, merged, syncedAt }

Studio case (GET /studio/cases/{id}, POST/PUT/PATCH answers, items of GET /studio/cases/export):
  { id, tcId, name, description, module, subModule, suite, enabled, auth, method, path, query: {name: value}, headers: {name: value}, body,
    assertions: [ { type, path, name, expected } ], version, createdBy, createdAt, updatedBy, updatedAt }
GET /studio/cases   { items: [ { id, tcId, name, description, module, subModule, suite, enabled, auth, method, path, query, headers, assertionCount,
                                 version, createdBy, createdAt, updatedBy, updatedAt } ], page, size, totalElements, totalPages }
PATCH /studio/cases/{id}/enabled   body { enabled }   ->  Studio case

Documents:  list item { name, title, updatedAt, sizeBytes, category, module };  one { name, title, markdown, updatedAt, category, module }
            POST /documents body { name, title, markdown, category?, module? }; DELETE /documents/{name}
```
