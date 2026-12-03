# Parity: `shared` area (shared components, services, generic list screen)

Source: `2026_RailCab_ReportsWeb/src/app/shared/*` (Angular 17). Target: `realboom-reports-web/src/app/shared/*`.
Namespace for translations: `reports.common.*` (fragment merged into `src/assets/i18n/*.json`, 7 languages, AI-written, needs native-speaker review).

## Shared components mapping (rou-shared-lib first)

| Source piece | Now | Feature-gap notes |
|---|---|---|
| `tou-common-table` grid (mat-table) | **reused from lib**: `rou-common-table` (grid, `#rowActions` template) | Gaps, not added to the lib (see Deviations): no sortable column headers (the source's client-side `matSort` on the current page), no per-cell tooltip, no row highlight, empty cell shows the lib's dash. |
| `tou-common-table` numbered pager + page-size select | **reused from lib**: `rou-table-footer` | Footer has first/prev/next + size select; the numbered page buttons `1 2 3` and the "last page" button do not exist. |
| `confirmation-dialog` | **reused from lib**: `RouAppDialogService.confirm` (danger variant) | The copied dialog's `window.location.reload()` on Cancel is gone (it would reload the host). Component deleted. |
| `ToastService` (toast container) | **reused from lib**: `RouNotificationService` through the existing tiny adapter `ToastService` | none |
| `ThemeService` | **reused from host/lib**: attribute watcher adapter (existing) | none |
| `\| date` | **reused from lib**: `RouTimezoneService.formatDateTime` / `\| rouDate` | none |
| privilege checks (`getPriv` bit string) | **reused from lib**: `*rouHasPrivilege`, `RouPrivilegeAccessService` | none |
| `bread-crumb` | **deleted**: the host layout shows the breadcrumb | none |
| `LocaldataService` (`assets/db.json`) | **deleted**: unused after the copy | none |
| `NotificationService` (stomp websocket + audio) | reduced to an inert chat adapter (same name) | the websocket was never connected in the source; stomp/audio code removed |
| `doc-upload` | **ported locally**: `rou-doc-upload` is bound to Rider_DMS (`RouDocument` value, DMS endpoint, category/owner), the reports upload posts multipart to `/files/upload` and its value is `ReportsMetadata`; not composable | kept selector `app-doc-upload` and inputs |
| `loader` + `LoaderService` | **ported locally**: the lib/host expose no overlay spinner for a remote | selector `app-loader` kept (other areas use it) |
| `common-search` filter panel | **ported locally**: domain-specific per-list filters in a side dialog; `rou-lookup-dialog`/stat components do not fit | |
| `chat` | **ported locally**: no equivalent | inert, as in the source |
| `dashboard-graph` + service | **ported locally**: ApexCharts wrapper, no lib equivalent | see `dashboard.md` |
| `aes-algorithm` service | **ported locally**: no equivalent | |
| `PostService` | adapter (existing): HttpClient wrapper with the reports base URL | |

Counts: reused from lib 7 (common-table grid, table footer, app-dialog confirm, notification, privileges directive/service, rouDate/timezone, theme via host) / ported locally 7 (doc-upload, loader, common-search, chat, dashboard-graph (+service), aes, post adapter) / added to lib 0.

## Component / service / pipe table

| Piece | Status |
|---|---|
| `common-table` (`CommonTableComponent`) | copied with mechanical Angular 21 changes (`standalone: false`) + rendering moved onto `rou-common-table` / `rou-table-footer`; restyled (host list classes `table-surface`, `btn-accent`, `row-action-btn`); adapter used (`RouAppDialogService`, `RouTimezoneService`, `*rouHasPrivilege`, `TranslateService`). Logic kept: search body building, searchAfter map, delete flow, CLOUD vs direct download, retry job, manual sync, `askRow`/chat. |
| `common-search` | copied with mechanical changes (`standalone: false`, `ViewEncapsulation.None` for the overlay panel); restyled; translated; `name="desc"` added to an input that had none |
| `chat` | copied with mechanical changes; restyled; translated; sound removed; user e-mail from `user_data` |
| `doc-upload` | copied with mechanical changes; restyled; translated; upload box wrapped in `*rouHasPrivilege="fileUploadCreate"`; still posts through `PostService.uploadFile` and sets no Authorization |
| `loader` | copied with mechanical changes; restyled (logo image replaced by an icon, theme variables) |
| `dashboard-graph` + `dashboard-graph.service` | see `dashboard.md` |
| `pipes`: `secret-mask`, `email-mask`, `json-beautify` | copied with mechanical changes (`standalone: false`); output no translatable text. The other source pipes were unused by any migrated screen and were dropped. |
| `shared.module.ts` | copied with changes: imports/re-exports `RouSharedLibModule` (gives every screen `*rouHasPrivilege`, `rouDate`) and `TranslateModule`; `LucideAngularModule.pick(icons)` unchanged (lucide-angular 1.0.0 keeps `pick`/`icons`/`LucideIconData`); `NgApexchartsModule` unchanged (still the module in ng-apexcharts 3.2); declarations of deleted components removed |
| `material.module.ts` | untouched (datetimepicker import owned by another agent) |
| `model.ts`, `api-enum.ts` | copied; `TAmount` no longer reads `currencyCode` from storage (class unused) |
| `table-searchview.service` + new `table-searchview.constants.ts` | copied with changes: column maps became translation-key maps; API paths, index names and the privilege behind each action are constants; `isXAllowed`/`getPriv`, banner title/subtitle/icon methods, `getDisplayedColumns`, `goToCreate`, `goToInq` removed (dead or replaced by the directive) |
| `loader.service`, `aes-algorithm.service`, `post.service`, `toast.service`, `theme.service` | `loader`/`aes` copied 1:1; `post`/`toast`/`theme` are the existing adapters |
| `utils/host-user.util.ts` (new) | reads the signed-in e-mail from Rider_Web's `user_data` |

## Deviations

1. Page banner (icon, title, subtitle, header background) of the list screen not rendered: the host shows title and breadcrumb. `getHeadTitle/getSubHeadTitle/getHeadIcon`, the lucide icon map and the `report-header-bg` styles are deleted as dead.
2. `localObj` / `sessionObj` query-param storage hand-off removed from the list screen (a link could overwrite the host session); `localStorage.token` read in `toggle`/`downloadReport`/`dashboard-graph`/`notification` removed; the `Authorization` and `Content-Type` headers of `downloadReport` removed (host interceptor adds the bearer, Angular sets the content type); `localStorage.email` read for the chat replaced by the e-mail in `user_data`; `localStorage.token` read in `common-search` removed.
3. Table list name read from `route.snapshot.data['tableId']` when no `id` param.
4. Rendering on `rou-common-table`/`rou-table-footer` (see mapping): lost versus the source, because the lib has no equivalent and it was not extended (a lib change needs a rebuild of the tarball for six consumer apps while other agents run; left for the coordinator): column sorting, cell tooltips, numbered page buttons and last-page button, `highlight-row` on the clicked/deleted row (state `highlightIndex` kept). Pagination now always goes through `goToPage`, which also fixes the source's `nextPage()` bug (it fetched page index `currentPage` instead of `currentPage - 1`).
5. Retry button is offered only for the generated-reports list (privilege `generatedRetryCreate`); the source showed it on every list for rows whose `fileStatus` was not `GENERATED`, where it would have thrown.
6. `Ask AI about this row` keeps working as in the source (inert chat). It is not behind a privilege (it calls no endpoint).
7. Remaining actions: View is not offered on the generated-reports list (the source's `isInqAllowed` had no case for it, so it was always hidden); Edit now needs the matching `...Update` code (the source offered it to everyone).
8. Sounds (`assets/audio/*`) dropped: a remote's assets are not served by the host.
9. Toast container at the bottom of the list screen removed (nothing pushed to it any more; the host renders toasts).
10. Confirm-delete dialog is `RouAppDialogService.confirm`; Cancel no longer reloads the page.
11. `common-search`: unused `DatePipe` injection removed (date guard); unused `token`; the template-description input got `name="desc"` (without a name the `ngModel` throws inside the form).
12. `NotificationService`: stomp client, audio, `/api/notifications` calls and the `notifications` localStorage cache removed; the transport was never connected in the source and stays inert (`sendMessageToBackend` does nothing, `chatResponse$` never emits).
13. `search()` no longer calls `sidenav.close()` (there is no sidenav in the template; in the source it threw after the data was already set).
14. `dashboard-graph` chart theme: dark mode is detected from `dark_mode` (what `ThemeService` emits); the source compared with `dark-theme`, so it never switched. Previous theme subscription is now unsubscribed on refresh and destroy.
15. Texts: all user-visible strings through `reports.common.*` keys; English identical to the source. Added accessible labels (`aria-label`) for pager and icon buttons.

## API calls of the area

| Source endpoint | New path (under `/api/v1/reports`) | Lives in | Privilege |
|---|---|---|---|
| list read (POST) `/elastic-search/getall/{systemconfig,reportcustomfieldconfig,reportconfig,reportsmetadata,templateconfig,auditlog}` | same suffix | `common-table` via `PostService.doPostGetAll` | list's query code (`systemConfigQuery`, `customFieldQuery`, `configQuery`, `generatedQuery`, `templateQuery`, `auditLogQuery`) |
| list search (POST) `/elastic-search/nestedsearch/<index>` | same suffix | `common-table.search` | same query codes |
| delete (POST) `/system-configuration/delete`, `/custom-field-config/delete` (unused), `/reports-configuration/delete`, `/template-config/delete` (unused) | same | `common-table.confirmDelete` | `systemConfigDelete`, `configDelete` (`customFieldDelete`, `templateDelete` exist but the source offered no delete there) |
| download (POST) `/download-report` | same | `common-table.downloadReport` | `generatedDownloadCreate` |
| retry job (POST) `/jobs` | same | `common-table.retryReport` | `generatedRetryCreate` |
| manual sync (POST) `/elastic-search/manual-sync` | same | `common-table.refresh` (no UI trigger, as in the source) | `syncCreate` |
| product names (GET) `/system-configuration/products/available` | same | `common-search.getProductNames` | `systemConfigQuery` (used by the filter panel of every list; confirm in the backend catalogue) |
| file upload (POST multipart) `/files/upload` | same | `doc-upload` via `PostService.uploadFile` | `fileUploadCreate` |
| presigned URL download (GET, absolute URL from the response) | external | `common-table.downloadFromPresignedUrl` | none (signed URL) |

## Not verified / open items

- No browser and no running backend: the look in Rider_Web (light/dark/RTL), the federation mount and the overlay classes (`rpt-host`, `custom-dialog-animation`) are untested.
- Specs: see the final report for counts; the worker pool of vitest crashed repeatedly while other agents were running tests, so the numbers come from single-file runs.
- Add column sorting / tooltip / numbered pager / row highlight to `rou-common-table` / `rou-table-footer` backward-compatibly if the user wants them back (needs `Rider-angular-common/build.sh` and reinstall in each consumer).
- `/system-configuration/products/available` is used by every filter panel, so a role with only a list privilege needs `systemConfigQuery` for the product drop-down; consider a dedicated privilege.
- The retry call goes through `previewReport` (blob) as in the source, so `res.status` is the HTTP status and the success branch (`'QUEUED'`) is never taken: the toast shows the "unexpected job status" warning even when the job was accepted. Same as the source; fix needs the backend contract.
- `nextPage`/`previousPage` of the source were dropped (footer uses `goToPage`); paging inside a filtered result is not wired, as in the source.
