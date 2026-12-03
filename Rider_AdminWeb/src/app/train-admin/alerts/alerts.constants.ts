import { StatusTone } from '../../shared/ui/ui.constants';

/** Severity codes the server sends, in display order. */
export const ALERT_SEVERITIES: readonly string[] = ['critical', 'warning'];

export const ALERT_SEVERITY_TONES: Readonly<Record<string, StatusTone>> = {
  critical: 'danger',
  warning: 'warning',
};

export const ALERT_SEVERITY_LABEL_KEYS: Readonly<Record<string, string>> = {
  critical: 'adminTrainAlerts.severity.critical',
  warning: 'adminTrainAlerts.severity.warning',
};

/** Translation key of the headline per alert type code; unknown types fall back to the raw code. */
export const ALERT_TYPE_TITLE_KEYS: Readonly<Record<string, string>> = {
  RECONCILIATION_MANUAL_REVIEW: 'adminTrainAlerts.types.RECONCILIATION_MANUAL_REVIEW.title',
  PAYMENT_CAPTURED_BOOKING_FAILED: 'adminTrainAlerts.types.PAYMENT_CAPTURED_BOOKING_FAILED.title',
  REFUND_FAILED: 'adminTrainAlerts.types.REFUND_FAILED.title',
  REFUND_STUCK: 'adminTrainAlerts.types.REFUND_STUCK.title',
  REFUND_FLAGGED: 'adminTrainAlerts.types.REFUND_FLAGGED.title',
};

/** Translation key of the explanation per alert type code. */
export const ALERT_TYPE_DESCRIPTION_KEYS: Readonly<Record<string, string>> = {
  RECONCILIATION_MANUAL_REVIEW: 'adminTrainAlerts.types.RECONCILIATION_MANUAL_REVIEW.description',
  PAYMENT_CAPTURED_BOOKING_FAILED: 'adminTrainAlerts.types.PAYMENT_CAPTURED_BOOKING_FAILED.description',
  REFUND_FAILED: 'adminTrainAlerts.types.REFUND_FAILED.description',
  REFUND_STUCK: 'adminTrainAlerts.types.REFUND_STUCK.description',
  REFUND_FLAGGED: 'adminTrainAlerts.types.REFUND_FLAGGED.description',
};

/** Where an operator goes to act on an alert type (router link, relative to the AdminWeb root). */
export const ALERT_TYPE_LINKS: Readonly<Record<string, string>> = {
  RECONCILIATION_MANUAL_REVIEW: '/train-admin/reconciliation',
  PAYMENT_CAPTURED_BOOKING_FAILED: '/train-admin/refunds/stuck',
  REFUND_FAILED: '/train-admin/refunds',
  REFUND_STUCK: '/train-admin/refunds/stuck',
  REFUND_FLAGGED: '/train-admin/refunds',
};

/** The server returns at most this many alerts; the screen says so when it is reached. */
export const ALERTS_LIST_LIMIT = 200;

/** Columns of the alerts table (headings are translation keys; cell text is rendered by the screen). */
export const ALERT_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'severity', labelKey: 'adminTrainAlerts.cols.severity' },
  { key: 'type', labelKey: 'adminTrainAlerts.cols.alert' },
  { key: 'description', labelKey: 'adminTrainAlerts.cols.description' },
  { key: 'booking', labelKey: 'adminTrainAlerts.cols.booking' },
  { key: 'pnr', labelKey: 'adminTrainAlerts.cols.pnr' },
  { key: 'amount', labelKey: 'adminTrainAlerts.cols.amount' },
  { key: 'occurredAt', labelKey: 'adminTrainAlerts.cols.updated' },
];

export const ALERT_DATE_FORMAT = 'medium';
