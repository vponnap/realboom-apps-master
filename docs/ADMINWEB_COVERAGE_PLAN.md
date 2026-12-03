# Rider_AdminWeb unit-test coverage plan

Goal: 90%+ statements, branches, functions and lines (never below 70%). No thresholds are configured yet; add them to `angular.json` (`test.options.coverageThresholds`) once a workstream-complete run proves the numbers.

## Setup done

`Rider_AdminWeb/angular.json` `test` target now has `coverageInclude: ["src/app/**/*.ts"]` (so never-imported files count as 0%) and `coverageExclude`:

| Pattern | Reason |
|---|---|
| `**/*.spec.ts` | tests themselves |
| `**/*-module.ts`, `**/*-routing-module.ts` | NgModule declarations / wiring, no logic (includes `remote-entry/admin-remote-entry-module.ts`, the federation exposed module) |
| `**/*.routes.ts` | route tables (data only) |
| `**/*.models.ts`, `**/*.model.ts`, `**/*.types.ts`, `shared/models/models.ts` | interface/type-only files, no runtime code |
| `shared/services/{notification,app-dialog,theme,toast}-service.ts` | one-to-three line re-exports of `rou-shared-lib` (tested there) |
| `layout/header/header.ts`, `layout/sidebar/sidebar.ts` | files whose whole content is commented out (the layout moved into Rider_Web's shell); they hold no executable code |
| `src/main.ts`, `src/environments/**` | bootstrap and environment constants |
| `src/testing/**` | test helpers (directory does not exist yet; reserved for shared test helpers) |

JSON cannot hold comments, so the reasons live here. `federation.config.mjs` is outside `src/app` and is not included anyway. `scripts/test-coverage.mjs` already writes `json-summary` (`coverage/rider-admin/coverage-summary.json`).

## True baseline (all `src/app/**/*.ts`, 49 spec files, 322 tests, full run about 55 s with 1 worker)

| Metric | Covered / total | % |
|---|---|---|
| Statements | 2965 / 10353 | 28.63 |
| Branches | 1854 / 5923 | 31.30 |
| Functions | 785 / 3327 | 23.59 |
| Lines | 2511 / 9046 | 27.75 |

(The earlier 38%/44% figure only counted files loaded by tests; the 0% files drag the true number down.) About 6535 uncovered lines to cover.

## Per-folder table (uncovered lines, descending; baseline)

| Folder | Files | Lines | Uncovered | Line % |
|---|---|---|---|---|
| train-admin (all) | 48 | 1773 | 885 | 50.1 |
| config-settings (all) | 18 | 1084 | 547 | 49.5 |
| finance | 5 | 527 | 527 | 0.0 |
| shared (all) | 40 | 815 | 435 | 46.6 |
| fare-engine | 2 | 398 | 398 | 0.0 |
| drivers | 8 | 391 | 369 | 5.6 |
| support | 3 | 361 | 361 | 0.0 |
| analytics | 2 | 305 | 305 | 0.0 |
| rides | 5 | 308 | 300 | 2.6 |
| fleet | 6 | 286 | 286 | 0.0 |
| notifications | 4 | 277 | 277 | 0.0 |
| change-requests | 6 | 335 | 209 | 37.6 |
| vendors | 3 | 179 | 179 | 0.0 |
| admin-users | 3 | 178 | 175 | 1.7 |
| audit | 3 | 209 | 175 | 16.3 |
| audit-events | 8 | 421 | 172 | 59.1 |
| auth | 5 | 142 | 135 | 4.9 |
| station-queue | 2 | 135 | 135 | 0.0 |
| vendor-portal | 5 | 135 | 135 | 0.0 |
| profile | 2 | 129 | 128 | 0.8 |
| scheduled-cabs | 2 | 97 | 97 | 0.0 |
| sos | 3 | 96 | 92 | 4.2 |
| dashboard | 1 | 84 | 84 | 0.0 |
| train-bookings | 2 | 82 | 82 | 0.0 |
| layout | 3 | 24 | 22 | 8.3 |
| customers | 3 | 138 | 13 | 90.6 |
| fleet-map | 4 | 132 | 12 | 90.9 |

Subfolders over 300 lines (uncovered / line %): config-settings/settings 310 (29.9%), shared/services 244 (39.3%), train-admin/bookings 19 (94.5%, 346 lines, done). Notable train-admin subfolders: refunds 140, class-commissions 132, dashboard 100, tdr 97, stuck-payments 94, travel-users 68, irctc-accounts 57, vikalp 52, reports 51, alerts 49. config-settings: faqs 128, cities 109, app-versions and banners 0 (done).

## Workstreams (about 2190 uncovered lines each; disjoint folders, so no shared files)

| WS | Folders | Uncovered |
|---|---|---|
| A | `train-admin/**`, `config-settings/**`, `drivers`, `support`, `layout`, `customers`, `fleet-map` | about 2209 |
| B | `finance`, `fare-engine`, `analytics`, `rides`, `fleet`, `notifications`, `scheduled-cabs` | 2190 |
| C | `shared/**`, `change-requests`, `vendors`, `admin-users`, `audit`, `audit-events`, `auth`, `station-queue`, `vendor-portal`, `profile`, `sos`, `dashboard`, `train-bookings` | 2136 |

Rules: only create/edit `*.spec.ts` under your own folders (plus a new shared helper only if you coordinate: prefer a local helper per area). Per-area run: `npm run test:coverage -- --include "src/app/<area>/**/*.spec.ts"`. One test run at a time in this app (never run two agents' runs concurrently; the full run is only 55 s). Final check: full run, then add `coverageThresholds` (90 for all four).

## Test-environment gotchas

- The builder warns that `buildTarget` uses the native-federation builder; harmless, specs still run and type-check.
- All specs share one module cache and one jsdom window (isolate: false): no `vi.mock` of relative imports; spy on real classes; restore spies/timers/globals in `afterEach`.
- The builder type-checks every spec: one broken spec breaks every run.
- Zoneless fixtures: call `fixture.changeDetectorRef.markForCheck()` after changing component fields, before `detectChanges()` (NG0100 otherwise).
- Components rendering `rou-doc-upload` need `RouDocumentService` and `ROU_CONFIG` stubs.
- `translate.onLangChange` is not an emitter: use `setTranslation(lang, {})` then `use(lang)`.
- Default 5 s timeout: heavy specs use `{ timeout: 30_000 }`.
- jsdom has no SVG geometry: stub `SVGElement.prototype` transform/width/height for d3.
- jsdom logs "Not implemented: navigation to another Document" on link clicks; harmless.
- Coverage needs a big heap: use `COVERAGE_HEAP_MB=6144 VITEST_MAX_WORKERS=1`.

## Workstream A result (done by the setup agent)

Folders: train-admin, config-settings, drivers, support, layout, customers, fleet-map. Before: lines about 33% (about 2209 uncovered). After (full run, 72 files, 498 tests, all passing): statements 97.1%, branches 86.5%, functions 96.1%, lines 97.8%.
Remaining branch gaps (below 90%) to finish before thresholds: train-admin/bookings/bookings.ts (b 56), pnr/pnr.ts (b 56), report-jobs/report-jobs.ts (b 79), reconciliation.ts (b 74), config-settings/settings/setting-value.formatter.ts (b 60), setting-validators.ts (b 80), setting-detail.ts (b 84), customers/customers.ts (b 65), customers.service.ts, fleet-map/fleet-map.ts (b 79, f 77) and fleet-map.constants.ts (f 0).

Shared helpers for all workstreams: `src/testing/component-test.helpers.ts` (`createInContext`, `partial<T>`, `pageOf`, `PrivilegeStub` with `changes$` for `*rouHasPrivilege`, `ROU_DOC_UPLOAD_TEST_PROVIDERS`). Extra gotchas: the privilege directive subscribes to `access.changes$`, so a stub needs it; `inject(ChangeDetectorRef)` fails outside a component, so screens using it must be built with `TestBed.createComponent` (declare the component, `NO_ERRORS_SCHEMA`, import `RouSharedLibModule`); build objects with `partial<Nested>(...)` using explicit generics.
