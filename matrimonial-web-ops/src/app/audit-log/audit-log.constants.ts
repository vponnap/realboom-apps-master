import { RouCommonTableColumn } from 'rou-shared-lib';

import { AuditLog } from '../shared/models/models';
import { cellDateTime } from '../shared/utils/table-cells';

export const AUDIT_LOG_I18N = 'matrimonyOps.auditLog.';

/** A column whose heading is a translation key, resolved when the table is rendered. */
export type AuditLogKeyedColumn = Omit<RouCommonTableColumn<AuditLog>, 'label'> & { labelKey: string };

/** Translation keys for the audit action codes; an unknown code falls back to the raw value. */
export const AUDIT_ACTION_LABEL_KEYS: Record<string, string> = {
  PROFILE_APPROVED: `${AUDIT_LOG_I18N}actions.PROFILE_APPROVED`,
  PROFILE_REJECTED: `${AUDIT_LOG_I18N}actions.PROFILE_REJECTED`,
  REPORT_ACTIONED: `${AUDIT_LOG_I18N}actions.REPORT_ACTIONED`,
  REPORT_DISMISSED: `${AUDIT_LOG_I18N}actions.REPORT_DISMISSED`,
  SUCCESS_STORY_APPROVED: `${AUDIT_LOG_I18N}actions.SUCCESS_STORY_APPROVED`,
  SUCCESS_STORY_REJECTED: `${AUDIT_LOG_I18N}actions.SUCCESS_STORY_REJECTED`,
  OPS_USER_SUSPENDED: `${AUDIT_LOG_I18N}actions.OPS_USER_SUSPENDED`,
  CUSTOMER_ACCOUNT_WARNED: `${AUDIT_LOG_I18N}actions.CUSTOMER_ACCOUNT_WARNED`,
  CUSTOMER_ACCOUNT_SUSPENDED: `${AUDIT_LOG_I18N}actions.CUSTOMER_ACCOUNT_SUSPENDED`,
};

/** Builds the column set; the action cell needs the translator to turn a code into a label. */
export function buildAuditLogColumns(t: (key: string) => string): AuditLogKeyedColumn[] {
  return [
    {
      key: 'action',
      labelKey: `${AUDIT_LOG_I18N}columns.action`,
      render: (log) => {
        const labelKey = AUDIT_ACTION_LABEL_KEYS[log.action];
        return labelKey ? t(labelKey) : log.action;
      },
    },
    { key: 'entityType', labelKey: `${AUDIT_LOG_I18N}columns.entity`, render: (log) => `${log.entityType} · ${log.entityId}` },
    { key: 'actorEmail', labelKey: `${AUDIT_LOG_I18N}columns.actor` },
    { key: 'details', labelKey: `${AUDIT_LOG_I18N}columns.details` },
    { key: 'createdAt', labelKey: `${AUDIT_LOG_I18N}columns.when`, render: (log) => cellDateTime(log.createdAt) },
  ];
}

export const AUDIT_LOG_EMPTY_KEY = `${AUDIT_LOG_I18N}empty`;
