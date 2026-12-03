# Backend integration (Rider_ReportService)

The reports UI talks to **Rider_ReportService** through the platform gateway. The original app called
`/api/reports/v1/<rest>`; the platform contract is **`/api/v1/reports/<rest>`** (same suffixes, methods and payloads).
The web app builds every URL from `environment.reportsApiUrl` (`<gateway host>/api/v1/reports`) plus the relative path
in `src/app/shared/api-enum.ts`; the host's HTTP interceptor adds the bearer token and correlation id, the gateway
verifies the JWT and forwards the identity, and the app sends **no tenant header** (same as the wallet app).

## Gateway route and privilege catalogue

- The gateway route for `/api/reports/**` exists but is **disabled by default** until the privilege catalogue entries are approved.
- The proposed catalogue entries live in `Rider_ReportService/docs/PRIVILEGES_PROPOSAL.md` (written by the backend migration).
  This document does not duplicate them; it lists, for reconciliation, **every screen permission key and the endpoint each
  action calls**, with the working privilege names the web app already uses. When the catalogue names differ, change
  `src/app/core/constants/reports-privileges.constants.ts` and `ROU_PERMISSION_PRIVILEGES` (rou-shared-lib
  `rou-privilege-map.ts`, `REPORTS_SCREEN_PRIVILEGES`) in one pass. **No entry has been added to `privilege.json`.**
- Next free `privilegeId` at the time of writing is 925; ids are assigned when the entries are approved.

### Operation rule that affects the role builder

Every reports endpoint is a **POST**, including the reads (list, search, inquiry, stats). The gateway matches the operation to
the HTTP method, so a read that is a POST must be a `CREATE` entry (named `*_QUERY`, see CLAUDE.md), which the role builder
shows as **Manage**, not View. A role with only "View" can therefore not open any reports screen. Options for the user to decide:
(1) accept it (reports are staff tools, grant Manage), or (2) have Rider_ReportService expose GET equivalents of the read
endpoints and move the UI to them (the UI would then use READ/LIST entries). The UI is already written against the `_QUERY` names.

### Screen permission keys (rou-shared-lib `ROU_PERMISSION_PRIVILEGES`) and menu

| Screen (route under `/reports`) | Permission key | Unlocked by (any one) | Audit screen key |
|---|---|---|---|
| Dashboard `/home` | `view_reports_dashboard` | `REPORTS_DASHBOARD_QUERY` | `reports.dashboard` |
| System configuration list `/csearch/SYSTEM_CONFIGURATION` | `view_reports_system_config` | `REPORTS_SYSTEM_CONFIG_QUERY` | `reports.system_config` |
| System configuration form `/system-config[/cre|/:id]` | `view_reports_system_config` | same | `reports.system_config_form` |
| Custom fields list `/csearch/REPORTS_CUSTOM_FIELDS` | `view_reports_custom_fields` | `REPORTS_CUSTOM_FIELD_QUERY` | `reports.custom_fields` |
| Custom fields form `/reports-custom-fields[/cre|/:id]` | `view_reports_custom_fields` | same | `reports.custom_fields_form` |
| Report templates list `/csearch/REPORTS_TEMPLATE` | `view_reports_templates` | `REPORTS_TEMPLATE_QUERY` | `reports.templates` |
| Report template form `/report-template[/cre|/:id]` | `view_reports_templates` | same | `reports.templates_form` |
| Report configuration list `/csearch/REPORTS_CONFIGURATION` | `view_reports_configs` | `REPORTS_CONFIG_QUERY` | `reports.report_config` |
| Report configuration form `/reports-config[/cre|/:id]` | `view_reports_configs` | same | `reports.report_config_form` |
| Generated reports `/csearch/REPORTS` | `view_reports_generated` | `REPORTS_GENERATED_QUERY` | `reports.generated_reports` |
| Audit logs `/csearch/AUDITLOG` | `view_reports_audit_logs` | `REPORTS_AUDIT_LOG_QUERY` | `reports.audit_logs` |
| Whole portal (Rider_Web mount `reports`) | `view_reports` | union of the above | n/a |

Rider_Web: federation entry `railcab-reports` -> `https://realboom.thebridaldesire.com/reports-remote/remoteEntry.json`
(`Rider_Web/public/federation.manifest.json`), route `reports` guarded by `privilegesReadyGuard` + `permissionGuard('view_reports')`,
menu section `nav.sections.reports` (7 visible items + 4 hidden form paths) in `nav-items.constants.ts`.

### Endpoints, the privilege each needs, and the group the web app checks

