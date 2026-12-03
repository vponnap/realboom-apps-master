/**
 * Screen permission keys of the reports portal (rou-shared-lib ROU_PERMISSION_PRIVILEGES) and the route `data` keys the
 * guard and the audit trail read.
 */
export const REPORTS_PERMISSIONS = {
  dashboard: 'view_reports_dashboard',
  systemConfig: 'view_reports_system_config',
  customFields: 'view_reports_custom_fields',
  templates: 'view_reports_templates',
  reportConfig: 'view_reports_configs',
  generatedReports: 'view_reports_generated',
  auditLogs: 'view_reports_audit_logs',
} as const;

/** Umbrella key: any one screen of the portal opens the area (used by Rider_Web for the mount). */
export const REPORTS_AREA_PERMISSION = 'view_reports';

/** Route `data` key naming the screen permission key permissionGuard checks. */
export const ROUTE_PERMISSION_DATA_KEY = 'permission';

/** Route `data` key naming the audit screen key (see REPORTS_SCREEN_KEYS). */
export const ROUTE_SCREEN_KEY_DATA_KEY = 'screenKey';

/** Route `data` key naming the list a generic table route shows (SYSTEM_CONFIGURATION, REPORTS, ...). */
export const ROUTE_TABLE_ID_DATA_KEY = 'tableId';

/** Where Rider_Web mounts this portal (Rider_Web app-routing-module.ts, path 'reports'); in-app links are built on it. */
export const REPORTS_HOST_BASE = 'reports';
