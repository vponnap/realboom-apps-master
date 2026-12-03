# Parity: report configuration area

Source: `2026_RailCab_ReportsWeb` (read-only). Target: `realboom-reports-web/src/app/reports-generic/`.
Written by the report-configuration area agent; saved here by the coordinator because the agent could not write files.

## Components

| Item | Status |
|---|---|
| `ReportsConfigurationNewComponent` ts | Copied with mechanical Angular 21 changes: `standalone: false`, typed option arrays, i18n of every toast, snackbar, alert and sheet title, privilege fields (`privileges`, `savePrivilege`, `canSave`), and `ngOnDestroy` unsubscribing `queryParams`. Logic unchanged (steps, validations, cron handling, `stepsCompleted`, edit vs create mode, `trigger-report`, `preview-report`, join config, multi-collection maps, email validation). `.constants.ts` and `.helpers.ts` are new; component methods delegate to the helpers under the same names. |
| `.html` | Copied 1:1 with translation keys, `*rouHasPrivilege` and host styling. Page banner not rendered. Dead commented blocks removed. `[matDatetimepicker]` selectors unchanged (drop-in module). |
| `.scss` | Restyled: host theme variables with the old values as fallbacks, inherited fonts, logical properties (RTL), and a closing "HOST LAYOUT" block (sticky menu and footer, flowing card, RTL chevron flip) in place of the original `position: fixed`. |
| `ReportConfigurationViewComponent` | Copied with mechanical changes, i18n, `privileges`, column getters delegating to `report-configuration-view.helpers.ts`. Edit button wrapped in `configUpdate`. `.scss` ports the global `.config-card` and dark overrides. |
| `SelectProductComponent` | Copied with mechanical changes and i18n. Dead fields and a commented block removed; typed `ReportProduct`; null guard `products?.length`; duplicate `class` attribute merged; `nodata.svg` replaced by the `bi-inbox` icon. `.scss` viewport-sized and themed. `select-product.constants.ts` is new. |
| `report-config-shared/_utilities.scss` | New shared partial: the utility classes the original declared globally. |
| Adapters used | `PostService`, `ToastService`, `LoaderService`, `<app-loader>`, `RouPrivilegeAccessService`, `TranslateService` |

## Deviations from the source

1. The page banner and the `m-5` / `margin-top: 80px` wrapper are not rendered; the host shows the title and breadcrumb.
2. `toggleTheme()` removed (unused; it wrote `data-theme` on the body and would fight the host theme).
3. The dead `channelHint` map removed.
4. The Luckysheet readiness poll never gave up in the original; it now stops after 100 attempts (10 s) and shows the new toast `toasts.previewUnavailable`.
5. `alert('Failed to read sheet!')` kept, with translated text.
6. Angular 21 fixes: the review step's `[(ngModel)]="a ? b : c"` is now `[ngModel]`; `(x | keyvalue).length` is now `?.length`; `form?.invalid` is now `form.invalid`.
7. The cron-invalid message is one translated message with the example as a parameter, so the example is no longer bold. The cron section is unreachable, as in the original.
8. The aria-label "Fruit selection" (an Angular Material sample leftover) is now "Selected collections"; the "remove {{name}}" aria-label is translated.
9. The email placeholder is one line.
10. Privileges added: Next Step and Review & submit use `configCreate` (create mode) / `configUpdate` (edit mode), because `nextStep()` calls `save(false)`; Manual Report, Preview Report and Customized Filtered Report use `configTriggerCreate`; the view dialog's Edit uses `configUpdate`. A user without them can still read, go Previous and Cancel.
11. The `queryParams` subscription is released in `ngOnDestroy`.
12. `console.*` calls unchanged, including a debug `console.log` of `collectionFieldOptions`.
13. English text identical to the source, including typos ("Frequecncy is Required", "Foriegn", "Swicth"). The DETAILED_SUMMARY "Device Channels" required message still says "Acquiring Types is required".
14. The view dialog's hard-coded sample values ("Daily Sales Report", "2025-11-03 08:00", "47 executions", 95%) are copied 1:1.
15. `transformFilter` still assumes `+05:30` for a zone-less DATETIME filter. That is request data, not display; flag it if the backend should receive the user's timezone.

