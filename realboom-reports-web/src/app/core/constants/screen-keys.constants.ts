/**
 * Audit screen keys of the reports portal (Rider_AuditService SCREEN_VIEW events). Keys are queryable history: never
 * rename one once released, never translate it. Declared on each route as `data: { screenKey }`, which Rider_Web's
 * ScreenViewService reads. Dialogs (view, preview, job logs) are not screens and have no key. A form has one key per mode: `*_form` (the form opened
 * without an id), `*_create` (`/cre`) and `*_edit` (`/:id`), so the audit trail and the QA test cases tell them apart.
 */
export const REPORTS_SCREEN_KEYS = {
  dashboard: 'reports.dashboard',
  systemConfigList: 'reports.system_config',
  systemConfigForm: 'reports.system_config_form',
  systemConfigCreate: 'reports.system_config_create',
  systemConfigEdit: 'reports.system_config_edit',
  customFieldsList: 'reports.custom_fields',
  customFieldsForm: 'reports.custom_fields_form',
  customFieldsCreate: 'reports.custom_fields_create',
  customFieldsEdit: 'reports.custom_fields_edit',
  templatesList: 'reports.templates',
  templatesForm: 'reports.templates_form',
  templatesCreate: 'reports.templates_create',
  templatesEdit: 'reports.templates_edit',
  reportConfigList: 'reports.report_config',
  reportConfigForm: 'reports.report_config_form',
  reportConfigCreate: 'reports.report_config_create',
  reportConfigEdit: 'reports.report_config_edit',
  generatedReports: 'reports.generated_reports',
  auditLogs: 'reports.audit_logs',
} as const;
