import { RouCommonTableColumn } from 'rou-shared-lib';

import { EMPTY_CELL } from '../shared/constants/table-cell.constants';
import { OpsReport, ReportEnforcementAction, ReportStatus } from '../shared/models/models';
import { cellDate, cellText } from '../shared/utils/table-cells';

/** Translates a `matrimonyOps.*` key. */
export type Translator = (key: string) => string;

/** Translation keys for the report reason codes; an unknown code falls back to the raw value. */
export const REPORT_REASON_KEYS: Record<string, string> = {
  INAPPROPRIATE_PHOTOS: 'matrimonyOps.reports.reasons.INAPPROPRIATE_PHOTOS',
  FAKE_PROFILE: 'matrimonyOps.reports.reasons.FAKE_PROFILE',
  HARASSMENT: 'matrimonyOps.reports.reasons.HARASSMENT',
  SPAM: 'matrimonyOps.reports.reasons.SPAM',
  OTHER: 'matrimonyOps.reports.reasons.OTHER',
};

export const REPORT_STATUS_KEYS: Record<ReportStatus, string> = {
  PENDING: 'matrimonyOps.reports.statuses.PENDING',
  ACTIONED: 'matrimonyOps.reports.statuses.ACTIONED',
  DISMISSED: 'matrimonyOps.reports.statuses.DISMISSED',
};

/** What was done to the reported member; `NONE` reads as a blank cell (null = no label). */
export const REPORT_ENFORCEMENT_KEYS: Record<ReportEnforcementAction, string | null> = {
  NONE: null,
  WARNING: 'matrimonyOps.reports.enforcement.WARNING',
  SUSPEND_ACCOUNT: 'matrimonyOps.reports.enforcement.SUSPEND_ACCOUNT',
};

/** Options of the "take action" dialog; `value` goes to the API, `labelKey` is shown. */
export const REPORT_ACTION_OPTIONS: { value: ReportEnforcementAction; labelKey: string }[] = [
  { value: 'NONE', labelKey: 'matrimonyOps.reports.actionDialog.optionNone' },
  { value: 'WARNING', labelKey: 'matrimonyOps.reports.actionDialog.optionWarning' },
  { value: 'SUSPEND_ACCOUNT', labelKey: 'matrimonyOps.reports.actionDialog.optionSuspend' },
];

export const REPORTS_EMPTY_MESSAGE_KEY = 'matrimonyOps.reports.empty';

/** Report table columns; headings and coded cells are translated when the table is built. */
export function buildReportsColumns(t: Translator): RouCommonTableColumn<OpsReport>[] {
  const labelOf = (key: string | null | undefined, raw: string): string => (key ? t(key) : raw);
  return [
    { key: 'reportedProfileId', label: t('matrimonyOps.reports.columns.reportedProfile') },
    { key: 'reporterProfileId', label: t('matrimonyOps.reports.columns.reporter') },
    {
      key: 'reason',
      label: t('matrimonyOps.reports.columns.reason'),
      render: (report) => labelOf(REPORT_REASON_KEYS[report.reason], report.reason),
    },
    { key: 'notes', label: t('matrimonyOps.reports.columns.notes'), render: (report) => cellText(report.notes) },
    {
      key: 'status',
      label: t('matrimonyOps.reports.columns.status'),
      render: (report) => labelOf(REPORT_STATUS_KEYS[report.status], report.status),
    },
    {
      key: 'enforcementAction',
      label: t('matrimonyOps.reports.columns.enforcement'),
      render: (report) =>
        report.enforcementAction
          ? (REPORT_ENFORCEMENT_KEYS[report.enforcementAction] === null
              ? EMPTY_CELL
              : labelOf(REPORT_ENFORCEMENT_KEYS[report.enforcementAction], report.enforcementAction))
          : EMPTY_CELL,
    },
    { key: 'createdAt', label: t('matrimonyOps.reports.columns.reported'), render: (report) => cellDate(report.createdAt) },
  ];
}

/** Privilege codes (privilege.json) that unlock the actions on the reports screen. */
export const REPORTS_PRIVILEGES = {
  dismiss: 'MATRIMONY_REPORT_DISMISS',
  action: 'MATRIMONY_REPORT_ACTION',
} as const;

/** Any one of these makes the row-actions column worth showing. */
export const REPORTS_ROW_ACTION_PRIVILEGES: readonly string[] = [
  REPORTS_PRIVILEGES.dismiss,
  REPORTS_PRIVILEGES.action,
];
