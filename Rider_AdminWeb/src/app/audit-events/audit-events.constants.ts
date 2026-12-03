import { RouStatTone } from 'rou-shared-lib';
import { AuditColumn, AuditDetailValueType, AuditFilter, AuditTabId, AuditEventType } from './audit-events.models';

/** Route path of this screen (its stable screen key lives in shared/constants/screen-keys.ts). */
export const AUDIT_EVENTS_ROUTE_PATH = 'audit-events';

/** Permission keys (AuthService PERMISSION_MAP) -- UI hints only; the gateway enforces the AUDIT_EVENT_* privileges. */
export const AUDIT_EVENTS_PERMISSION = 'audit_events';
export const AUDIT_PAYLOAD_PERMISSION = 'audit_event_payload';
export const AUDIT_PAYLOAD_EXPORT_PERMISSION = 'audit_event_payload_export';

/** Gateway path of the audit service (/api/v1/audit/events). */
export const AUDIT_API_PATH = '/v1/audit';

export const AUDIT_DEFAULT_PAGE_SIZE = 50;
export const AUDIT_PAGE_SIZE_OPTIONS: readonly number[] = [25, 50, 100, 200];
/** Server caps `size` at 200. */
export const AUDIT_MAX_PAGE_SIZE = 200;
/** Default window of the filter bar. */
export const AUDIT_DEFAULT_RANGE_HOURS = 24;
export const AUDIT_RELATED_EVENTS_LIMIT = 200;
/** Characters of a user id shown in the list (the full id is in the tooltip). */
export const AUDIT_SHORT_ID_LENGTH = 8;

export const AUDIT_EMPTY_FILTER: AuditFilter = {
  userId: '',
  role: '',
  feature: '',
  screenKey: '',
  outcome: '',
  channel: '',
  method: '',
  path: '',
  correlationId: '',
  from: '',
  to: '',
};

export interface AuditTabDef {
  id: AuditTabId;
  /** Translation key of the tab label. */
  labelKey: string;
  eventType: AuditEventType | null;
  icon: string;
}

export const AUDIT_TABS: readonly AuditTabDef[] = [
  { id: 'ALL', labelKey: 'adminAuditEvents.tabs.all', eventType: null, icon: 'bi-list-ul' },
  { id: 'ACCESS', labelKey: 'adminAuditEvents.tabs.access', eventType: 'ACCESS', icon: 'bi-key' },
  { id: 'COMMUNICATION', labelKey: 'adminAuditEvents.tabs.communication', eventType: 'COMMUNICATION', icon: 'bi-envelope' },
  { id: 'PAYMENT_GATEWAY', labelKey: 'adminAuditEvents.tabs.paymentGateway', eventType: 'PAYMENT_GATEWAY', icon: 'bi-credit-card' },
  { id: 'SCREEN_VIEW', labelKey: 'adminAuditEvents.tabs.screenView', eventType: 'SCREEN_VIEW', icon: 'bi-window' },
];

const col = (
  id: string,
  type: AuditColumn['type'],
  source: AuditColumn['source'],
  keys: string[],
  labelKey = `adminAuditEvents.columns.${id}`,
): AuditColumn => ({ id, labelKey, source, keys, type });

const TIME = col('time', 'time', 'event', ['occurredAt']);
const USER = col('user', 'user', 'event', ['userId']);
const ROLE = col('role', 'text', 'event', ['role']);
const OUTCOME = col('outcome', 'outcome', 'event', ['outcome']);
const DURATION = col('duration', 'duration', 'event', ['durationMs']);
const LATENCY = col('duration', 'duration', 'event', ['durationMs'], 'adminAuditEvents.columns.latency');

/**
 * Column set per tab: the tabs share one table and only differ in these. The All tab uses type-aware columns
 * (summary, actor, result, source) that read the right fields for each event type; the per-type tabs show the
 * fields of their own type.
 */
