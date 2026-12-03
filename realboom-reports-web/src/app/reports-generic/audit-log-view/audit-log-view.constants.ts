/** Display pattern of the trace timestamp (the rouDate pipe applies the user's timezone). */
export const AUDIT_LOG_DATE_FORMAT = 'dd-MM-yyyy hh:mm:ss a';

/** Translation keys of the toasts the trace dialog raises. */
export const AUDIT_LOG_TOAST_KEYS = {
  apiFailed: 'reports.auditLog.toasts.apiFailed',
  retrieve: 'reports.auditLog.toasts.retrieve',
} as const;