All are POST, operation CREATE. "Web checks" is the code the UI uses in `*rouHasPrivilege` / `ROU_PERMISSION_PRIVILEGES`; the
privilege name is the entry now in `privilege.json` (ids 928-976, both copies; service `rider-reports`, and `search` for the lists).
Because every call is a POST the gateway treats them as CREATE, so the role builder shows them under **Manage**; names that would
end in `_UPDATE`/`_DELETE` are `_SAVE`/`_REMOVE` for that reason. Roles that hold a feature need every entry of its group. The lists
are read from the platform search service (models `report`, `report-configuration`, ...), not from the report service.

| Endpoint | Privilege name | Operation | Web checks | Used for |
|---|---|---|---|---|
| `POST /api/v1/reports/stats/count` | `REPORTS_DASHBOARD_QUERY` | CREATE | `REPORTS_DASHBOARD_QUERY` | Dashboard: live counters |
| `POST /api/v1/reports/stats/analytics` | `REPORTS_DASHBOARD_ANALYTICS_QUERY` | CREATE | `REPORTS_DASHBOARD_QUERY` | Dashboard: charts |
| `POST /api/v1/reports/stats/active-products` | `REPORTS_DASHBOARD_ACTIVE_PRODUCT_QUERY` | CREATE | `REPORTS_DASHBOARD_QUERY` | Dashboard: active products |
| `POST /api/v1/reports/stats/delivery-channel-performance` | `REPORTS_DASHBOARD_CHANNEL_PERFORMANCE_QUERY` | CREATE | `REPORTS_DASHBOARD_QUERY` | Dashboard: delivery channel performance |
| `POST /api/v1/search/elastic/report-system-config/getall` (search service) | `REPORTS_SYSTEM_CONFIG_QUERY` | CREATE | `REPORTS_SYSTEM_CONFIG_QUERY` | System configuration list |
| `POST /api/v1/reports/system-configuration/inq` | `REPORTS_SYSTEM_CONFIG_DETAIL_QUERY` | CREATE | `REPORTS_SYSTEM_CONFIG_QUERY` | System configuration view / edit load |
| `POST /api/v1/reports/system-configuration/create` | `REPORTS_SYSTEM_CONFIG_CREATE` | CREATE | `REPORTS_SYSTEM_CONFIG_CREATE` | System configuration save (create) |
| `POST /api/v1/reports/system-configuration/update` | `REPORTS_SYSTEM_CONFIG_UPDATE` | CREATE | `REPORTS_SYSTEM_CONFIG_UPDATE` | System configuration save (edit) |
| `POST /api/v1/reports/system-configuration/delete` | `REPORTS_SYSTEM_CONFIG_DELETE` | CREATE | `REPORTS_SYSTEM_CONFIG_DELETE` | System configuration delete |
| `POST /api/v1/reports/system-configuration/products/available` | `REPORTS_SYSTEM_CONFIG_PRODUCT_QUERY` | CREATE | `REPORTS_SYSTEM_CONFIG_QUERY` | Product pickers (system config, templates, custom fields, filter panel) |
| `POST /api/v1/reports/system-configuration/products/eligible` | `REPORTS_SYSTEM_CONFIG_ELIGIBLE_PRODUCT_QUERY` | CREATE | `REPORTS_CONFIG_QUERY` | Products that may get a report configuration |
| `POST /api/v1/reports/system-configuration/storage-channels/available` | `REPORTS_SYSTEM_CONFIG_STORAGE_CHANNEL_QUERY` | CREATE | `REPORTS_CONFIG_QUERY` | Report configuration: storage channels of a product |
| `POST /api/v1/reports/system-configuration/delivery-channels/available` | `REPORTS_SYSTEM_CONFIG_DELIVERY_CHANNEL_QUERY` | CREATE | `REPORTS_CONFIG_QUERY` | Report configuration: delivery channels of a product |
| `POST /api/v1/reports/system-configuration/test-mongo-connection` | `REPORTS_SYSTEM_CONFIG_CONNECTION_CREATE` | CREATE | `REPORTS_SYSTEM_CONFIG_CONNECTION_CREATE` | Test database connection / list collections (system config, custom fields, report config) |
| `POST /api/v1/reports/system-configuration/validate-cloud-storage` | `REPORTS_SYSTEM_CONFIG_CLOUD_VALIDATION_CREATE` | CREATE | `REPORTS_SYSTEM_CONFIG_CONNECTION_CREATE` | Validate cloud storage settings |
| `POST /api/v1/reports/system-configuration/custom-field-collections/metadata/reload` | `REPORTS_SYSTEM_CONFIG_METADATA_RELOAD_CREATE` | CREATE | `REPORTS_SYSTEM_CONFIG_CONNECTION_CREATE` | Reload collection field metadata |
| `POST /api/v1/reports/merchant/fetch` | `REPORTS_MERCHANT_FETCH_QUERY` | CREATE | `REPORTS_SYSTEM_CONFIG_QUERY` | System configuration: fetch merchant details |
| `POST /api/v1/reports/merchant/getAll` | `REPORTS_MERCHANT_QUERY` | CREATE | `REPORTS_CONFIG_QUERY` | Report configuration: merchant list |
| `POST /api/v1/search/elastic/report-custom-field/getall` (search service) | `REPORTS_CUSTOM_FIELD_QUERY` | CREATE | `REPORTS_CUSTOM_FIELD_QUERY` | Custom fields list |
| `POST /api/v1/reports/custom-field-config/inq` | `REPORTS_CUSTOM_FIELD_DETAIL_QUERY` | CREATE | `REPORTS_CUSTOM_FIELD_QUERY` | Custom fields view / edit load |
| `POST /api/v1/reports/custom-field-config/source-collections` | `REPORTS_CUSTOM_FIELD_COLLECTION_QUERY` | CREATE | `REPORTS_CUSTOM_FIELD_QUERY` | Source collections of a product |
| `POST /api/v1/reports/custom-field-config/custom-fields` | `REPORTS_CUSTOM_FIELD_FIELD_QUERY` | CREATE | `REPORTS_CUSTOM_FIELD_QUERY` | Custom fields of a collection (also report configuration) |
| `POST /api/v1/reports/custom-field-config/create` | `REPORTS_CUSTOM_FIELD_CREATE` | CREATE | `REPORTS_CUSTOM_FIELD_CREATE` | Custom fields save (create) |
| `POST /api/v1/reports/custom-field-config/update` | `REPORTS_CUSTOM_FIELD_UPDATE` | CREATE | `REPORTS_CUSTOM_FIELD_UPDATE` | Custom fields save (edit) |
| `POST /api/v1/reports/custom-field-config/delete` | `REPORTS_CUSTOM_FIELD_DELETE` | CREATE | `REPORTS_CUSTOM_FIELD_DELETE` | Custom fields delete |
| `POST /api/v1/search/elastic/report-template/getall` (search service) | `REPORTS_TEMPLATE_QUERY` | CREATE | `REPORTS_TEMPLATE_QUERY` | Report templates list |
| `POST /api/v1/reports/template-config/inq` | `REPORTS_TEMPLATE_DETAIL_QUERY` | CREATE | `REPORTS_TEMPLATE_QUERY` | Template view / edit load |
| `POST /api/v1/reports/template-config/create` | `REPORTS_TEMPLATE_CREATE` | CREATE | `REPORTS_TEMPLATE_CREATE` | Template save (create) |
| `POST /api/v1/reports/template-config/update` | `REPORTS_TEMPLATE_UPDATE` | CREATE | `REPORTS_TEMPLATE_UPDATE` | Template save (edit) |
| `POST /api/v1/reports/template-config/delete` | `REPORTS_TEMPLATE_DELETE` | CREATE | `REPORTS_TEMPLATE_DELETE` | Template delete |
| `POST /api/v1/reports/template-config/preview` | `REPORTS_TEMPLATE_PREVIEW_CREATE` | CREATE | `REPORTS_TEMPLATE_PREVIEW_CREATE` | Template preview (binary result) |
| `POST /api/v1/search/elastic/report-configuration/getall` (search service) | `REPORTS_CONFIG_QUERY` | CREATE | `REPORTS_CONFIG_QUERY` | Report configuration list |
| `POST /api/v1/reports/reports-configuration/inq` | `REPORTS_CONFIG_DETAIL_QUERY` | CREATE | `REPORTS_CONFIG_QUERY` | Report configuration view / edit load |
| `POST /api/v1/reports/reports-configuration/report-formats` | `REPORTS_CONFIG_FORMAT_QUERY` | CREATE | `REPORTS_CONFIG_QUERY` | Report formats of a product |
| `POST /api/v1/reports/reports-configuration/create` | `REPORTS_CONFIG_CREATE` | CREATE | `REPORTS_CONFIG_CREATE` | Report configuration save (create) |
| `POST /api/v1/reports/reports-configuration/update` | `REPORTS_CONFIG_UPDATE` | CREATE | `REPORTS_CONFIG_UPDATE` | Report configuration save (edit) |
| `POST /api/v1/reports/reports-configuration/delete` | `REPORTS_CONFIG_DELETE` | CREATE | `REPORTS_CONFIG_DELETE` | Report configuration delete |
| `POST /api/v1/reports/trigger-report` | `REPORTS_CONFIG_TRIGGER_CREATE` | CREATE | `REPORTS_CONFIG_TRIGGER_CREATE` | Generate a report now (instant) |
| `POST /api/v1/reports/preview-report` | `REPORTS_CONFIG_PREVIEW_CREATE` | CREATE | `REPORTS_CONFIG_TRIGGER_CREATE` | Preview a report from its configuration (binary result) |
| `POST /api/v1/search/elastic/report/getall` (search service) | `REPORTS_GENERATED_QUERY` | CREATE | `REPORTS_GENERATED_QUERY` | Generated reports list |
| `POST /api/v1/reports/inq` | `REPORTS_GENERATED_JOB_LOG_QUERY` | CREATE | `REPORTS_GENERATED_QUERY` | Job execution logs of a generated report |
| `POST /api/v1/reports/download-report` | `REPORTS_GENERATED_DOWNLOAD_CREATE` | CREATE | `REPORTS_GENERATED_DOWNLOAD_CREATE` | Download a generated report |
| `POST /api/v1/reports/preview-s3-report` | `REPORTS_GENERATED_PREVIEW_CREATE` | CREATE | `REPORTS_GENERATED_PREVIEW_CREATE` | Preview a generated report (binary result) |
| `POST /api/v1/reports/jobs` | `REPORTS_GENERATED_RETRY_CREATE` | CREATE | `REPORTS_GENERATED_RETRY_CREATE` | Retry a failed report job |
| `POST /api/v1/search/elastic/report-audit-log/getall` (search service) | `REPORTS_AUDIT_LOG_QUERY` | CREATE | `REPORTS_AUDIT_LOG_QUERY` | Audit (trace) log list |
| `POST /api/v1/reports/audit-log/inq` | `REPORTS_AUDIT_LOG_DETAIL_QUERY` | CREATE | `REPORTS_AUDIT_LOG_QUERY` | Audit log view (request / response detail) |
| `POST /api/v1/reports/files/upload` | `REPORTS_FILE_UPLOAD_CREATE` | CREATE | `REPORTS_FILE_UPLOAD_CREATE` | Upload a file (certificate, key, logo, collection metadata) |
| `POST /api/v1/reports/helper/aes` | `REPORTS_FIELD_KEY_CREATE` | CREATE | `REPORTS_SYSTEM_CONFIG_CREATE` | Field-encryption key for the secrets of a system configuration (path is a PROPOSAL, see Open items) |

