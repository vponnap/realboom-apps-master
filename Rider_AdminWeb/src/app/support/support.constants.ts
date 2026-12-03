import type { RouStatTone } from 'rou-shared-lib';

/** Column definition: `key` is the row field, `labelKey` the translated heading. */
export interface SupportColumnDef {
  key: string;
  labelKey: string;
}

export const SUPPORT_TABLE_COLUMNS: readonly SupportColumnDef[] = [
  { key: 'ticketId', labelKey: 'adminSupport.table.ticketId' },
  { key: 'issueType', labelKey: 'adminSupport.table.issueType' },
  { key: 'description', labelKey: 'adminSupport.table.description' },
  { key: 'priority', labelKey: 'adminSupport.table.priority' },
  { key: 'status', labelKey: 'adminSupport.table.status' },
  { key: 'raisedBy', labelKey: 'adminSupport.table.raisedBy' },
  { key: 'requesterType', labelKey: 'adminSupport.table.requesterType' },
  { key: 'category', labelKey: 'adminSupport.table.category' },
  { key: 'createdAt', labelKey: 'adminSupport.table.createdAt' },
  { key: 'lastMessageAt', labelKey: 'adminSupport.table.lastMessageAt' },
];

export type SupportStatId = 'openTickets' | 'slaBreached' | 'avgResolution' | 'resolvedToday';

export interface SupportStatTile {
  id: SupportStatId;
  labelKey: string;
  icon: string;
  tone: RouStatTone;
}

/** Headline tiles above the ticket list; values come from the SLA report (or the list total). */
export const SUPPORT_STAT_TILES: readonly SupportStatTile[] = [
  { id: 'openTickets', labelKey: 'adminSupport.stats.openTickets', icon: 'bi-inbox-fill', tone: 'blue' },
  { id: 'slaBreached', labelKey: 'adminSupport.stats.slaBreached', icon: 'bi-shield-exclamation', tone: 'purple' },
  { id: 'avgResolution', labelKey: 'adminSupport.stats.avgResolution', icon: 'bi-clock-fill', tone: 'orange' },
  { id: 'resolvedToday', labelKey: 'adminSupport.stats.resolvedToday', icon: 'bi-check-circle-fill', tone: 'green' },
];

/** Date format of the "Created At" column. */
export const SUPPORT_CREATED_AT_FORMAT = 'dd MMM, HH:mm';

export interface SupportStatusFilter {
  /** Value sent to the backend (upper-case status code, or '' for all). */
  value: string;
  /** Translation key (adminSupport.status.*). */
  labelKey: string;
}

export const SUPPORT_STATUS_FILTERS: SupportStatusFilter[] = [
  { value: '', labelKey: 'adminSupport.status.all' },
  { value: 'OPEN', labelKey: 'adminSupport.status.open' },
  { value: 'IN_PROGRESS', labelKey: 'adminSupport.status.inProgress' },
  { value: 'ESCALATED', labelKey: 'adminSupport.status.escalated' },
  { value: 'PENDING_USER', labelKey: 'adminSupport.status.pendingUser' },
  { value: 'RESOLVED', labelKey: 'adminSupport.status.resolved' },
  { value: 'CLOSED', labelKey: 'adminSupport.status.closed' },
];

/** Option of a client-side select filter: `value` is the backend code ('' for all), `labelKey` its translation key. */
export interface SupportSelectFilter {
  value: string;
  labelKey: string;
}

/** Who opened the ticket from an app (`requesterType`); STAFF = opened by staff on this screen (no requester type). */
export const SUPPORT_REQUESTER_STAFF = 'STAFF';

export const SUPPORT_REQUESTER_FILTERS: readonly SupportSelectFilter[] = [
  { value: '', labelKey: 'adminSupport.requesterTypes.all' },
  { value: 'CUSTOMER', labelKey: 'adminSupport.requesterTypes.customer' },
  { value: 'DRIVER', labelKey: 'adminSupport.requesterTypes.driver' },
  { value: SUPPORT_REQUESTER_STAFF, labelKey: 'adminSupport.requesterTypes.staff' },
];

