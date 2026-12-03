# Migration: `tou-reports-frontend` (Angular 17) -> `realboom-reports-web` (Angular 21)

Source (read-only): `D:\Personal\Important\Heuristq\rail-cab\2026_RailCab_ReportsWeb` (218 files, webpack module federation, remote
`tou-reports-frontend` exposing `./ReportsGenericModule`, plus its own standalone shell).
Target: this folder, a **native-federation remote only** (`railcab-reports`, exposed `./ReportsRoutes` ->
`src/app/remote-entry/reports-remote-entry-module.ts`, class `ReportsRemoteEntryModule`) mounted by Rider_Web at `/reports`.
Progress and resume point: `MIGRATION_STATUS.md`. Backend contract, privileges, open backend items: `BACKEND_INTEGRATION.md`.
Per-area parity detail (one row per component, deviations, API calls): `docs/parity/*.md`.

## 1. Principles (decided with the user)

1. **Remote only.** Rider_Web provides the shell: sign-in and session, privileges, page header and breadcrumb, sidebar, theme,
   language, timezone, toasts, idle timeout. None of that is rebuilt here.
2. **Copy 1:1, no functional change.** The source components, templates and logic are copied; the only allowed changes are
   Angular 21 / Material 21 / TS 5.9 mechanics, naming (`tou-` / Toucan dropped), translation keys (English text unchanged),
   `rouDate` for date display, the new API base path, and thin adapters for shell-level services.
3. **Look native in Rider_Web.** Templates and SCSS restyled with the host's CSS variables and class conventions, scoped under
   `.rpt-host`, RTL-safe (logical properties), dark mode through the host theme. Visual only.
4. Naming: files keep the source's `*.component.*` suffix and class names (the model classes `ReportTemplate`,
   `ReportConfiguration`... would otherwise collide with the components); `tou-` dropped (`TouPostService` -> `PostService`,
   `app-tou-loader` -> `app-loader`, pipe `touJsonBeautify` -> `jsonBeautify`). Deviation from the wallet app's file naming, on purpose.

## 2. Inventory and mapping

### Screens (route under the `/reports` mount)

| Source screen | Source route | New route | Permission key | Audit screen key |
|---|---|---|---|---|
| Dashboard (`home`) | `home` | `home` | `view_reports_dashboard` | `reports.dashboard` |
| Lists (common table) | `csearch/:id` (`SYSTEM_CONFIGURATION`, `REPORTS_CUSTOM_FIELDS`, `REPORTS_TEMPLATE`, `REPORTS_CONFIGURATION`, `REPORTS`, `AUDITLOG`) | `csearch/<ID>` one explicit route each (list name in `data.tableId`) | per list (see BACKEND_INTEGRATION) | per list |
| System configuration form | `system-config`, `/cre`, `/:id` | same | `view_reports_system_config` | `reports.system_config_form` |
| Custom fields form | `reports-custom-fields`, `/cre`, `/:id` | same | `view_reports_custom_fields` | `reports.custom_fields_form` |
| Report template form | `report-template`, `/cre`, `/:id` | same | `view_reports_templates` | `reports.templates_form` |
| Report configuration form | `reports-config`, `/cre`, `/:id` | same | `view_reports_configs` | `reports.report_config_form` |
| System config view / report config view / custom field view / template view / audit log view / job logs view / report preview / select product | dialogs opened by the list | dialogs (not routes, no audit key) | gated on the list | n/a |

### Components, services, pipes (source -> target)

