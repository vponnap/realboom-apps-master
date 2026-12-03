/** Delivery channel codes are sent to the backend; labels are looked up via adminNotifications.channels.<code>. */
export const BROADCAST_CHANNEL_CODES = ['PUSH', 'SMS', 'IN_APP'] as const;

export const TEMPLATE_CHANNEL_CODES = ['PUSH', 'SMS', 'IN_APP', 'EMAIL', 'WHATSAPP'] as const;

export interface AudienceOption {
  value: string;
  labelKey: string;
}

export const AUDIENCE_OPTIONS: AudienceOption[] = [
  { value: 'ALL', labelKey: 'adminNotifications.audiences.ALL' },
  { value: 'USERS', labelKey: 'adminNotifications.audiences.USERS' },
  { value: 'DRIVERS', labelKey: 'adminNotifications.audiences.DRIVERS' },
  { value: 'VENDORS', labelKey: 'adminNotifications.audiences.VENDORS' },
];

export const BROADCAST_STATUS_BADGE_CLASSES: Record<string, string> = {
  SENT: 'badge-sent',
  SCHEDULED: 'badge-scheduled',
  CANCELLED: 'badge-cancelled',
  FAILED: 'badge-failed',
};

/** A table column: `key` is the dot-path into the row, `labelKey` the heading's translation key. */
export interface NotificationColumnDef {
  key: string;
  labelKey: string;
}

export const BROADCAST_TABLE_COLUMNS: readonly NotificationColumnDef[] = [
  { key: 'title', labelKey: 'adminNotifications.table.titlePreview' },
  { key: 'channels', labelKey: 'adminNotifications.table.channels' },
  { key: 'target_audience', labelKey: 'adminNotifications.table.audience' },
  { key: 'status', labelKey: 'adminNotifications.table.status' },
  { key: 'created_at', labelKey: 'adminNotifications.table.createdAt' },
];

export const TEMPLATE_TABLE_COLUMNS: readonly NotificationColumnDef[] = [
  { key: 'name', labelKey: 'adminNotifications.templates.name' },
  { key: 'channel', labelKey: 'adminNotifications.templates.channel' },
  { key: 'subject', labelKey: 'adminNotifications.templates.subject' },
  { key: 'body', labelKey: 'adminNotifications.templates.body' },
];

/** Characters of a message / template body shown in a table cell before it is cut with an ellipsis. */
export const TABLE_PREVIEW_MAX_LENGTH = 80;

export const BROADCAST_TITLE_MAX_LENGTH = 200;
export const BROADCAST_MESSAGE_MAX_LENGTH = 1000;