Suggested description style (CLAUDE.md role builder): "Allows viewing the system configuration list", "Allows saving a new
system configuration", "Allows downloading a generated report". Module/submodule: `BUSINESS` / `TRANSACTION` (like the other
service entries) unless the catalogue owner prefers `INTEGRATION` / `API` for the connection tests.

### Roles that need the privileges

New privileges are granted to no role except SUPER_ADMIN. Suggested: a "Reports administrator" role with all of the above;
"Reports viewer" (generated reports, dashboard, download) as soon as the View/Manage question above is settled.

## Open items (need the backend or a decision)

1. `/api/helper/aes` (field-encryption key for system-configuration secrets) was outside the reports prefix in the original;
   the UI calls `/api/v1/reports/helper/aes` (`APIPath.PRETOKENIZE_AES`). Confirm the real path in Rider_ReportService.
2. Chat / "Ask AI about this row" and the STOMP notification client: copied inert, exactly like the original (the original never
   called `connectWebSocket()`). If the backend exposes a websocket under `/api/v1/reports/...` it can be switched on later.
3. Downloads: for `fileStorageChannel = CLOUD` the answer carries a presigned URL which the UI fetches with a plain GET
   (no Authorization header on purpose); other channels return the file bytes in the POST answer.
4. Audit channel: the remote runs inside Rider_Web, so its screen views are reported by Rider_Web under channel `WEB`
   (Rider_AuditService has no `REPORTS_WEB` channel; none is needed while the app is hosted).
5. Host nginx: `/reports-remote/` must proxy to the container (port 8106 in `ops/jenkins/Jenkinsfile`), like the `/admin-remote/`
   and `/matrimony-remote/` locations (the external `nginx-realboom.conf` is not edited here).
6. No request header about timezone is sent (the original interceptor for it was commented out).
7. Luckysheet (XLSX/CSV preview) is loaded on demand from `luckysheet/` assets emitted next to `remoteEntry.json`; the URL is
   resolved relative to the remote's own bundle (`import.meta.url`), so the host nginx `/reports-remote/` location must also serve
   `luckysheet/**` (it is a static folder of the same container). Not verified in a browser.
8. Retry job: the answer of `/jobs` is read as a blob like in the source, so the "QUEUED" success branch is never taken and the
   "unexpected job status" warning shows even when the job was accepted. Needs the real backend contract.
9. `/system-configuration/products/available` feeds the filter panel of every list; a role with only a list privilege also needs it.
