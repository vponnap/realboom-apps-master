import {
  AUDIT_BODY_COLLAPSE_CHARS,
  AUDIT_BODY_COLLAPSE_LINES,
  AUDIT_CHANNEL_LABEL_KEYS,
  AUDIT_SHORT_ID_LENGTH,
  AUDIT_SYSTEM_USER_TYPES,
  AUDIT_USER_TYPE_LABEL_KEYS,
} from './audit-events.constants';
import {
  AuditActor,
  AuditBodyView,
  AuditColumn,
  AuditEvent,
  AuditPayload,
  AuditPayloadView,
  AuditRow,
  AuditSource,
  AuditSummary,
} from './audit-events.models';

/** Value of one key of the event's `details` map; '' when absent. */
export function auditDetail(event: AuditEvent, ...keys: string[]): string {
  const details = event.details ?? {};
  for (const key of keys) {
    const value = details[key];
    if (value !== null && value !== undefined && value !== '') return String(value);
  }
  return '';
}

/** `failureReason` -> `Failure reason`, `SUPER_ADMIN` -> `Super admin` (never upper-case, never run together). */
export function auditHumanize(key: string | null | undefined): string {
  if (!key) return '';
  const spaced = key
    .replace(/[_.\-\s]+/g, ' ')
    .replace(/([a-z0-9])([A-Z])/g, '$1 $2')
    .replace(/([A-Z]+)([A-Z][a-z])/g, '$1 $2')
    .trim()
    .toLowerCase();
  return spaced.charAt(0).toUpperCase() + spaced.slice(1);
}

/** First characters of an id, for tight table cells. */
export function auditShortId(id: string | null | undefined): string {
  return id ? id.slice(0, AUDIT_SHORT_ID_LENGTH) : '';
}

/** Who caused the event, as a human label plus the short id; service/anonymous events with no user read as System. */
export function auditActor(event: AuditEvent): AuditActor {
  const fullId = event.userId ?? '';
  const type = (event.userType ?? '').toUpperCase();
  const base = { shortId: auditShortId(fullId), fullId };
  if (!fullId && (!type || AUDIT_SYSTEM_USER_TYPES.includes(type))) {
    return { ...base, labelKey: AUDIT_USER_TYPE_LABEL_KEYS['SYSTEM'], text: '' };
  }
  if (type === 'STAFF' || !type) {
    const role = event.role || event.roles?.[0] || '';
    return role
      ? { ...base, labelKey: null, text: auditHumanize(role) }
      : { ...base, labelKey: AUDIT_USER_TYPE_LABEL_KEYS['STAFF'], text: '' };
  }
  const key = AUDIT_USER_TYPE_LABEL_KEYS[type];
  return key ? { ...base, labelKey: key, text: '' } : { ...base, labelKey: null, text: auditHumanize(type) };
}

/** App channel (translated) or, without one, the service that emitted the event. */
export function auditSource(event: AuditEvent): AuditSource {
  const channel = event.appChannel ?? '';
  if (channel && Object.prototype.hasOwnProperty.call(AUDIT_CHANNEL_LABEL_KEYS, channel)) {
    return { labelKey: AUDIT_CHANNEL_LABEL_KEYS[channel], text: '' };
  }
  return { labelKey: null, text: channel || event.sourceService || '' };
}

const join = (...parts: string[]): string => parts.filter(Boolean).join(' · ');

/** The "what happened" line of an event, chosen by event type. */
export function auditSummary(event: AuditEvent): AuditSummary {
  const feature = event.feature || event.module || '';
  switch (event.eventType) {
    case 'ACCESS':
      return { method: event.method ?? '', primary: event.path || '', secondary: feature, mono: true };
    case 'COMMUNICATION':
      return {
        method: '',
        primary: auditDetail(event, 'templateCode', 'eventCode', 'template') || auditHumanize(event.eventType),
        secondary: join(auditDetail(event, 'channel', 'notificationChannel'), auditDetail(event, 'provider')),
        mono: true,
      };
    case 'PAYMENT_GATEWAY':
      return {
        method: '',
        primary: join(auditDetail(event, 'gateway'), auditDetail(event, 'operation')) || auditHumanize(event.eventType),
        secondary: auditDetail(event, 'gatewayRef', 'paymentId', 'reference'),
        mono: false,
      };
    case 'SCREEN_VIEW':
      return { method: '', primary: event.screenKey || '', secondary: feature, mono: true };
    default:
      return {
        method: event.method ?? '',
        primary: auditDetail(event, 'action') || event.path || event.screenKey || auditHumanize(event.eventType),
        secondary: feature,
        mono: false,
      };
  }
}

