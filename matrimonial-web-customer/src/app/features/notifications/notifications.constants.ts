export const NOTIFICATIONS_SCREEN_KEY = 'notifications.inbox';

/** Notifications per page of the inbox. */
export const NOTIFICATIONS_PAGE_SIZE = 20;

/** How often the bell's unread count is refreshed while a member is signed in. */
export const UNREAD_POLL_MS = 60_000;

/** Counts above this show as "99+" on the bell. */
export const UNREAD_BADGE_MAX = 99;

/** Rider_NMS paths below `environment.nmsApiUrl`. */
export const NMS_PATHS = {
  list: '/in-app/notifications',
  unread: '/in-app/notifications/unread-count',
  markRead: (id: string) => `/in-app/notifications/${encodeURIComponent(id)}/read`,
  markAllRead: '/in-app/notifications/read-all',
} as const;