export const AUDIT_TAB_COLUMNS: Record<AuditTabId, readonly AuditColumn[]> = {
  ALL: [
    TIME,
    col('eventType', 'type', 'event', ['eventType']),
    col('summary', 'summary', 'event', []),
    col('actor', 'actor', 'event', ['userId']),
    col('result', 'result', 'event', ['outcome']),
    col('source', 'source', 'event', ['appChannel', 'sourceService']),
  ],
  ACCESS: [
    TIME,
    col('method', 'method', 'event', ['method']),
    col('path', 'mono', 'event', ['path']),
    col('status', 'number', 'event', ['statusCode']),
    OUTCOME,
    DURATION,
    USER,
    ROLE,
  ],
  COMMUNICATION: [
    TIME,
    col('template', 'mono', 'details', ['templateCode', 'eventCode', 'template']),
    col('commChannel', 'text', 'details', ['channel', 'notificationChannel']),
    col('provider', 'text', 'details', ['provider']),
    col('recipient', 'mono', 'details', ['recipient']),
    col('attempt', 'number', 'details', ['attempt']),
    OUTCOME,
    col('failureReason', 'text', 'details', ['failureReason', 'errorCode']),
  ],
  PAYMENT_GATEWAY: [
    TIME,
    col('gateway', 'text', 'details', ['gateway']),
    col('operation', 'text', 'details', ['operation']),
    col('gatewayRef', 'mono', 'details', ['gatewayRef', 'reference']),
    col('paymentId', 'mono', 'details', ['paymentId']),
    OUTCOME,
    LATENCY,
  ],
  SCREEN_VIEW: [TIME, col('screenKey', 'mono', 'event', ['screenKey']), USER, col('channel', 'source', 'event', ['appChannel', 'sourceService'])],
};

/** Cell types that carry an outcome (drives the outcome stat cards). */
export const AUDIT_OUTCOME_CELL_TYPES: readonly string[] = ['outcome', 'result'];

/** Enum label keys; unknown codes fall back to the raw code. */
export const AUDIT_EVENT_TYPE_LABEL_KEYS: Record<string, string> = {
  ACCESS: 'adminAuditEvents.eventTypes.ACCESS',
  SCREEN_VIEW: 'adminAuditEvents.eventTypes.SCREEN_VIEW',
  COMMUNICATION: 'adminAuditEvents.eventTypes.COMMUNICATION',
  PAYMENT_GATEWAY: 'adminAuditEvents.eventTypes.PAYMENT_GATEWAY',
  DOMAIN: 'adminAuditEvents.eventTypes.DOMAIN',
};

export const AUDIT_OUTCOME_LABEL_KEYS: Record<string, string> = {
  SUCCESS: 'adminAuditEvents.outcomes.SUCCESS',
  FAILURE: 'adminAuditEvents.outcomes.FAILURE',
  DENIED: 'adminAuditEvents.outcomes.DENIED',
};

export const AUDIT_CHANNEL_LABEL_KEYS: Record<string, string> = {
  WEB: 'adminAuditEvents.channels.WEB',
  ADMIN_WEB: 'adminAuditEvents.channels.ADMIN_WEB',
  WALLET_WEB: 'adminAuditEvents.channels.WALLET_WEB',
  CUSTOMER_APP: 'adminAuditEvents.channels.CUSTOMER_APP',
  DRIVER_APP: 'adminAuditEvents.channels.DRIVER_APP',
  SERVICE: 'adminAuditEvents.channels.SERVICE',
};

/** User type (as stored) -> label key. SYSTEM is the label of service/anonymous events that have no user id. */
export const AUDIT_USER_TYPE_LABEL_KEYS: Record<string, string> = {
  CUSTOMER: 'adminAuditEvents.userTypes.CUSTOMER',
  DRIVER: 'adminAuditEvents.userTypes.DRIVER',
  STAFF: 'adminAuditEvents.userTypes.STAFF',
  SERVICE: 'adminAuditEvents.userTypes.SERVICE',
  ANONYMOUS: 'adminAuditEvents.userTypes.ANONYMOUS',
  SYSTEM: 'adminAuditEvents.userTypes.SYSTEM',
};