export const SUPPORT_CATEGORY_FILTERS: readonly SupportSelectFilter[] = [
  { value: '', labelKey: 'adminSupport.categories.all' },
  { value: 'RIDE', labelKey: 'adminSupport.categories.ride' },
  { value: 'PAYMENT', labelKey: 'adminSupport.categories.payment' },
  { value: 'ACCOUNT', labelKey: 'adminSupport.categories.account' },
  { value: 'SAFETY', labelKey: 'adminSupport.categories.safety' },
  { value: 'OTHER', labelKey: 'adminSupport.categories.other' },
];

export const SUPPORT_REQUESTER_TYPE_LABEL_KEYS: Record<string, string> = {
  customer: 'adminSupport.requesterTypes.customer',
  driver: 'adminSupport.requesterTypes.driver',
  staff: 'adminSupport.requesterTypes.staff',
};

export const SUPPORT_CATEGORY_LABEL_KEYS: Record<string, string> = {
  ride: 'adminSupport.categories.ride',
  payment: 'adminSupport.categories.payment',
  account: 'adminSupport.categories.account',
  safety: 'adminSupport.categories.safety',
  other: 'adminSupport.categories.other',
};

/** Lower-cased statuses on which the ticket is finished: no reply, resolve or escalate. */
export const SUPPORT_FINISHED_STATUSES: readonly string[] = ['resolved', 'closed'];

/** Lower-cased statuses from which a ticket may still be escalated. */
export const SUPPORT_ESCALATABLE_STATUSES: readonly string[] = ['open', 'in_progress', 'pending_user'];

/** Longest staff message the AdminAPI accepts (same limit as the self-service thread). */
export const SUPPORT_MESSAGE_MAX_LENGTH = 2000;

/** Date format of message times in the ticket thread. */
export const SUPPORT_MESSAGE_TIME_FORMAT = 'dd MMM, HH:mm';

/** Sender types (lower-cased) whose messages come from the support side when `sender` is missing (old messages). */
export const SUPPORT_STAFF_SENDER_TYPES: readonly string[] = ['admin', 'agent', 'system', 'staff', 'support'];

export const SUPPORT_PAGE_SIZE_OPTIONS: number[] = [10, 20, 50, 100];

/** Display-label translation keys for enum codes; lookups use the lower-cased code. */
export const SUPPORT_STATUS_LABEL_KEYS: Record<string, string> = {
  open: 'adminSupport.status.open',
  in_progress: 'adminSupport.status.inProgress',
  escalated: 'adminSupport.status.escalated',
  pending_user: 'adminSupport.status.pendingUser',
  resolved: 'adminSupport.status.resolved',
  closed: 'adminSupport.status.closed',
};

export const SUPPORT_PRIORITY_LABEL_KEYS: Record<string, string> = {
  high: 'adminSupport.priority.high',
  medium: 'adminSupport.priority.medium',
  low: 'adminSupport.priority.low',
};

export const SUPPORT_ISSUE_TYPE_LABEL_KEYS: Record<string, string> = {
  overcharged: 'adminSupport.issueTypes.overcharged',
  cancelled: 'adminSupport.issueTypes.cancelled',
  safety: 'adminSupport.issueTypes.safety',
  payment: 'adminSupport.issueTypes.payment',
  other: 'adminSupport.issueTypes.other',
};

export const SUPPORT_ROLE_LABEL_KEYS: Record<string, string> = {
  user: 'adminSupport.roles.user',
  driver: 'adminSupport.roles.driver',
  vendor: 'adminSupport.roles.vendor',
};

export const SUPPORT_SENDER_LABEL_KEYS: Record<string, string> = {
  user: 'adminSupport.senders.user',
  agent: 'adminSupport.senders.agent',
  system: 'adminSupport.senders.system',
  driver: 'adminSupport.senders.driver',
  admin: 'adminSupport.senders.agent',
  requester: 'adminSupport.senders.requester',
  support: 'adminSupport.senders.support',
};

export const SUPPORT_ACTION_TAKEN_LABEL_KEYS: Record<string, string> = {
  none: 'adminSupport.actionTaken.none',
  warning: 'adminSupport.actionTaken.warning',
  refund: 'adminSupport.actionTaken.refund',
};
