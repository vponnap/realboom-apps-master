import { RouStatTone } from 'rou-shared-lib';
import { AuditEventType } from '../audit-events/audit-events.models';
import { AuditStats } from './audit.models';

/** Columns of the audit log list (`adminAudit.table.*`); the component formats each cell's text. */
export const AUDIT_LOG_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'timestamp', labelKey: 'adminAudit.table.timestamp' },
  { key: 'actor', labelKey: 'adminAudit.table.actor' },
  { key: 'role', labelKey: 'adminAudit.table.role' },
  { key: 'action', labelKey: 'adminAudit.table.action' },
  { key: 'endpoint', labelKey: 'adminAudit.table.endpoint' },
  { key: 'resource', labelKey: 'adminAudit.table.resource' },
  { key: 'result', labelKey: 'adminAudit.table.result' },
];

/** Headline tiles above the list; `successRate` is shown as a percentage. */
export const AUDIT_STAT_CARDS: readonly { field: keyof AuditStats; labelKey: string; icon: string; tone: RouStatTone }[] = [
  { field: 'totalLogs', labelKey: 'adminAudit.stats.totalLogs', icon: 'bi-journal-text', tone: 'blue' },
  { field: 'todayCount', labelKey: 'adminAudit.stats.today', icon: 'bi-calendar-day', tone: 'purple' },
  { field: 'successRate', labelKey: 'adminAudit.stats.successRate', icon: 'bi-check-circle-fill', tone: 'green' },
  { field: 'failureCount', labelKey: 'adminAudit.stats.failures', icon: 'bi-x-octagon-fill', tone: 'orange' },
];

export interface AuditActionOption {
  value: string;
  /** Translation key (adminAudit.actions.*). */
  labelKey: string;
}

export const AUDIT_ACTION_OPTIONS: AuditActionOption[] = [
  { value: '', labelKey: 'adminAudit.actions.all' },
  { value: 'login', labelKey: 'adminAudit.actions.login' },
  { value: 'logout', labelKey: 'adminAudit.actions.logout' },
  { value: 'create', labelKey: 'adminAudit.actions.create' },
  { value: 'update', labelKey: 'adminAudit.actions.update' },
  { value: 'delete', labelKey: 'adminAudit.actions.delete' },
  { value: 'approve', labelKey: 'adminAudit.actions.approve' },
  { value: 'reject', labelKey: 'adminAudit.actions.reject' },
  { value: 'export', labelKey: 'adminAudit.actions.export' },
];

/** Known backend result values mapped to translation keys. */
export const AUDIT_RESULT_LABEL_KEYS: Record<string, string> = {
  success: 'adminAudit.result.success',
  failed: 'adminAudit.result.failed',
  failure: 'adminAudit.result.failed',
};

/**
 * The action dropdown applies to the central audit trail as an HTTP method and/or a path fragment: create / update / delete
 * are the writes, the others are recognised by their path (login, logout, approve, reject, export).
 */
export const AUDIT_ACTION_FILTERS: Record<string, { method?: string; path?: string }> = {
  create: { method: 'POST' },
  update: { method: 'PUT' },
  delete: { method: 'DELETE' },
  login: { path: 'login' },
  logout: { path: 'logout' },
  approve: { path: 'approve' },
  reject: { path: 'reject' },
  export: { path: 'export' },
};

/** Outcomes the screen accepts from its `outcome` query parameter. */
export const AUDIT_OUTCOME_QUERY_VALUES: readonly string[] = ['SUCCESS', 'FAILURE', 'DENIED'];

/** User types that mean "no signed-in person": shown as System. */
export const AUDIT_SYSTEM_USER_TYPES: string[] = ['SERVICE', 'ANONYMOUS'];

/** Page size used by the small count queries behind the stat cards (only `totalElements` is read). */
export const AUDIT_COUNT_PAGE_SIZE = 1;

/** Labels of the event `details` attributes (adminAudit.detailKeys.*); unknown keys fall back to a humanised name. */
export const AUDIT_DETAIL_LABEL_KEYS: Record<string, string> = {
  channel: 'adminAudit.detailKeys.channel',
  templateCode: 'adminAudit.detailKeys.templateCode',
  originService: 'adminAudit.detailKeys.originService',
  recipient: 'adminAudit.detailKeys.recipient',
  provider: 'adminAudit.detailKeys.provider',
  providerStatus: 'adminAudit.detailKeys.providerStatus',
  providerMessageId: 'adminAudit.detailKeys.providerMessageId',
  attempt: 'adminAudit.detailKeys.attempt',
  status: 'adminAudit.detailKeys.status',
  errorCode: 'adminAudit.detailKeys.errorCode',
  failureReason: 'adminAudit.detailKeys.failureReason',
  messageId: 'adminAudit.detailKeys.messageId',
  gateway: 'adminAudit.detailKeys.gateway',
  operation: 'adminAudit.detailKeys.operation',
  gatewayRef: 'adminAudit.detailKeys.gatewayRef',
  paymentId: 'adminAudit.detailKeys.paymentId',
  reference: 'adminAudit.detailKeys.reference',
  denyReason: 'adminAudit.detailKeys.denyReason',
};

/** A log type shown as a tab: which kind of central audit event it lists (null = every kind). */
export interface AuditTab {
  id: string;
  eventType: AuditEventType | null;
  icon: string;
  /** Translation key (adminAudit.tabs.*). */
  labelKey: string;
  /** Narrows the tab to one feature (the `feature` query filter), e.g. 'dms' for the Documents tab. */
  feature?: string;
}

export const AUDIT_TABS: readonly AuditTab[] = [
  { id: 'ALL', eventType: null, icon: 'bi-list-ul', labelKey: 'adminAudit.tabs.all' },
  { id: 'SCREEN_VIEW', eventType: 'SCREEN_VIEW', icon: 'bi-window', labelKey: 'adminAudit.tabs.screens' },
  { id: 'ACCESS', eventType: 'ACCESS', icon: 'bi-key', labelKey: 'adminAudit.tabs.api' },
  { id: 'DOMAIN', eventType: 'DOMAIN', icon: 'bi-journal-check', labelKey: 'adminAudit.tabs.business' },
  { id: 'DOCUMENTS', eventType: 'DOMAIN', feature: 'dms', icon: 'bi-file-earmark-text', labelKey: 'adminAudit.tabs.documents' },
  { id: 'COMMUNICATION', eventType: 'COMMUNICATION', icon: 'bi-envelope', labelKey: 'adminAudit.tabs.notifications' },
  { id: 'PAYMENT_GATEWAY', eventType: 'PAYMENT_GATEWAY', icon: 'bi-credit-card', labelKey: 'adminAudit.tabs.payments' },
];

/** A UUID or other long machine id (letters, digits and dashes only): shown shortened. A readable key such as a screen key (admin.finance, access_management.x) has dots or underscores and is shown whole. */
export const AUDIT_OPAQUE_ID = /^[A-Za-z0-9-]+$/;
