/** Event types the audit trail knows about (Rider_AuditService AuditEventType). */
export type AuditEventType = 'ACCESS' | 'SCREEN_VIEW' | 'COMMUNICATION' | 'PAYMENT_GATEWAY' | 'DOMAIN';

/** Tabs of the screen; ALL has no event type filter. */
export type AuditTabId = 'ALL' | 'ACCESS' | 'COMMUNICATION' | 'PAYMENT_GATEWAY' | 'SCREEN_VIEW';

/** CommonResponseObject envelope used by Rider_AuditService. */
export interface AuditEnvelope<T> {
  success: boolean;
  message?: string | null;
  responseObject?: T | null;
  errorCode?: string | null;
}

/** One audit event as returned by the query endpoints (never carries headers or bodies). */
export interface AuditEvent {
  id: number;
  eventId?: string | null;
  eventType: string;
  occurredAt: string;
  receivedAt?: string | null;
  sourceService?: string | null;
  userId?: string | null;
  userType?: string | null;
  role?: string | null;
  roles?: string[] | null;
  privilegeIds?: number[] | null;
  feature?: string | null;
  module?: string | null;
  screenKey?: string | null;
  method?: string | null;
  path?: string | null;
  statusCode?: number | null;
  outcome?: string | null;
  durationMs?: number | null;
  correlationId?: string | null;
  requestId?: string | null;
  ipAddress?: string | null;
  userAgent?: string | null;
  appChannel?: string | null;
  tenantId?: string | null;
  /** First-class subject of a business event, e.g. subjectType DOCUMENT and the document id. */
  subjectType?: string | null;
  subjectId?: string | null;
  reasonCode?: string | null;
  details?: Record<string, string> | null;
}

/** Spring-style page, as PageResult in the service. */
export interface AuditPage<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  size: number;
  number: number;
  numberOfElements: number;
  first: boolean;
  last: boolean;
  empty: boolean;
}

/** Distinct values for the filter dropdowns. */
export interface AuditFacets {
  eventTypes: string[];
  roles: string[];
  features: string[];
  screenKeys: string[];
  outcomes: string[];
  channels: string[];
}

/** Stored (already redacted) headers and bodies of one event. */
export interface AuditPayload {
  eventId?: string | null;
  requestHeaders?: Record<string, string> | null;
  responseHeaders?: Record<string, string> | null;
  requestBody?: string | null;
  responseBody?: string | null;
  requestBodyTruncated: boolean;
  responseBodyTruncated: boolean;
  requestBodySize?: number | null;
  responseBodySize?: number | null;
  bodyContentType?: string | null;
}

/** Filter-bar model. Dates are datetime-local strings (local time); empty string means "not set". */
export interface AuditFilter {
  userId: string;
  role: string;
  feature: string;
  screenKey: string;
  outcome: string;
  channel: string;
  method: string;
  path: string;
  correlationId: string;
  from: string;
  to: string;
}

/** Everything a search needs besides the filter. */
export interface AuditSearchRequest {
  filter: AuditFilter;
  eventType?: AuditEventType | null;
  page: number;
  size: number;
}

/** How a table cell renders its value. */
export type AuditCellType =
  | 'time'
  | 'text'
  | 'mono'
  | 'type'
  | 'outcome'
  | 'method'
  | 'duration'
  | 'number'
  | 'list'
  | 'summary'
  | 'actor'
  | 'user'
  | 'result'
  | 'source';

/** One table column; values come from the event itself or from its `details` map. */
export interface AuditColumn {
  id: string;
  /** Translation key of the header. */
  labelKey: string;
  source: 'event' | 'details';
  /** First non-empty key wins. */
  keys: string[];
  type: AuditCellType;
}

/** Non-OK outcome of a call, reduced to what the UI distinguishes. */
export type AuditLoadError = 'forbidden' | 'failed';

/** Type-aware one-line summary of an event (what happened), shown in the All tab. */
export interface AuditSummary {
  /** HTTP method chip (ACCESS only). */
  method: string;
  primary: string;
  secondary: string;
  /** Primary text is a path/code and is shown in the monospace face. */
  mono: boolean;
}

/** Human label of who caused an event. */
export interface AuditActor {
  /** Translation key of the label (customer, driver, system, ...); null when text is the label (staff role). */
  labelKey: string | null;
  text: string;
  /** First characters of the user id; empty when the event has no user. */
  shortId: string;
  fullId: string;
}

/** Where an event came from: an app channel (translated) or the emitting service. */
export interface AuditSource {
  labelKey: string | null;
  text: string;
}

/** Everything the list renders for one event, computed once per page load. */
export interface AuditRow {
  event: AuditEvent;
  summary: AuditSummary;
  actor: AuditActor;
  source: AuditSource;
  /** Status code or failure reason shown under the outcome chip. */
  resultNote: string;
  failed: boolean;
}

/** Value kinds of a detail row. */
export type AuditDetailValueType = 'text' | 'mono' | 'time' | 'outcome' | 'status' | 'duration' | 'list' | 'bool' | 'userType';

/** One label/value pair of a detail card. */
export interface AuditDetailRow {
  /** Translation key of the label, or null when label is the (humanised) label. */
  labelKey: string | null;
  label: string;
  value: string;
  /** Translation key of the value (outcome, user type, yes/no); null when the value is shown as is. */
  valueKey: string | null;
  type: AuditDetailValueType;
  chipClass: string;
  /** 'related' adds the view-related-events action under the value. */
  action: 'related' | null;
}

/** Highlighted failure of a delivery or gateway call. */
export interface AuditDetailNote {
  headingKey: string;
  items: AuditDetailRow[];
}

export interface AuditDetailCard {
  id: string;
  titleKey: string;
  icon: string;
  rows: AuditDetailRow[];
  note: AuditDetailNote | null;
}

/** Non-OK outcome of the payload call, reduced to what the UI distinguishes. */
export type AuditPayloadError = 'forbidden' | 'notFound' | 'failed';

/** A stored body ready to show: pretty-printed text plus its display state. */
export interface AuditBodyView {
  text: string;
  truncated: boolean;
  /** Original size in bytes, when the gateway recorded it. */
  size: number | null;
  /** Long bodies start collapsed. */
  long: boolean;
  expanded: boolean;
  copied: boolean;
}

/** A stored payload shaped for the template. */
export interface AuditPayloadView {
  contentType: string;
  requestHeaders: [string, string][];
  responseHeaders: [string, string][];
  requestBody: AuditBodyView;
  responseBody: AuditBodyView;
}