## API calls (all through `PostService`; base `<gateway>/api/v1/reports`)

| Call (enum) | New path | Used by | Privilege |
|---|---|---|---|
| `SYSTEM_PRODUCTNAMES` | `/system-configuration/products/available` | product picker | none (the list's Create button is guarded) |
| `SYSTEM_FILTERED_PRODUCTNAMES` | `/system-configuration/products/eligible` | form init | `REPORTS_CONFIG_QUERY` (screen guard) |
| `REPORTS_CONFIGURATION_REPORTFORMATS` | `/reports-configuration/report-formats` | form init and edit | `REPORTS_CONFIG_QUERY` |
| `FETCH_STORAGE_CHANNELS` | `/system-configuration/storage-channels/available` | form init and edit | `REPORTS_CONFIG_QUERY` |
| `FETCH_DELIVERY_CHANNELS` | `/system-configuration/delivery-channels/available` | `getDeliveryChannels` (not reachable from the UI) | `REPORTS_CONFIG_QUERY` |
| `REPORTS_TEMPLATE_CONFIGURATION_SEARCH` | `/elastic-search/nestedsearch/templateconfig` | form, for formats other than CSV | `REPORTS_CONFIG_QUERY` |
| `MONGO_TESTCONNECTION` | `/system-configuration/test-mongo-connection` | collections and fields (form and view) | `REPORTS_CONFIG_QUERY` |
| `CUSTOMIZED_COLLLECTIONS` | `/custom-field-config/source-collections` | collections (form and view) | `REPORTS_CONFIG_QUERY` |
| `CUSTOMIZED_FIELDS` | `/custom-field-config/custom-fields` | custom fields, joins, amount and date options | `REPORTS_CONFIG_QUERY` |
| `MERCHANT_GETALL` | `/merchant/getAll` | merchant selection `SPECIFIC` | `REPORTS_CONFIG_QUERY` |
| `REPORTS_CONFIGURATION_INQ` | `/reports-configuration/inq` | form (edit) and view | `REPORTS_CONFIG_QUERY` |
| `REPORTS_CONFIGURATION_CRE` | `/reports-configuration/create` | Next Step and Review & submit, create mode | `REPORTS_CONFIG_CREATE` |
| `REPORTS_CONFIGURATION_UPD` | `/reports-configuration/update` | Next Step and Review & submit, edit mode | `REPORTS_CONFIG_UPDATE` |
| `REPORT_PREVIEW` | `/preview-report` | Preview Report | `REPORTS_CONFIG_TRIGGER_CREATE` |
| `REPORT_GEN_INSTANT` | `/trigger-report` | Manual Report and Customized Filtered Report | `REPORTS_CONFIG_TRIGGER_CREATE` |

Note: `/elastic-search/nestedsearch/templateconfig` is an Elasticsearch-backed search endpoint of the reports backend. If the backend's platform-search integration (phase 2) replaces its own Elasticsearch access, this endpoint's response shape must be preserved.

## Verification

Specs: helpers 27, constants and i18n 8, form component 20, view dialog 9, product picker 6, plus 2 date-guard tests; 72 of 72 pass. The i18n specs check every key used by the three templates and components exists in all 7 languages with matching `{{params}}`. 254 keys under `reports.reportConfig.*` in all 7 languages, merged into `src/assets/i18n/*.json`; `merge-i18n-fragments.mjs --check` OK. hi/ta/te/kn/ml/ar are AI-written and need native-speaker review. Strict template compilation is clean for these components (one extended-diagnostic warning for `rc.headerColumns?.length`, kept as in the source). Nothing was run in a browser or against a backend.

## Open items

1. Luckysheet (XLSX / CSV live preview): fixed by the coordinator after the area agent finished. The component now loads Luckysheet on first use through `LuckysheetLoaderService` (`report-preview/`, assets copied to `luckysheet/` by `angular.json`), the same as the template form and the report preview; a load failure shows the existing `previewUnavailable` toast. Not verified in a browser (asset URL resolution when the remote is served under `/reports-remote/`).
2. The view dialog shows hard-coded sample values copied 1:1 from the source.
3. The privilege codes are working names from `reports-privileges.constants.ts` and are not in `privilege.json` yet.
4. The sticky menu and footer layout, dark theme and RTL have not been seen visually.
