# Parity: templates, custom fields, job logs, audit log, report preview

Namespaces: `reports.templates.*`, `reports.customFields.*`, `reports.jobLogs.*`, `reports.auditLog.*`, `reports.preview.*`
(merged into the 7 language files; the English text is identical to the source).
Source: `2026_RailCab_ReportsWeb/src/app/reports-generic/{report-template,report-template-view,report-preview,reports-custom-fields-new,reports-custom-field-config-view,job-logs-view,audit-log-view}`.
Target: the same folder names under `realboom-reports-web/src/app/reports-generic/`.

## Components

| Component | State |
|---|---|
| `report-template/` (form: PDF + XLSX specification, logo upload, live preview) | copied with mechanical Angular 21 changes (`standalone: false`, `OnInit/OnDestroy` declared) + i18n + privileges; restyled (host variables, logical properties, bootstrap-icons instead of `assets/icons/*.svg` images, page banner removed). Option arrays and routes moved to `report-template.constants.ts`; border-style labels are shown through key map `BORDER_STYLE_OPTIONS` (code unchanged). `luckysheet` now loaded on demand (see Spreadsheet below). adapter used: `ToastService`, `PostService`, `RouPrivilegeAccessService`, `TranslateService` |
| `report-template-view/` (read-only dialog) | copied with mechanical changes (`standalone: false`, `ViewEncapsulation.None`) + i18n + privilege on Edit; restyled (host variables; `assets/icons/*.svg` images -> bootstrap-icons; the `header_bg_img.svg` background -> CSS gradient). Edit navigates inside the mount prefix (`reports/report-template/<id>`, unchanged text) |
| `report-preview/` (generated report preview dialog) | copied with mechanical changes + i18n + privilege; restyled. Pure logic moved to `report-preview.helpers.ts` (`resolvePreviewFormat`, `splitCsvLine`, same code); constants in `report-preview.constants.ts`. New: `luckysheet-loader.service.ts` + `.constants.ts` (lazy loading of the spreadsheet viewer) |
| `reports-custom-fields-new/` (custom field config form) | copied with mechanical changes (`standalone: false`) + i18n + privileges; restyled; page banner removed. Constants -> `reports-custom-fields-new.constants.ts` |
| `reports-custom-field-config-view/` (read-only dialog) | copied with mechanical changes (`standalone: false`, `ViewEncapsulation.None`) + i18n + privilege on Edit; restyled |
| `job-logs-view/` (execution log dialog) | copied with mechanical changes + i18n; restyled (host variables, Bootstrap cards). There is no retry button in the source, so none exists here |
| `audit-log-view/` (trace log dialog) | copied with mechanical changes + i18n; `date` pipe -> `rouDate` (pattern unchanged, in `audit-log-view.constants.ts`); `atob` decoding and header stringify in `audit-log-view.helpers.ts` (same code); restyled (the fixed-width fixed-position header became a sticky header) |

Features compared line by line (all kept): product select / read-only product in edit mode, reset product, template name / description / header / watermark / footer text patterns, PDF and XLSX tab switch (keeps product, name, description and resets the rest), paper size / orientation / font family / title, header and body font size (body size options disabled when `>=` the header size), header / row-strip / border colour pickers synced with their HEX inputs (HEX pattern + required), row-strip colour only when row striping is on, border style select, five display toggles (PDF) and six advanced toggles (XLSX), sheet name, XLSX header font family / size, body font family / size, logo upload via `<app-doc-upload>`, live preview on every change (`template-config/preview`, PDF in an iframe, XLSX in luckysheet), Save (create or update), Cancel, Reset Template. Custom fields: collection rows with autocomplete + validation (`invalidCollection`), field rows with autocomplete + validation (`invalidField`), duplicate collection / field-name detection (`duplicateEntrySourceCollections`, `duplicateEntryFieldNames` are plain properties set by `checkDup*`, not pipes), edit / save-row / delete row, sensitive / filterable shown read-only (the toggles are commented out in the source and stay so), add collection/fields helpers (unused buttons stay commented out as in the source). No drag and drop and no test-connection *button* exist in the source for these screens (the connection test is called when a product / collection is chosen).

