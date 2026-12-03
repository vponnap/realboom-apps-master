/** One audit record as this screen renders it: the classic audit-log fields plus the central audit trail's extras. */
export type AuditPayloadState = 'loading' | 'loaded' | 'none' | 'forbidden' | 'error' | 'unsupported';

export interface AuditLog {
  id?: string;
  log_id: string;
  adminUserId?: string | null;
  adminUserName?: string | null;
  adminUserEmail?: string | null;
  action: string;
  admin_user_id: string | null;
  adminRole?: string | null;
  role: string | null;
  resourceType?: string | null;
  resource_type: string | null;
  resourceId?: string | null;
  resource_id: string | null;
  ipAddress?: string | null;
  ip_address: string | null;
  httpMethod?: string | null;
  endpoint?: string | null;
  before?: Record<string, unknown> | null;
  after?: Record<string, unknown> | null;
  errorCode?: string | null;
  userAgent?: string | null;
  requestId?: string | null;
  success?: boolean;
  result?: string;
  timestamp: string;
  /** From the central audit trail. */
  eventType?: string;
  sourceService?: string | null;
  correlationId?: string | null;
  statusCode?: number | null;
  durationMs?: number | null;
  appChannel?: string | null;
  details?: Record<string, string> | null;
  /** Stored (already redacted) headers and bodies; filled when the detail is opened. */
  requestHeaders?: Record<string, string> | null;
  responseHeaders?: Record<string, string> | null;
  requestBody?: string | null;
  responseBody?: string | null;
  requestBodyTruncated?: boolean;
  responseBodyTruncated?: boolean;
  bodyContentType?: string | null;
  payloadState?: AuditPayloadState;
}

export interface AuditStats {
  totalLogs: number;
  successCount: number;
  failureCount: number;
  todayCount: number;
  successRate: number;
}
