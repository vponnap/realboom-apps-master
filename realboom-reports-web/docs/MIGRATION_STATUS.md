# Migration status

Source (read-only): `D:\Personal\Important\Heuristq\rail-cab\2026_RailCab_ReportsWeb`. Direction: federated remote only (no shell, no
login), source components copied 1:1 with the allowed changes, shared pieces taken from rou-shared-lib where an equivalent exists,
restyled to look native in Rider_Web. Details: `MIGRATION.md`, `BACKEND_INTEGRATION.md`, `parity/*.md`.

## Done
- Scaffold (angular.json, native federation `railcab-reports` -> `./ReportsRoutes`, tsconfig, Dockerfile, nginx, headers, Jenkinsfile in `ops/jenkins`).
- Source copied with `tou-` names dropped; API base path `/api/v1/reports/**`; `PostService` adapters; routing with permission + audit key per screen.
- Areas: shared (list screen on rou-common-table), dashboard, system configuration, report configuration, templates + preview + custom fields + job logs + audit log, datetimepicker drop-in. Parity files in `docs/parity/`.
- i18n: 773 keys x 7 languages, parity checked by `scripts/merge-i18n-fragments.mjs --check`; no fragments pending.
- rou-shared-lib: `REPORTS_SCREEN_PRIVILEGES` + `view_reports`, rebuilt and synced to all consumers.
- Rider_Web: federation manifest, `reports` route (`view_reports`), nav section + items, 7-language nav strings, nav spec case.
- Quality gates (see the final report): ngc 0 errors; `ng test` 34 files / 268 tests green; `ng build` default and `--configuration realboom` green, `remoteEntry.json` and `luckysheet/` emitted; Rider_Web layout specs 22/22.

## Partial / not verified
- Visual result in Rider_Web (light, dark, RTL), the federation mount, Luckysheet asset URL, real API answers: no browser and no running reports backend were available.
- Gateway route for `/api/reports/**` is disabled until the privilege catalogue entries are approved; privilege codes are working names (BACKEND_INTEGRATION.md).

## Decisions needed from the user
1. List table lost column sorting, cell tooltips, numbered pager and row highlight (rou-common-table lacks them): accept or extend the lib (MIGRATION.md 4.3 b).
2. POST-only reads vs View/Manage roles; helper/aes path; host nginx `/reports-remote/` location and `luckysheet/` serving.
3. Native-speaker review of the AI-written hi/ta/te/kn/ml/ar texts.