## Spreadsheet preview (luckysheet / luckyexcel)

* The source listed `luckysheet` in `angular.json` `scripts` (`plugins/js/plugin.js` = jQuery + plugins, then `luckysheet.umd.js`) and `styles` (`pluginsCss.css`, `luckysheet.css`). A federated remote cannot add global scripts/styles to the host page.
* Bundling `luckysheet.umd.js` through `import('luckysheet/...')` was not used: it is a global-script build that needs `plugin.js` (jQuery as a global) first, and under esbuild's CommonJS wrapper the jQuery global would not exist; it could not be verified without a browser.
* Chosen minimal replacement (same scripts, same order, same CSS): `angular.json` `assets` copy `node_modules/luckysheet/dist/{css,plugins}/**` and `luckysheet.umd.js` to `<remote root>/luckysheet/`; `LuckysheetLoaderService` adds the two stylesheets and the two scripts to `document.head` the first time a spreadsheet preview opens (URL resolved from `import.meta.url`, i.e. the remote's own origin) and removes the stylesheets when the dialog/form is destroyed. `luckyexcel` is a normal ES import and is bundled into the remote (`skip` in `federation.config.mjs`, already there). `src/typings/luckyexcel.d.ts` is unchanged and still compiles.
* `pako` is not imported by any source component (the brief said it might be); nothing added to `package.json`.
* NOT verified in a browser: that the luckysheet assets are served under the remote's base URL by the nginx image and by Rider_Web's federation loader, and that the plugin script defines jQuery without clashing with a host `$`.

## Deviations

| # | Deviation | Reason |
|---|---|---|
| 1 | Page banner of the template form (icon, "Report Template Configuration", subtitle, Hide Presets / Reset / Export / Preview / Save Configuration buttons) is not rendered | host header shows title and breadcrumb; the five banner buttons had no click handler in the source, the real Save / Reset / Cancel buttons at the bottom are kept |
| 2 | Custom field form banner ("Report Custom Fields Configuration" + subtitle + icon) not rendered | same; keys `reports.customFields.title` / `subtitle` are therefore unused (left in the language files) |
| 3 | After saving a template the form navigates to `/reports/csearch/REPORTS_TEMPLATE` (source: `/csearch/REPORTS_TEMPLATE`) | the app is mounted at `/reports` in Rider_Web (mount prefix, mechanical) |
| 4 | Live preview (`template-config/preview`) is skipped when the user lacks `REPORTS_TEMPLATE_PREVIEW_CREATE`, and the preview card is hidden | privilege rule; the form itself still works |
| 5 | Report preview dialog requests nothing without `REPORTS_GENERATED_PREVIEW_CREATE` and then shows "Preview is not available." | privilege rule (the list also gates the row action) |
| 6 | luckysheet loaded on demand from copied assets instead of `angular.json` scripts/styles | federation (see above). The 100 ms wait-for-container timers are now cleared on destroy (they leaked in the source) |
| 7 | Toast titles / alert text / sheet names / default dialog title come from translation keys (`TranslateService.instant`) | i18n rule; text unchanged in English |
| 8 | `date` pipe in the audit dialog replaced by `rouDate` with the same pattern | timezone contract. `loggedDateTime` is shown as the API sends it (a `LocalDateTime` without offset is shown as written, an instant with `Z` is converted) |
| 9 | Border style select shows a translated label (key map) instead of the English label from a component object | i18n; the backend code (`NONE`, `SOLID`) is unchanged |
| 10 | Images `assets/icons/*.svg`, `assets/file-icon.svg`, `assets/images/header_bg_img.svg` replaced by bootstrap-icons / CSS gradient | assets are not served for a remote |
| 11 | `rouHasPrivilege` added on: Save (template / custom field), Edit in the two read dialogs, row Save in the custom field form, the live preview card | privilege rule |

No `localObj` / `sessionObj` / `localStorage` hand-off, `token`, `p_reports`, `email` or `redirectUrl` code existed in these components.

## API calls

Base: `environment.reportsApiUrl` + `/api/v1/reports` (see `shared/api-enum.ts`).

| Source endpoint | New path | Called from | Privilege code |
|---|---|---|---|
| `POST /api/reports/v1/system-configuration/products/available` | `/system-configuration/products/available` | template form, custom field form (product list) | `REPORTS_SYSTEM_CONFIG_QUERY` (read; the same list endpoint serves both forms, so a role needs it as well) |
| `POST /api/reports/v1/template-config/inq` | `/template-config/inq` | template form (edit), template view dialog | `REPORTS_TEMPLATE_QUERY` |
| `POST /api/reports/v1/template-config/create` | `/template-config/create` | template form save | `REPORTS_TEMPLATE_CREATE` |
| `POST /api/reports/v1/template-config/update` | `/template-config/update` | template form save (edit) | `REPORTS_TEMPLATE_UPDATE` |
| `POST /api/reports/v1/template-config/preview` (blob) | `/template-config/preview` | template form live preview | `REPORTS_TEMPLATE_PREVIEW_CREATE` |
| doc upload (logo) | `shared/doc-upload` | template form | `REPORTS_FILE_UPLOAD_CREATE` (shared agent) |
| `POST /api/reports/v1/custom-field-config/inq` | `/custom-field-config/inq` | custom field form (edit), view dialog | `REPORTS_CUSTOM_FIELD_QUERY` |
| `POST /api/reports/v1/custom-field-config/create` | `/custom-field-config/create` | custom field form save | `REPORTS_CUSTOM_FIELD_CREATE` |
| `POST /api/reports/v1/custom-field-config/update` | `/custom-field-config/update` | custom field form save (edit) | `REPORTS_CUSTOM_FIELD_UPDATE` |
| `POST /api/reports/v1/system-configuration/test-mongo-connection` | `/system-configuration/test-mongo-connection` | custom field form (collections of a product, fields of a collection) | `REPORTS_SYSTEM_CONFIG_CONNECTION_CREATE` (a role that creates custom fields needs it too; not guarded in TypeScript so the gateway answer is shown) |
| `POST /api/reports/v1/preview-s3-report` (blob) + presigned URL GET | `/preview-s3-report` | report preview dialog | `REPORTS_GENERATED_PREVIEW_CREATE` |
| `POST /api/reports/v1/inq` | `/inq` | job logs dialog | `REPORTS_GENERATED_QUERY` |
| `POST /api/reports/v1/audit-log/inq` | `/audit-log/inq` | audit (trace) dialog | `REPORTS_AUDIT_LOG_QUERY` |

## Not verified / open items

* No browser and no backend were available: layout, dark mode, RTL, the luckysheet asset URLs, the iframe PDF preview and the real API answers are untested. Unit specs cover the logic only.
* Source defects kept 1:1 (a decision for the coordinator): the template view dialog shows fixed sample text (`VISA Card Report`, `Executive Summary`, header colour `#1E293B`, "Enabled" badges, fallback border style `Double`) instead of the template's own values; the footer-text error in the template form checks the watermark control (`wtrTxt`) instead of the footer one; the pattern error of "Template Name" reads just "Template Name".
* The template view chip keeps the source's literal `.0` after the version number (`Version {{version}}.0`).
* `angular.json` was edited (assets entries for luckysheet) and `RouSharedLibModule` (rouDate, rouHasPrivilege) must be imported by the module that declares these components: it is exported by `SharedModule` now.
* Unused keys left in the language files: `reports.customFields.title`, `reports.customFields.subtitle`.
* `tmp-templates-test/` and `tsconfig.spec.templates.tmp.json` were temporary helpers to run the specs while other areas did not compile; they are removed at the end.
