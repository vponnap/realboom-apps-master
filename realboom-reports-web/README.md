# realboom-reports-web

The reports portal of the platform: report configuration, templates, custom fields, system (data source / storage / mail)
configuration, generated reports with download and preview, job logs, audit (trace) logs and a statistics dashboard.

It is a **native-federation remote** (`railcab-reports`, exposed `./ReportsRoutes`) that **Rider_Web** loads and mounts at
`/reports`. Rider_Web owns sign-in, the session, privileges, theme, language, timezone, toasts, the page header and the idle
timeout; this app has no login, shell or sidebar of its own. It was migrated from the Angular 17 app `tou-reports-frontend`
(see [`docs/MIGRATION.md`](docs/MIGRATION.md)) and talks to **Rider_ReportService** through the API gateway
(`/api/v1/reports/**`, see [`docs/BACKEND_INTEGRATION.md`](docs/BACKEND_INTEGRATION.md)).

## Screens

| Screen | Route (under `/reports`) | Permission key | Audit screen key |
|---|---|---|---|
| Dashboard | `/home` | `view_reports_dashboard` | `reports.dashboard` |
| System configuration | `/csearch/SYSTEM_CONFIGURATION`, form `/system-config[/cre\|/:id]` | `view_reports_system_config` | `reports.system_config`, `reports.system_config_form` |
| Custom fields | `/csearch/REPORTS_CUSTOM_FIELDS`, form `/reports-custom-fields[/cre\|/:id]` | `view_reports_custom_fields` | `reports.custom_fields`, `reports.custom_fields_form` |
| Report templates | `/csearch/REPORTS_TEMPLATE`, form `/report-template[/cre\|/:id]` | `view_reports_templates` | `reports.templates`, `reports.templates_form` |
| Report configuration | `/csearch/REPORTS_CONFIGURATION`, form `/reports-config[/cre\|/:id]` | `view_reports_configs` | `reports.report_config`, `reports.report_config_form` |
| Generated reports | `/csearch/REPORTS` | `view_reports_generated` | `reports.generated_reports` |
| Audit logs | `/csearch/AUDITLOG` | `view_reports_audit_logs` | `reports.audit_logs` |

Every screen route has `permissionGuard` (`data.permission`) and `data.screenKey`; every action is wrapped in
`*rouHasPrivilege` with a code from `src/app/core/constants/reports-privileges.constants.ts`. The privilege codes are working
names until the catalogue entries are approved (BACKEND_INTEGRATION.md); until then no role holds them and the menu stays hidden.

## Where things are

- `src/app/remote-entry/` - the exposed module, the style-scope shell, the translation loader (bundles are compiled in and added to the host's `TranslateService` under the `reports` namespace; the host's asset folder does not serve a remote's files).
- `src/app/reports-generic/` - the form screens and the dialogs; `src/app/home/` - the dashboard; `src/app/shared/` - list table, filter panel, charts, upload, services (`PostService` is the only HTTP layer to the reports API).
- `src/app/core/` - permission guard, privilege and screen-key constants, the date-display guard spec.
- `src/assets/i18n/*.json` - 7 languages (en hi ta te kn ml ar). Add keys with `i18n-fragments/<name>.<lang>.json` and `node scripts/merge-i18n-fragments.mjs` (validates identical key sets and `{{params}}`); `--check` verifies the current files. Non-English text is AI-written: **needs a native-speaker review before production.**
- Dates are shown with `| rouDate` / `RouTimezoneService` (docs/TIMEZONE_CONTRACT.md); `core/utils/date-display-guard.spec.ts` fails on a raw `| date`.

## Run, build, test

Node 20.19+ (Angular 21).

```bash
npm install --legacy-peer-deps     # rou-shared-lib comes from the packed rou-shared-lib-0.0.1.tgz (git-ignored)
npx ng build                       # production (default); also: development | realboom | adityarailcab
npx ng test --watch=false
node scripts/merge-i18n-fragments.mjs --check
```

Run it for development by loading it into Rider_Web: add `"railcab-reports": "http://localhost:<port>/remoteEntry.json"` to a
local copy of Rider_Web's `public/federation.manifest.json` and `npx ng serve` here. (`ng serve` alone only shows the remote's
routes without a session: put an access token in `localStorage.access_token` and the privileges in `localStorage.user_privileges`.)

After rebuilding rou-shared-lib run `Rider-angular-common/build.sh` (it copies the tgz here and updates the lock integrity), then `npm install --legacy-peer-deps`.

## Deploy

- `Dockerfile`: Node 22 build with `ARG PROFILE=realboom`, then nginx. `nginx.conf` serves `remoteEntry.json` without caching and with CORS.
- `ops/jenkins/Jenkinsfile`: pipeline modelled on the wallet web one, host port 8106. The host nginx must proxy `/reports-remote/` to this container (like `/admin-remote/`), and Rider_Web's `federation.manifest.json` already lists `railcab-reports`.
- Deploy order: the reports service and gateway route (disabled until the catalogue is approved), then this remote, then Rider_Web.
