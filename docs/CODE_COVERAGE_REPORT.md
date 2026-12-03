# Code coverage report (aggregated JSON)

`scripts/collect-coverage.mjs` gathers the coverage summaries that already exist on disk (it never runs tests) into one JSON document for the System > Code coverage screen.

```
node scripts/collect-coverage.mjs [--out coverage-report.json] [--only Rider_UAM,Rider_Web]
node scripts/collect-coverage.selfcheck.mjs      # asserts the collector against scripts/fixtures/coverage/
```

Default output: `build/coverage-report.json` at the repo root (`build/` is git-ignored). Exit code 0 even when projects are missing; 1 only when a coverage file is unreadable or invalid. A table (project, status, lines %, branches %, verdict against floor/target) is printed to stdout.

## Inputs

| Kind | Projects | File read |
|---|---|---|
| web | Rider_Web, Rider_AdminWeb, realboom-wallet-web, matrimonial-web-ops, matrimonial-web-customer, realboom-reports-web, rou-shared-lib (folder `Rider-angular-common`) | newest `coverage/**/coverage-summary.json` (also `projects/*/coverage/**` for the library) |
| backend | every `Rider_*` folder with a `build.gradle`, plus `matrimonial-api` | `build/reports/jacoco/test/jacocoTestReport.xml` |

Run `npm run test:coverage` (web) or `./gradlew clean coverage` (backend) first; stale or absent files give an old `measuredAt` or `status: "missing"`.

## Schema (`schemaVersion: 1`)

```json
{
  "schemaVersion": 1,
  "generatedAt": "2026-10-21T10:00:00.000Z",
  "source": { "gitBranch": "dev", "gitCommit": "51648d33" },
  "thresholds": { "floor": 70, "target": 90 },
  "projects": [
    {
      "key": "Rider_UAM",
      "kind": "backend",
      "status": "ok",
      "measuredAt": "2026-10-20T08:00:00.000Z",
      "metrics": {
        "lines": { "covered": 105, "total": 140, "pct": 75 },
        "statements": null,
        "branches": { "covered": 28, "total": 40, "pct": 70 },
        "methods": { "covered": 24, "total": 30, "pct": 80 },
        "instructions": { "covered": 230, "total": 300, "pct": 76.67 },
        "classes": { "covered": 5, "total": 6, "pct": 83.33 }
      },
      "groups": [ { "name": "com.example.pkg", "lines": { "covered": 10, "total": 40, "pct": 25 } } ]
    }
  ]
}
```

- `source.gitBranch` / `gitCommit` (short) are `null` when git is unavailable; no host name is recorded.
- `kind: "web"` projects have `statements` and `functions` (no `methods`, `instructions`, `classes`); `kind: "backend"` projects have `methods`, `instructions`, `classes` and `statements: null`.
- `status: "missing"` projects have `measuredAt: null`, `metrics: null`, `groups: []`.
- `pct` is `round(covered / total * 100, 2)`, always recomputed; `0` when `total` is 0.
- `groups` (web): top-level folders under `src/app` (or `src/lib` for the library), `(root)` for files directly in it, sorted by name. `groups` (backend): the 25 lowest-covered JaCoCo packages by line pct, only those with at least 20 lines.
- Only relative names are emitted: no absolute paths or user names.
- Adding a field is backwards compatible; changing or removing one bumps `schemaVersion`.

## Server API

Rider_ConfigService stores the collector document so the System > Code coverage screen can show history. Package `com.railcab.config.coverage` (domain / application / adapter.in / adapter.out). Data is platform-wide: there is no `tenant_id` on the table or collection.

| Endpoint | Privilege (operation) | Purpose |
|---|---|---|
| `POST /api/v1/config/coverage/runs` | `CONFIG_COVERAGE_RUN_CREATE` (CREATE) | Upload the collector document as the raw JSON body (not wrapped in `requestObject`). Returns 201 `{runId, createdAt, summary}`. |
| `GET /api/v1/config/coverage/runs?page=&size=` | `CONFIG_COVERAGE_RUN_LIST` (LIST) | Paginated summaries without documents, newest first (createdAt desc, runId asc). Default size 20, capped at 50. |
| `GET /api/v1/config/coverage/runs/{runId}` | `CONFIG_COVERAGE_RUN_READ` (READ) | Full document plus summary fields; 404 in the standard envelope when unknown. |

- Validation (400 with the standard `VALIDATION_ERROR` envelope, at most 20 problems): body at most 2 MB and a JSON object; `schemaVersion` 1; `generatedAt` and `thresholds{floor,target}` present; 1 to 100 projects with unique keys (`[A-Za-z0-9_.-]`, 1 to 80 chars); `kind` backend|web; `status` ok|missing; `pct` 0 to 100; `covered` <= `total`; ok projects need `lines` and `branches`, missing projects must have `metrics: null`; at most 60 groups per project.
- Server-set fields: `runId` (UUID), `createdAt` (injected Clock), `uploadedBy` (user id from the token, never the body), plus `gitBranch`, `gitCommit`, `projectCount`, `okCount`, `missingCount`, `belowFloorCount` (min(lines, branches) < floor), `atTargetCount` (both >= target), computed from the document's own thresholds. Missing projects count only as missing.
- Storage: table `config_coverage_run` (Flyway `V4__coverage_run.sql`, document in `jsonb`) with PostgreSQL; collection `config_coverage_run` with an index on `createdAt` desc in Mongo mode.
- Retention: `railcab.config.coverage.retained-runs` (env `CONFIG_COVERAGE_RETAINED_RUNS`, default 90, validated 1 to 1000). After each insert, at most one bounded batch (500) of runs beyond the newest N is deleted; the just-stored run is never deleted.
- Privileges (ids 925 to 927 in both `privilege.json` copies) are granted to SUPER_ADMIN only; grant them to other roles in Access management > Roles.

## Uploading from the collector (`--upload`)

```
COVERAGE_UPLOAD_TOKEN=<access token> node scripts/collect-coverage.mjs --upload https://<gateway-host>
```

- The document is POSTed to `<baseUrl>/api/v1/config/coverage/runs` as the raw JSON body with `Authorization: Bearer <token>`; the 201 answer's `runId` is printed. 15 second timeout; exit code 1 on a network error, timeout or any non-2xx answer (the message carries the HTTP status and the server's message, never the token).
- The token is read **only** from the environment variable `COVERAGE_UPLOAD_TOKEN`: it is never a command-line argument (those show up in process lists and CI logs), never read from a file in the repository and never printed. Keep it in the CI system's secret store.
- Intended CI setup: create a dedicated service account in Access management whose role holds only `CONFIG_COVERAGE_RUN_CREATE` (it can upload but cannot read runs or anything else), sign it in from the CI job and pass the access token as the secret. Accounts and tokens are created by an administrator; this repository does not create them. Use an https base URL.
- Viewing the uploaded runs on the System > Code coverage screen needs `CONFIG_COVERAGE_RUN_LIST` / `CONFIG_COVERAGE_RUN_READ`; the screen's "Upload run" button (a manual alternative to `--upload`, taking `build/coverage-report.json`) needs `CONFIG_COVERAGE_RUN_CREATE`.
- `node scripts/collect-coverage.selfcheck.mjs` covers the upload against a local `http.createServer` (success, HTTP 400, missing runId, timeout); no network is used.