/** What goes under the outcome chip: the HTTP status of an access, otherwise the reason a non-success happened. */
export function auditResultNote(event: AuditEvent): string {
  if (event.eventType === 'ACCESS') return event.statusCode ? String(event.statusCode) : '';
  if (!event.outcome || event.outcome === 'SUCCESS') return '';
  return auditDetail(event, 'errorCode', 'failureReason', 'denyReason') || (event.statusCode ? String(event.statusCode) : '');
}

/** One list row: everything the table renders for the event, computed once. */
export function auditRowModel(event: AuditEvent): AuditRow {
  return {
    event,
    summary: auditSummary(event),
    actor: auditActor(event),
    source: auditSource(event),
    resultNote: auditResultNote(event),
    failed: event.outcome === 'FAILURE',
  };
}

/** Raw value of a column for an event: first non-empty key of the source; '' when none. */
export function auditCellRaw(event: AuditEvent, column: AuditColumn): string {
  const bag: Record<string, unknown> =
    column.source === 'details' ? { ...(event.details ?? {}) } : (event as unknown as Record<string, unknown>);
  for (const key of column.keys) {
    const value = bag[key];
    if (value === null || value === undefined || value === '') continue;
    if (Array.isArray(value)) {
      if (value.length === 0) continue;
      return value.join(', ');
    }
    return String(value);
  }
  return '';
}

/** Translation key for a code, or null when the code has no key (callers then show the raw code). */
export function auditLabelKey(map: Record<string, string>, code: string | null | undefined): string | null {
  return code && Object.prototype.hasOwnProperty.call(map, code) ? map[code] : null;
}

/** Pretty-prints a JSON body; non-JSON (or cut-off JSON) text is returned unchanged. */
export function auditPrettyBody(body: string | null | undefined): string {
  if (!body) return '';
  try {
    return JSON.stringify(JSON.parse(body), null, 2);
  } catch {
    return body;
  }
}

/** Pretty-prints a header map, one `Name: value` per line. */
export function auditHeaderLines(headers: Record<string, string> | null | undefined): string {
  return Object.entries(headers ?? {})
    .map(([k, v]) => `${k}: ${v}`)
    .join('\n');
}

/** Orders events oldest first by occurredAt (stable for equal times). */
export function auditSortByTime<T extends { occurredAt: string }>(events: readonly T[], direction: 'asc' | 'desc'): T[] {
  const sign = direction === 'asc' ? 1 : -1;
  return [...events].sort((a, b) => sign * (Date.parse(a.occurredAt) - Date.parse(b.occurredAt)));
}

/** Header map -> `[name, value]` pairs in stored order. */
export function auditHeaderEntries(headers: Record<string, string> | null | undefined): [string, string][] {
  return Object.entries(headers ?? {});
}

/** Pretty-printed body with its truncation flag, original size and collapsed/expanded state. */
export function auditBodyView(body: string | null | undefined, truncated: boolean, size: number | null | undefined): AuditBodyView {
  const text = auditPrettyBody(body);
  const lines = text ? text.split('\n').length : 0;
  return {
    text,
    truncated: !!truncated,
    size: size ?? null,
    long: text.length > AUDIT_BODY_COLLAPSE_CHARS || lines > AUDIT_BODY_COLLAPSE_LINES,
    expanded: false,
    copied: false,
  };
}

/** Shapes the stored payload for display. */
export function auditPayloadView(p: AuditPayload): AuditPayloadView {
  return {
    contentType: p.bodyContentType ?? '',
    requestHeaders: auditHeaderEntries(p.requestHeaders),
    responseHeaders: auditHeaderEntries(p.responseHeaders),
    requestBody: auditBodyView(p.requestBody, p.requestBodyTruncated, p.requestBodySize),
    responseBody: auditBodyView(p.responseBody, p.responseBodyTruncated, p.responseBodySize),
  };
}