/** User types that stand for "the platform itself" when the event has no user id. */
export const AUDIT_SYSTEM_USER_TYPES: readonly string[] = ['SERVICE', 'ANONYMOUS'];

/** Fallback dropdown values used until (or without) the facets call. */
export const AUDIT_OUTCOME_OPTIONS: readonly string[] = ['SUCCESS', 'FAILURE', 'DENIED'];
export const AUDIT_CHANNEL_OPTIONS: readonly string[] = ['WEB', 'ADMIN_WEB', 'WALLET_WEB', 'CUSTOMER_APP', 'DRIVER_APP', 'SERVICE'];
export const AUDIT_METHOD_OPTIONS: readonly string[] = ['GET', 'POST', 'PUT', 'PATCH', 'DELETE'];

/** Outcome -> badge class. */
export const AUDIT_OUTCOME_BADGE: Record<string, string> = {
  SUCCESS: 'wk-chip--success',
  FAILURE: 'wk-chip--danger',
  DENIED: 'wk-chip--warning',
};

/** Delivery / call status (details.status) -> badge class; unknown statuses are neutral. */
export const AUDIT_STATUS_BADGE: Record<string, string> = {
  SENT: 'wk-chip--success',
  DELIVERED: 'wk-chip--success',
  SUCCESS: 'wk-chip--success',
  OK: 'wk-chip--success',
  QUEUED: 'wk-chip--info',
  PENDING: 'wk-chip--info',
  RETRYING: 'wk-chip--warning',
  FAILED: 'wk-chip--danger',
  FAILURE: 'wk-chip--danger',
  ERROR: 'wk-chip--danger',
};

/** The grand-total stat card (the API's `totalElements` for the open tab and filters). */
export const AUDIT_TOTAL_STAT: { labelKey: string; hintKey: string; icon: string; tone: RouStatTone } = {
  labelKey: 'adminAuditEvents.stats.total',
  hintKey: 'adminAuditEvents.stats.totalHint',
  icon: 'bi-journal-text',
  tone: 'blue',
};

/** Outcome stat cards: counted over the rows of the current page (the API returns only the grand total). */
export interface AuditOutcomeStat {
  code: string;
  icon: string;
  tone: RouStatTone;
}

export const AUDIT_OUTCOME_STATS: readonly AuditOutcomeStat[] = [
  { code: 'SUCCESS', icon: 'bi-check-circle-fill', tone: 'green' },
  { code: 'FAILURE', icon: 'bi-x-octagon-fill', tone: 'purple' },
  { code: 'DENIED', icon: 'bi-slash-circle-fill', tone: 'orange' },
];

/** Hint under the per-page outcome counts. */
export const AUDIT_PAGE_STAT_HINT_KEY = 'adminAuditEvents.stats.pageHint';

/** Date and time of an event in the list, as an Angular `formatDate` pattern. */
export const AUDIT_LIST_TIME_FORMAT = 'dd MMM yyyy HH:mm:ss';

/** Event types whose related-events list is shown as an origin -> destination timeline. */
export const AUDIT_TIMELINE_EVENT_TYPES: readonly string[] = ['COMMUNICATION', 'PAYMENT_GATEWAY'];

/** Only the gateway's ACCESS events carry stored headers and bodies; every other type is recorded without them. */
export const AUDIT_PAYLOAD_EVENT_TYPES: readonly string[] = ['ACCESS'];

/** Bodies longer than this (characters or lines) start collapsed in the payload section. */
export const AUDIT_BODY_COLLAPSE_CHARS = 1200;
export const AUDIT_BODY_COLLAPSE_LINES = 18;
/** How long the "Copied" confirmation stays on the copy button. */
export const AUDIT_COPY_FEEDBACK_MS = 1500;

