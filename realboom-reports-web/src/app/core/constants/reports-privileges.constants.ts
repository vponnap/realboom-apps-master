/**
 * Privilege codes the reports screens check with `*rouHasPrivilege` / RouPrivilegeAccessService.
 *
 * WORKING NAMES: these entries are not in privilege.json yet (see docs/BACKEND_INTEGRATION.md). Until the catalogue
 * entries are approved nobody but a role that is granted them can see the screens. Every reports endpoint is a POST,
 * so reads are CREATE-operation entries named `*_QUERY` (a POST that only reads is still CREATE, see CLAUDE.md).
 */
export const REPORTS_PRIVILEGES = {
  dashboardQuery: 'REPORTS_DASHBOARD_QUERY',

  systemConfigQuery: 'REPORTS_SYSTEM_CONFIG_QUERY',
  systemConfigCreate: 'REPORTS_SYSTEM_CONFIG_CREATE',
  systemConfigSave: 'REPORTS_SYSTEM_CONFIG_SAVE',
  systemConfigRemove: 'REPORTS_SYSTEM_CONFIG_REMOVE',
  systemConfigConnectionCreate: 'REPORTS_SYSTEM_CONFIG_CONNECTION_CREATE',

  customFieldQuery: 'REPORTS_CUSTOM_FIELD_QUERY',
  customFieldCreate: 'REPORTS_CUSTOM_FIELD_CREATE',
  customFieldSave: 'REPORTS_CUSTOM_FIELD_SAVE',
  customFieldRemove: 'REPORTS_CUSTOM_FIELD_REMOVE',

  templateQuery: 'REPORTS_TEMPLATE_QUERY',
  templateCreate: 'REPORTS_TEMPLATE_CREATE',
  templateSave: 'REPORTS_TEMPLATE_SAVE',
  templateRemove: 'REPORTS_TEMPLATE_REMOVE',
  templatePreviewCreate: 'REPORTS_TEMPLATE_PREVIEW_CREATE',

  /** HTML templates (privilege.json ids 984-988; granted to SUPER_ADMIN only until an admin grants them to a role). */
  htmlTemplateCreate: 'REPORTS_HTML_TEMPLATE_CREATE',
  htmlTemplateSave: 'REPORTS_HTML_TEMPLATE_SAVE',
  htmlTemplateRemove: 'REPORTS_HTML_TEMPLATE_REMOVE',
  htmlTemplatePreviewCreate: 'REPORTS_HTML_TEMPLATE_PREVIEW_CREATE',
  htmlTemplateGuideRead: 'REPORTS_HTML_TEMPLATE_GUIDE_READ',

  configQuery: 'REPORTS_CONFIG_QUERY',
  configCreate: 'REPORTS_CONFIG_CREATE',
  configSave: 'REPORTS_CONFIG_SAVE',
  configRemove: 'REPORTS_CONFIG_REMOVE',
  configTriggerCreate: 'REPORTS_CONFIG_TRIGGER_CREATE',

  generatedQuery: 'REPORTS_GENERATED_QUERY',
  generatedDownloadCreate: 'REPORTS_GENERATED_DOWNLOAD_CREATE',
  generatedRetryCreate: 'REPORTS_GENERATED_RETRY_CREATE',
  generatedPreviewCreate: 'REPORTS_GENERATED_PREVIEW_CREATE',

  auditLogQuery: 'REPORTS_AUDIT_LOG_QUERY',

  fileUploadCreate: 'REPORTS_FILE_UPLOAD_CREATE',
} as const;

export type ReportsPrivilegeCode = (typeof REPORTS_PRIVILEGES)[keyof typeof REPORTS_PRIVILEGES];

/**
 * The original app decided every button from a bit string (`p_reports`, one character per privilege number). The
 * numbers below are the ones its code read; this table maps each to the privilege code that now carries the same
 * decision, so copied code that still asks `getPriv(n)` keeps working through PostService.getPriv.
 */
export const LEGACY_PRIVILEGE_NUMBER_CODES: Readonly<Record<number, ReportsPrivilegeCode>> = {
  1: REPORTS_PRIVILEGES.systemConfigCreate,
  2: REPORTS_PRIVILEGES.systemConfigQuery,
  4: REPORTS_PRIVILEGES.systemConfigRemove,
  5: REPORTS_PRIVILEGES.systemConfigQuery,
  6: REPORTS_PRIVILEGES.systemConfigQuery,
  14: REPORTS_PRIVILEGES.customFieldCreate,
  15: REPORTS_PRIVILEGES.customFieldQuery,
  17: REPORTS_PRIVILEGES.customFieldRemove,
  18: REPORTS_PRIVILEGES.customFieldQuery,
  19: REPORTS_PRIVILEGES.customFieldQuery,
  22: REPORTS_PRIVILEGES.templateCreate,
  23: REPORTS_PRIVILEGES.templateQuery,
  25: REPORTS_PRIVILEGES.templateRemove,
  26: REPORTS_PRIVILEGES.templateQuery,
  27: REPORTS_PRIVILEGES.templateQuery,
  30: REPORTS_PRIVILEGES.configCreate,
  31: REPORTS_PRIVILEGES.configQuery,
  33: REPORTS_PRIVILEGES.configRemove,
  34: REPORTS_PRIVILEGES.configQuery,
  35: REPORTS_PRIVILEGES.configQuery,
  39: REPORTS_PRIVILEGES.dashboardQuery,
  43: REPORTS_PRIVILEGES.generatedDownloadCreate,
  46: REPORTS_PRIVILEGES.auditLogQuery,
  47: REPORTS_PRIVILEGES.auditLogQuery,
  48: REPORTS_PRIVILEGES.generatedQuery,
  49: REPORTS_PRIVILEGES.generatedQuery,
  51: REPORTS_PRIVILEGES.auditLogQuery,
};
