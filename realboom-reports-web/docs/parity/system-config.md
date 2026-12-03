# Parity: system configuration (`reports.systemConfig.*`)

Source: `2026_RailCab_ReportsWeb/src/app/reports-generic/{system-configuration-new,system-config-view}`.
Target: `realboom-reports-web/src/app/reports-generic/{system-configuration-new,system-config-view}`.

## Components, helpers, constants

| Item | Status |
|---|---|
| `SystemConfigurationNewComponent` (ts) | copied with mechanical Angular 21 changes (`standalone: false`, typed upload handlers/`StorageProvider`) + i18n of every string + privilege fields (`privileges`, `savePrivilege`) + `fieldError()` / `providerTitle()` translation helpers. Logic, step order, `stepsCompleted`, `*Verified` flags, encrypt-on-save / decrypt-on-load order are unchanged (the secret loops moved to `system-configuration-new.helpers.ts`, same fields, same order) |
| `system-configuration-new.component.html` | copied 1:1 (every step, validation, `pattern`, conditional section, test button, upload) with i18n keys, `*rouHasPrivilege`, host styling and `[pattern]="patterns.x"` bindings instead of inline `pattern="..."` strings (same regexes, now in constants). Page banner (`section-header-card`) not rendered (host shows title + breadcrumb). Dead commented-out blocks (e-mail step, report type cards) dropped from the template; their TS (`MailTestConnection`, `selectReportTypes`, ...) is kept |
| `system-configuration-new.component.scss` | restyled: rewritten (1516 -> ~480 lines) on the host variables (`--edu-ink`, `--workspace-*`, `--field-*`, `--theme-*`), component-scoped (emulated), RTL logical properties, `[dir=rtl]` arrow flip, Material outlined field tokens mapped to the host theme, sticky footer instead of fixed. Steps become a left card list, sections use `tf-card`-like panels |
| `system-configuration-new.constants.ts` (new) | option lists (providers, report formats/types/scopes, DB providers, limits), patterns, step count, secret field list, key maps for labels; backend codes (`CLOUD`, `XLSX`, `PRODUCT`, `MONGO`...) stay untranslated values |
| `system-configuration-new.helpers.ts` (new) | pure extraction, behaviour unchanged: step completion/enablement, storage minimum-field checks and list builder, storage-step "Next" gate, `transformSecretFields` (encrypt/decrypt loop) |
| `SystemConfigViewComponent` (ts) | copied with mechanical changes (`standalone: false`, `ViewEncapsulation.None`, i18n of toasts, privilege field); dropped the unused `@ViewChild(SystemConfigurationNewComponent)` and its import (dead, created a needless component dependency); provider list moved to `system-config-view.constants.ts` |
| `system-config-view.component.html/.scss` | copied 1:1 content with i18n + `*rouHasPrivilege` on Edit; restyled (host variables, self-contained under `.rpt-system-config-view` because the dialog renders in the overlay, width `min(760px, 92vw)` set by the component so the opener needs no `panelClass`) |
| Adapters used | `PostService`, `ToastService`, `AesAlgorithmService` (read only), `<app-doc-upload>` (shared agent), `maskSecret` / `emailMask` pipes |

## Deviations

1. Page banner ("System Configuration / Configure system parameters...") and breadcrumb not rendered: the host layout shows title and breadcrumb. Its two texts are therefore not translated.
2. Removed `console.log("Encrypted Values!..", this.config)` (it logged the encrypted secrets), `console.log('Removed')`, `console.warn('Rejected:' ...)`, `console.warn('AES key not available...')`, `console.log(err)` in `fetchMerchantDetails`. The merchant fetch error callback is now an empty handler (as before it only logged).
3. `onUpload*/onRejected*` handlers typed (`ReportsMetadata`, `string`) instead of `any`; no behaviour change.
4. Doc uploads (`app-doc-upload`: PEM certificate, keystore, collection field metadata) are wrapped in `*rouHasPrivilege="REPORTS_FILE_UPLOAD_CREATE"`: without it the uploader (and its "required" file control) is not rendered at all.
5. "Next Step" and "Review & submit" are wrapped in the save privilege (create or update by mode) because "Next" saves a draft on every step (`nextStep()` calls `save(false)`). A user with neither privilege can still read, go Previous and Cancel.
6. Review nav item (step 5) gets the `active` class when selected (the original forgot it; visual only).
7. `Fetch Merchant Details` is wrapped in `REPORTS_SYSTEM_CONFIG_CONNECTION_CREATE` (it calls an outbound-connection endpoint); the brief did not name a code for it, see open items.
8. View dialog: the on-premise "Base Directory" value was a hard-coded `b` in the original (only reachable for provider key `LOCAL`, which is never in the data: stored blocks use `MOUNT`). It now shows `mount?.mountPath`. The original crash for a `MOUNT` block (`toggleFileStorageProvider(undefined)`) is kept as is (a MOUNT block cannot be created by the UI).
9. Placeholder examples (`e.g., ...`, URI samples) are not translated (CLAUDE.md). Select options `MONGO`/`DREMIO` and format titles `XLSX/CSV/PDF` are shown as codes. Report scope shows a translated label (en text identical to the code).
10. No legacy session reads existed in these two components (no `localStorage.token`, `p_reports`, `localObj`), nothing to remove.
11. The original `<ng-template *ngIf="!dataSource.data.length">No failures found</ng-template>` never renders (an `ng-template` is not instantiated); kept verbatim and translated.
12. Mail step (SMTP/MAILGUN) is disabled in the original UI (commented out) and stays disabled; its TS (`MailTestConnection`, `mailConfigChange`, `selectMailProvider`) and the mail secret encryption remain.