/** Known keys of the free-form `details` map -> label key. Unknown keys are humanised (camelCase -> Sentence case). */
export const AUDIT_DETAIL_LABEL_KEYS: Record<string, string> = {
  channel: 'adminAuditEvents.detailKeys.channel',
  templateCode: 'adminAuditEvents.detailKeys.templateCode',
  originService: 'adminAuditEvents.detailKeys.originService',
  recipient: 'adminAuditEvents.detailKeys.recipient',
  provider: 'adminAuditEvents.detailKeys.provider',
  providerStatus: 'adminAuditEvents.detailKeys.providerStatus',
  providerMessageId: 'adminAuditEvents.detailKeys.providerMessageId',
  attempt: 'adminAuditEvents.detailKeys.attempt',
  status: 'adminAuditEvents.detailKeys.status',
  errorCode: 'adminAuditEvents.detailKeys.errorCode',
  failureReason: 'adminAuditEvents.detailKeys.failureReason',
  messageId: 'adminAuditEvents.detailKeys.messageId',
  entityType: 'adminAuditEvents.detailKeys.entityType',
  entityId: 'adminAuditEvents.detailKeys.entityId',
  gateway: 'adminAuditEvents.detailKeys.gateway',
  operation: 'adminAuditEvents.detailKeys.operation',
  gatewayRef: 'adminAuditEvents.detailKeys.gatewayRef',
  paymentId: 'adminAuditEvents.detailKeys.paymentId',
  reference: 'adminAuditEvents.detailKeys.reference',
  callOutcome: 'adminAuditEvents.detailKeys.callOutcome',
  errorClass: 'adminAuditEvents.detailKeys.errorClass',
  webhookOutcome: 'adminAuditEvents.detailKeys.webhookOutcome',
  signatureValid: 'adminAuditEvents.detailKeys.signatureValid',
  eventType: 'adminAuditEvents.detailKeys.eventType',
  denyReason: 'adminAuditEvents.detailKeys.denyReason',
};

/** Which source a detail field is read from: a property of the event or a key of its `details` map. */
export interface AuditDetailFieldDef {
  source: 'event' | 'details';
  key: string;
  type: AuditDetailValueType;
  /** Shows the "view related events" action under the value. */
  action?: 'related';
}

export interface AuditDetailCardDef {
  id: string;
  titleKey: string;
  icon: string;
  fields: readonly AuditDetailFieldDef[];
  /** Card is dropped unless the event has at least one of these properties. */
  requiresAny?: readonly string[];
  /** Detail keys that, on a failed event, are shown highlighted instead of as plain rows. */
  failureKeys?: readonly string[];
  /** Heading of the failure highlight. */
  failureHeadingKey?: string;
}

const ev = (key: string, type: AuditDetailValueType = 'text', action?: 'related'): AuditDetailFieldDef => ({ source: 'event', key, type, action });
const dt = (key: string, type: AuditDetailValueType = 'text'): AuditDetailFieldDef => ({ source: 'details', key, type });

const CARD_PREFIX = 'adminAuditEvents.detail.cards';

const CALLER_FIELDS: readonly AuditDetailFieldDef[] = [
  ev('userType', 'userType'),
  ev('userId', 'mono'),
  ev('role'),
  ev('roles', 'list'),
  ev('appChannel'),
  ev('tenantId', 'mono'),
];

const CALLER_CARD: AuditDetailCardDef = { id: 'caller', titleKey: `${CARD_PREFIX}.caller`, icon: 'bi-person-badge', fields: CALLER_FIELDS };
const CALLER_IF_KNOWN: AuditDetailCardDef = { ...CALLER_CARD, requiresAny: ['userId', 'role', 'roles'] };

