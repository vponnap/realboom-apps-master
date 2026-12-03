/** Alert types in the order the filter shows them (codes from the service; labels come from translation keys). */
export const ALERT_TYPES = ['LOW_FLOAT', 'LARGE_TRANSFER', 'RECONCILIATION_MISMATCH', 'EVENTS_UNDELIVERED'] as const;

/** Status filter choices; an empty value means all. */
export const ALERT_STATUS_FILTERS = ['OPEN', ''] as const;

/** Most recipient addresses the service accepts. */
export const ALERT_RECIPIENTS_MAX = 10;

/** Pattern of one email address (the service checks again). */
export const ALERT_EMAIL_PATTERN = /^[^@\s,;]+@[^@\s,;]+\.[^@\s,;]+$/;