| Source | Target | Kind |
|---|---|---|
| `reports-generic/*` (13 components, module, routing) | `src/app/reports-generic/*` | copied |
| `home/home.component` | `src/app/home/` | copied |
| `shared/tou-common-table`, `common-search`, `confirmation-dialog`, `chat`, `tou-doc-upload`, `tou-dashboard-graph`, `tou-loader` | `src/app/shared/{common-table,common-search,confirmation-dialog,chat,doc-upload,dashboard-graph,loader}` | copied, `tou-` dropped |
| `shared/tou-bread-crumb` | `src/app/shared/bread-crumb` | copied but **not rendered**: Rider_Web's layout shows the page title and breadcrumb (menu-driven) |
| `shared/service/tou-post.service` | `PostService` | copied + adapted (base URL, request cleaner, error toast, `getPriv`) |
| `shared/service/tou-table-searchview.service`, `tou-dashboard-graph.service`, `loader.service`, `localdata.service`, `aes-algorithm.service`, `notification.service` | same names, `tou-` dropped | copied |
| `shared/service/toast.service` + `toast-container` | `ToastService` adapter -> `RouNotificationService` (host `<rou-toast-host>`) | adapter; container not copied |
| `shared/service/tou-theme.service` | `ThemeService` adapter reading the host `data-theme-mode` | adapter |
| `shared/model.ts`, `api-enum.ts`, `material.module.ts`, `shared.module.ts` | same | copied (api-enum base path changed) |
| `shared/pipes` secret-mask, email-mask, json-beautify | same | copied |
| `shared/Interceptors` Base URL / Request cleaner / Error | folded into `PostService` (a remote cannot register interceptors on the host's HttpClient) | adapted |
| `@mat-datetimepicker/core` usage | `src/app/shared/datetimepicker` drop-in with the same selectors/inputs | replaced (no Angular 21 version exists) |

### Intentionally NOT migrated (and why)

| Source | Reason |
|---|---|
| `auth/*` (login, otp-screen, forgot-password, change-password), `auth.service`, `auth.guard`, RSA/AES/sha512 password helpers (`rsa-algorithm.service`, crypto-js, jsencrypt, js-sha512, `jwt-decode`) | Toucan's UAM login; Rider_UAM sign-in is owned by Rider_Web. The AES-GCM *field* encryption of system-configuration secrets (`aes-algorithm.service`) is kept: it is the reports backend's contract, not a login. |
| `token-refresh.service`, `idle-timeout.service`, `idle-timeout-dialog`, `session-expiry-dialog` | Session and idle timeout belong to Rider_Web (CLAUDE.md: no second idle timer). |
| `header`, `sidenav`, `side-menu.service`, `app.component`, `global-search.service` (header search), `tou-language.service`, `tou-theme` shell parts, `toast-container` | Shell; provided by Rider_Web. |
| `localObj` / `sessionObj` query-parameter hand-off (common table, home), `localStorage.token`, `p_reports`, `redirectUrl`, `goBackToUAM` | Toucan SSO hand-off. Removing it is a **security** fix: a crafted link could write arbitrary keys (including the session token) into localStorage. Privileges now come from the host session (`RouPrivilegeAccessService`). |
| Pipes `tou-card-mask`, `decrypt-pan`, `tou-currency`, `tou-date-format`, `tou-number-format`, `tou-text-mask`, `tou-enum-title-case`, `text-truncate` | Not used by any migrated screen (dead code). `tou-date-format` would also bypass the timezone contract. |
| `json-server`, `swagger-ui-dist`, `sockjs-client` | Dev mock / unused / SockJS factory was commented out. |
| Billing / merchant-policy endpoints in `APIPath` (`billing/*`) | Not called by any screen. |
| `bootstrap-grid.min.css`, `styles.scss` (2222 lines global), `typography.scss`, favicon, Toucan images | Global styles cannot be shipped by a remote; needed rules were moved into the components' scoped SCSS. |
| Chat websocket (`connectWebSocket`) | Copied inert: the original never called it either. |

## 3. Dependency upgrade table

Versions checked on the npm registry (`npm view`) against Angular 21.

| Package | Source | Target | Decision |
|---|---|---|---|
| @angular/* (core, common, forms, router, animations, cdk, material, platform-browser) | 17.3 | 21.2 | upgraded, mirrors realboom-wallet-web |
| `@angular/platform-browser-dynamic` | 17.3 | removed | `platformBrowser` bootstraps NgModules in 21 (see `main.ts`) |
| TypeScript | 5.4 | 5.9 | upgraded |
| @ngx-translate/core, http-loader | 16 | 17 | upgraded (host shares the instance; this remote loads its bundles with `setTranslation`) |
| rxjs, tslib, zone.js | 7.8 / 2.3 / 0.14 | 7.8 / 2.3 / 0.16 | zone.js kept (rou-shared-lib is zone based) |
| @angular-devkit/build-angular, ngx-build-plus, @angular-architects/module-federation | 17 | `@angular/build` 21 + `@angular-architects/native-federation-v4` | replaced (webpack MF -> native federation) |
| karma, jasmine, @types/jasmine | 6 / 5 | vitest 4 + jsdom 28 | replaced (as the other apps) |
| @mat-datetimepicker/core | 17 | none (latest 17.1 targets Angular 22 only) | replaced by `shared/datetimepicker` drop-in |
| ng-apexcharts / apexcharts | 1.15 / 3.54 | 3.2.0 / 8.3.1 (ng-apexcharts 3.2 peers apexcharts 6-8, Angular >=20) | upgraded |
| lucide-angular (+ `lucide`) | 0.522 | 1.0.0 (peers Angular 13-21) | upgraded; `lucide` core package not needed |
| ngx-mat-select-search | 8 | 9.0.0 (peers Material 17-22) | upgraded |
| luckysheet 2.1.13, luckyexcel 1.0.1 | same | same | kept: framework-agnostic UMD; loaded lazily by the preview and **skipped from federation sharing** (`federation.config.mjs`) |
| file-saver / @types/file-saver | 2.0.5 / 2.0.7 | same | kept |
| cron-validator | 1.4.0 | 1.4.0 | kept |
| pako, @types/pako | 2.1 | removed | no migrated screen imports it |
| @stomp/stompjs | 7.3 | 7.3 | kept (inert chat client) |
| sockjs-client, @types/sockjs-client | 1.6 | removed | unused (factory commented out in the source) |
| crypto-js, jsencrypt, js-sha512, jwt-decode, json-server, swagger-ui-dist, @types/crypto-js | various | removed | Toucan login helpers / dev tooling |
| bootstrap, bootstrap-icons | 5.3 | 5.3 | dev-serve only; the host provides them at runtime |
| rou-shared-lib | n/a | file: tgz (rebuilt with the reports privilege keys) | new |
| libphonenumber-js | n/a | 1.11 | peer dependency of rou-shared-lib |

## 4. Behaviour parity

Per-area tables (every component: `copied 1:1` / `copied with mechanical Angular 21 changes` / `restyled` / `adapter used`,
deviations, and every API call -> where it lives now -> the privilege it needs) are in `docs/parity/`:
`shared.md`, `dashboard.md`, `system-config.md`, `report-config.md`, `templates.md`, `datetimepicker.md`.
### 4.1 Parity matrix (one line per component)

Legend: **1:1** copied unchanged in logic and template structure; **mech** mechanical Angular 21 / Material 21 / TS 5.9 changes
(`standalone: false`, strict-template fixes, `opts?.`...); **style** restyled (host CSS variables, scoped SCSS, RTL logical
properties); **i18n** strings moved to `reports.*` keys, English identical; **adapter** uses an adapter or the lib; **lib** rendering
reused from rou-shared-lib.

| Component / service | Parity |
|---|---|
| `CommonTableComponent` (generic list screen, 6 lists) | logic 1:1 (search body, searchAfter map, delete, CLOUD/direct download, retry, sync); mech; style; i18n; **lib** (`rou-common-table`, `rou-table-footer`, `RouAppDialogService.confirm`); adapter (privileges via `*rouHasPrivilege`, dates via `rouDate`). Feature gaps: see 4.3 (b) |
| `CommonSearchComponent` (filter panel) | 1:1 logic; mech; style; i18n; unused `DatePipe` removed |
| `ConfirmationDialogComponent` | **replaced by lib** `RouAppDialogService.confirm` (component deleted) |
| `BreadCrumbComponent` | deleted: the host layout shows the breadcrumb |
| `LoaderComponent` + `LoaderService` | ported locally (the lib has no overlay spinner for a remote); mech; style (icon instead of the Toucan logo image) |
| `DocUploadComponent` | ported locally (`rou-doc-upload` is bound to DMS); mech; style; i18n; wrapped in `*rouHasPrivilege` |
| `ChatComponent` + `NotificationService` | inert exactly like the source (websocket never connected); mech; style; i18n; stomp/audio code removed |
| `DashboardGraphComponent` + `DashboardGraphService` | 1:1 logic; mech (apexcharts 8 types); style; i18n (chart titles); adapter `ThemeService` |
| `HomeComponent` (dashboard) | 1:1 logic; mech; style; i18n; adapter (`PostService`, `ToastService`, `RouPrivilegeAccessService`) |
| `SystemConfigurationNewComponent` | 1:1 flow/validation/encryption order; mech; i18n; constants + pure helpers extracted; style (SCSS rewritten on host variables); `*rouHasPrivilege` |
| `SystemConfigViewComponent` | 1:1; mech; i18n; style; privilege on Edit |
| `ReportsConfigurationNewComponent` | 1:1 (steps, cron, joins, filters, instant/preview); mech; i18n; constants/helpers extracted; style; privileges; Luckysheet via `LuckysheetLoaderService` |
| `ReportConfigurationViewComponent`, `SelectProductComponent` | 1:1; mech; i18n; style |
| `ReportTemplateComponent`, `ReportTemplateViewComponent` | 1:1; mech; i18n; style; images -> bootstrap-icons/CSS; Luckysheet loader |
| `ReportPreviewComponent` | 1:1; mech; i18n; style; Luckysheet loaded on demand (`luckysheet/` assets) |
| `ReportsCustomFieldsNewComponent`, `ReportsCustomFieldConfigViewComponent` | 1:1; mech; i18n; style; privileges |
| `JobLogsViewComponent`, `AuditLogViewComponent` | 1:1; mech; i18n; style; dates through `rouDate` |
| `MaskSecretPipe`, `EmailMaskPipe`, `JsonBeautifyPipe` | 1:1; mech |
| `PostService` | adapted (base URL, request cleaning, error toast, `getPriv` -> privilege code); all `doXxx` methods kept |
| `TableSearchviewService` | column maps -> translation-key maps in constants; paths/index names kept; dead methods removed |
| `AesAlgorithmService`, `LoaderService` | 1:1 |
| `ToastService`, `ThemeService` | adapters (`RouNotificationService`, host `data-theme-mode`) |
| `DatetimepickerModule` (`matDatetimepicker`, `mat-datetimepicker`, `mat-datetimepicker-toggle`) | **replaced**: drop-in with the same selectors/inputs, see `docs/parity/datetimepicker.md` |

### 4.2 Shared components mapping (rou-shared-lib first)

| Source component / service | Now |
|---|---|
| `tou-common-table` grid | reused from lib: `rou-common-table` |
| numbered pager + page size | reused from lib: `rou-table-footer` |
| `confirmation-dialog` | reused from lib: `RouAppDialogService.confirm` |
| toast service / container | reused from lib: `RouNotificationService` (host `<rou-toast-host>`), thin `ToastService` adapter |
| privilege checks (`getPriv` bit string) | reused from lib: `*rouHasPrivilege`, `RouPrivilegeAccessService` |
| `date` pipe / date formatting | reused from lib: `rouDate`, `RouTimezoneService` |
| theme service | reused from host/lib, thin `ThemeService` adapter |
| `tou-doc-upload` | ported locally: `rou-doc-upload` is bound to Rider_DMS documents, the reports upload is a multipart post of a `ReportsMetadata` |
| `tou-loader` / `LoaderService` | ported locally: no overlay spinner in the lib/host |
| `common-search` | ported locally: per-list domain filters, no lib equivalent |
| `chat` / `NotificationService` | ported locally (inert), no equivalent |
| `dashboard-graph` (+ service) | ported locally: ApexCharts wrapper, no equivalent |
| `aes-algorithm` | ported locally: reports backend field-encryption contract |
| `PostService` | ported locally as the one HTTP layer to the reports API |
| `bread-crumb`, `LocaldataService`, token/idle/session services | deleted (host / unused) |

Counts: **reused from lib 7**, **ported locally 7**, **added to lib 0**, deleted 4. (The only lib change in this migration is the new
`REPORTS_SCREEN_PRIVILEGES` key set in `rou-privilege-map.ts`.)

### 4.3 Deviations from the source (complete list; per-area detail in `docs/parity/*.md`)

**(a) Bug fixes of source defects** (behaviour that could never have worked or leaked):
- Common table: `nextPage()` fetched page index `currentPage` instead of `currentPage - 1` (all paging now goes through `goToPage`); `search()` called `sidenav.close()` on a non-existent sidenav and threw after the data was set; the Retry button was shown on every list (would throw outside generated reports), now only on generated reports; Cancel in the confirm dialog reloaded the page (removed).
- Dashboard graph: dark mode never matched (`dark-theme` vs `dark_mode`); the theme subscription leaked.
- Report config: the Luckysheet readiness poll never gave up (now stops after 100 tries with a toast); a debug-only theme toggle that fought the host theme removed; Angular 21 template fixes (`[(ngModel)]` with a conditional, `?.length`).
- Template form: leaked 100 ms timers cleared on destroy. System config: `console.log` of the encrypted configuration removed; the view dialog's hard-coded "b" base directory now shows the mount path.
- Common search: an input without `name` made `ngModel` throw inside the form.

**(b) Features dropped from the list table because `rou-common-table` / `rou-table-footer` lack them - NEEDS A USER DECISION:**
column sorting (the source's client-side `matSort` on the current page), per-cell tooltips, numbered page buttons and the last-page button,
row highlight on the clicked/deleted row. The lib was not extended (a lib change means rebuilding the tgz for six consumer apps).
Options: accept, or add them to the lib backward-compatibly (`Rider-angular-common/build.sh` + reinstall in the consumers).

**(c) Privilege additions** (the source decided by one bit string per page; actions are now individually gated, so some behave stricter):
Edit needs the `...Update` code (the source showed it to everyone); View is not offered on generated reports (the source had no view privilege
there); Next Step / Review & submit need the create or update code because each "Next" saves a draft; upload components need
`REPORTS_FILE_UPLOAD_CREATE`; "Recent activity" on the dashboard needs `REPORTS_GENERATED_QUERY`; template live preview and report preview
need their preview codes; Fetch Merchant Details uses `REPORTS_SYSTEM_CONFIG_CONNECTION_CREATE` (assumed).

**(d) Security fixes:** the `localObj` / `sessionObj` query-parameter hand-off (common table, home) that wrote arbitrary keys into
localStorage is removed; reads of `localStorage.token`, `p_reports`, `redirectUrl`, `email` removed; the bearer header is no longer built in
components (the host interceptor adds it); the Toucan "back to UAM" navigation removed.

**(e) Other, unavoidable:** page banners and breadcrumb not rendered (host shows them); images under `assets/` replaced by bootstrap-icons /
CSS (a remote's assets are not served); sounds dropped; the single `csearch/:id` route split into one route per list (own permission and audit
key); chat/websocket inert as in the source; the `.component` file suffix kept (class names collide with the models otherwise); placeholder
examples and enum codes untranslated by rule; source typos kept in the English text.


## 5. Open items

See `BACKEND_INTEGRATION.md` ("Open items") and the "Open items" of each parity file.
