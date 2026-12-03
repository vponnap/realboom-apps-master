import { AuditEvent, AuditPayload } from '../audit-events/audit-events.models';
import { AUDIT_ACTION_FILTERS, AUDIT_SYSTEM_USER_TYPES } from './audit.constants';
import { AuditLog, AuditPayloadState } from './audit.models';

/** Verb shown for an HTTP method (the Action column of an access event). */
const METHOD_VERB: Record<string, string> = { GET: 'view', POST: 'create', PUT: 'update', PATCH: 'update', DELETE: 'delete' };

function lower(value: string | null | undefined): string {
  return (value ?? '').toLowerCase();
}

/** Result badge value (`success` | `failed` | `denied`) for an event outcome; unknown outcomes count as success. */
export function resultOf(event: AuditEvent): string {
  switch ((event.outcome ?? '').toUpperCase()) {
    case 'FAILURE':
      return 'failed';
    case 'DENIED':
      return 'denied';
    default:
      return 'success';
  }
}

/** The single "what happened" label of an event, by event type. */
export function actionOf(event: AuditEvent): string {
  const d = event.details ?? {};
  switch (event.eventType) {
    case 'ACCESS':
      return `${METHOD_VERB[(event.method ?? '').toUpperCase()] ?? lower(event.method) ?? 'access'}${event.feature ? ' · ' + event.feature : ''}`;
    case 'COMMUNICATION':
      return `notify · ${[d['channel'], d['templateCode']].filter(Boolean).join(' · ') || 'message'}`;
    case 'PAYMENT_GATEWAY':
      return `payment · ${[d['gateway'], d['operation']].filter(Boolean).join(' ') || 'gateway call'}`;
    case 'SCREEN_VIEW':
      return `screen · ${event.screenKey ?? ''}`.trim();
    default:
      return d['action'] ?? lower(event.eventType);
  }
}

/** The error code to show: an explicit one from the details, else a failing HTTP status. */
function errorCodeOf(event: AuditEvent): string | null {
  const explicit = event.reasonCode ?? event.details?.['errorCode'] ?? event.details?.['failureReason'];
  if (explicit) return explicit;
  return event.statusCode != null && event.statusCode >= 400 ? String(event.statusCode) : null;
}

/** Maps one central audit event onto the log shape this screen has always rendered. */
export function toAuditLog(event: AuditEvent): AuditLog {
  const id = String(event.id);
  const userId = event.userId ?? null;
  const isSystem = !userId || AUDIT_SYSTEM_USER_TYPES.includes((event.userType ?? '').toUpperCase());
  const role = event.role ?? (isSystem ? null : event.userType ?? null);
  return {
    id,
    log_id: event.eventId ?? id,
    adminUserId: isSystem ? null : userId,
    admin_user_id: isSystem ? null : userId,
    adminUserName: null,
    adminUserEmail: null,
    adminRole: role,
    role,
    action: actionOf(event),
    resourceType: event.details?.['documentType'] ?? event.feature ?? event.module ?? null,
    resource_type: event.details?.['documentType'] ?? event.feature ?? event.module ?? null,
    resourceId: event.subjectId ?? event.screenKey ?? null,
    resource_id: event.subjectId ?? event.screenKey ?? null,
    ipAddress: event.ipAddress ?? null,
    ip_address: event.ipAddress ?? null,
    httpMethod: event.method ?? null,
    endpoint: event.path ?? null,
    errorCode: errorCodeOf(event),
    userAgent: event.userAgent ?? null,
    requestId: event.requestId ?? null,
    success: resultOf(event) === 'success',
    result: resultOf(event),
    timestamp: event.occurredAt,
    eventType: event.eventType,
    sourceService: event.sourceService ?? null,
    correlationId: event.correlationId ?? null,
    statusCode: event.statusCode ?? null,
    durationMs: event.durationMs ?? null,
    appChannel: event.appChannel ?? null,
    details: event.details ?? null,
    payloadState: event.eventType === 'ACCESS' ? 'loading' : 'unsupported',
  };
}

/** Pretty-prints a stored body when it is JSON, otherwise returns it unchanged. */
export function prettyBody(text: string | null | undefined): string {
  if (!text) return '';
  try {
    return JSON.stringify(JSON.parse(text), null, 2);
  } catch {
    return text;
  }
}

/** Copies a stored payload onto a log (headers and bodies; the screen pretty-prints them). */
export function withPayload(log: AuditLog, payload: AuditPayload): AuditLog {
  return {
    ...log,
    requestHeaders: payload.requestHeaders ?? null,
    responseHeaders: payload.responseHeaders ?? null,
    requestBody: payload.requestBody ?? null,
    responseBody: payload.responseBody ?? null,
    requestBodyTruncated: payload.requestBodyTruncated,
    responseBodyTruncated: payload.responseBodyTruncated,
    bodyContentType: payload.bodyContentType ?? null,
    payloadState: 'loaded',
  };
}

/** The state of the payload section after a failed payload call. */
export function payloadStateForStatus(status: number): AuditPayloadState {
  if (status === 401 || status === 403) return 'forbidden';
  if (status === 404) return 'none';
  return 'error';
}

/** Maps the action dropdown value onto the query filter (an HTTP method and/or a path fragment). */
export function actionFilter(action: string): { method: string; path: string } {
  return { method: AUDIT_ACTION_FILTERS[action]?.method ?? '', path: AUDIT_ACTION_FILTERS[action]?.path ?? '' };
}

/** Header map -> sorted rows for the headers table. */
export function headerRows(headers: Record<string, string> | null | undefined): Array<{ name: string; value: string }> {
  return Object.entries(headers ?? {})
    .map(([name, value]) => ({ name, value }))
    .sort((a, b) => a.name.localeCompare(b.name));
}
