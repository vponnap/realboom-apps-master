/** Screen-view reporting settings (Rider_AuditService: batch <= 50, 60 events per user per minute). */
export const SCREEN_VIEW_ENDPOINT_PATH = '/v1/audit/screen-views';
export const SCREEN_VIEW_APP_CHANNEL = 'ADMIN_WEB';
export const SCREEN_VIEW_MAX_BATCH = 50;
/** In-memory queue cap; the oldest events are dropped beyond it. */
export const SCREEN_VIEW_MAX_QUEUE = 200;
export const SCREEN_VIEW_FLUSH_INTERVAL_MS = 15_000;
/** The same screen key reported again within this window is treated as a repeat and ignored. */
export const SCREEN_VIEW_DEDUPE_WINDOW_MS = 5_000;
export const SCREEN_VIEW_TOKEN_STORAGE_KEY = 'access_token';