export const AUDIT_IDENTIFIERS_CARD: AuditDetailCardDef = {
  id: 'identifiers',
  titleKey: `${CARD_PREFIX}.identifiers`,
  icon: 'bi-fingerprint',
  fields: [
    ev('id', 'mono'),
    ev('eventId', 'mono'),
    ev('correlationId', 'mono', 'related'),
    ev('requestId', 'mono'),
    ev('sourceService'),
    ev('occurredAt', 'time'),
    ev('receivedAt', 'time'),
  ],
};

/** Title of the card that collects `details` keys no other card shows. */
export const AUDIT_ADDITIONAL_CARD_TITLE_KEY = `${CARD_PREFIX}.additional`;

/** Detail cards per event type, in display order (identifiers and leftover details are appended after these). */
export const AUDIT_DETAIL_CARDS: Record<string, readonly AuditDetailCardDef[]> = {
  ACCESS: [
    {
      id: 'request',
      titleKey: `${CARD_PREFIX}.request`,
      icon: 'bi-arrow-left-right',
      fields: [
        ev('method'),
        ev('path', 'mono'),
        ev('statusCode'),
        ev('outcome', 'outcome'),
        ev('durationMs', 'duration'),
        ev('ipAddress', 'mono'),
        ev('userAgent'),
        ev('privilegeIds', 'list'),
        ev('feature'),
        ev('module'),
        dt('denyReason'),
      ],
    },
    CALLER_CARD,
  ],
  COMMUNICATION: [
    {
      id: 'delivery',
      titleKey: `${CARD_PREFIX}.delivery`,
      icon: 'bi-send',
      fields: [
        dt('channel'),
        dt('provider'),
        dt('status', 'status'),
        ev('outcome', 'outcome'),
        dt('attempt'),
        dt('providerStatus'),
        dt('recipient', 'mono'),
        dt('templateCode', 'mono'),
        dt('originService'),
        dt('entityType'),
        dt('entityId', 'mono'),
        dt('messageId', 'mono'),
        dt('providerMessageId', 'mono'),
        dt('errorCode'),
        dt('failureReason'),
      ],
      failureKeys: ['errorCode', 'failureReason'],
      failureHeadingKey: `${CARD_PREFIX}.deliveryFailed`,
    },
    CALLER_IF_KNOWN,
  ],
  PAYMENT_GATEWAY: [
    {
      id: 'gateway',
      titleKey: `${CARD_PREFIX}.gatewayCall`,
      icon: 'bi-credit-card-2-front',
      fields: [
        dt('gateway'),
        dt('operation'),
        dt('gatewayRef', 'mono'),
        dt('paymentId', 'mono'),
        dt('reference', 'mono'),
        dt('callOutcome'),
        ev('outcome', 'outcome'),
        ev('durationMs', 'duration'),
        dt('eventType'),
        dt('webhookOutcome'),
        dt('signatureValid', 'bool'),
        dt('errorClass'),
        dt('errorCode'),
        dt('failureReason'),
      ],
      failureKeys: ['errorCode', 'failureReason', 'errorClass'],
      failureHeadingKey: `${CARD_PREFIX}.gatewayFailed`,
    },
    CALLER_IF_KNOWN,
  ],
  SCREEN_VIEW: [
    {
      id: 'screen',
      titleKey: `${CARD_PREFIX}.screen`,
      icon: 'bi-window',
      fields: [ev('screenKey', 'mono'), ev('feature'), ev('module'), ev('appChannel')],
    },
    CALLER_CARD,
  ],
  DOMAIN: [
    {
      id: 'action',
      titleKey: `${CARD_PREFIX}.action`,
      icon: 'bi-lightning-charge',
      fields: [ev('method'), ev('path', 'mono'), ev('feature'), ev('module'), ev('outcome', 'outcome'), ev('durationMs', 'duration')],
    },
    CALLER_CARD,
  ],
};