## API calls

Original base `/api/reports/v1`, new base `<gateway>/api/v1/reports` (see `shared/api-enum.ts`). All go through `PostService`.

| Call (enum) | Source endpoint -> new path | Used by | Privilege |
|---|---|---|---|
| `PRETOKENIZE_AES` | `/api/helper/aes` -> `/helper/aes` (proposal, see BACKEND_INTEGRATION) | form init, view init (AES key + key index) | none declared (read of a session key); open item |
| `SYSTEM_CONFIGURATION_INQ` | `/system-configuration/inq` | form (edit), view dialog | `REPORTS_SYSTEM_CONFIG_QUERY` (screen/list guard) |
| `SYSTEM_CONFIGURATION_CRE` | `/system-configuration/create` | Next / Review & submit in create mode | `REPORTS_SYSTEM_CONFIG_CREATE` |
| `SYSTEM_CONFIGURATION_UPD` | `/system-configuration/update` | Next / Review & submit in edit mode | `REPORTS_SYSTEM_CONFIG_UPDATE` |
| `MONGO_TESTCONNECTION` | `/system-configuration/test-mongo-connection` | Test Database Connection | `REPORTS_SYSTEM_CONFIG_CONNECTION_CREATE` |
| `RELOAD_CUSTOMIZEDCOLLECTIONDATA` | `/system-configuration/custom-field-collections/metadata/reload` | Reload Collection Field Metadata | `REPORTS_SYSTEM_CONFIG_CONNECTION_CREATE` |
| `SYSTEM_CONFIG_TESTCONNECTION` | `/system-configuration/validate-cloud-storage` | Test Cloud / SFTP / mail connection | `REPORTS_SYSTEM_CONFIG_CONNECTION_CREATE` |
| `FETCH_MERCHANT_DETAILS` | `/merchant/fetch` | Fetch Merchant Details | `REPORTS_SYSTEM_CONFIG_CONNECTION_CREATE` (assumed) |
| file upload (inside `app-doc-upload`) | owned by the shared agent | PEM certificate, keystore, collection metadata | `REPORTS_FILE_UPLOAD_CREATE` (wraps the component) |

Edit button of the view dialog (navigation, no call) uses `REPORTS_SYSTEM_CONFIG_UPDATE`.

## Not verified / open items

- No browser and no running backend: the screens were verified by specs and `ngc` only (no visual check of the restyle in light/dark/RTL).
- `ReportsGenericModule` (coordinator-owned) must import `RouSharedLibModule` (provides `*rouHasPrivilege`), otherwise strict templates fail with NG8002 on `rouHasPrivilege`.
- The dialog opener (`common-table`, shared agent) can keep `dialog.open(SystemConfigViewComponent, { data: { element } })`; the component sizes itself. If the coordinator wants the overlay scoped under `.rpt-host`, add `panelClass: 'rpt-host'`.
- `FETCH_MERCHANT_DETAILS` and `PRETOKENIZE_AES` need privilege entries in the backend catalogue (confirm whether `/merchant/fetch` is a connection test or a read, and whether `/helper/aes` is authenticated-only).
- `fetchMerchantDetails()` ignores the response in the original (nothing is shown or stored); kept.
- The step 1 (data source) "Keystore"/"Certificate" required errors and `app-doc-upload` texts depend on the shared agent's translations of the uploader (labels are passed in translated).
- Translations for hi/ta/te/kn/ml/ar are AI-written and need a native-speaker review before production.
