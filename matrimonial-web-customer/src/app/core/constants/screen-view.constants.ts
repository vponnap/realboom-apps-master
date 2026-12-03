/**
 * Screen keys for the audit trail (Rider_AuditService SCREEN_VIEW events).
 *
 * Keys are queryable history: never rename one once released, never translate it. A key is resolved per
 * navigation in this order:
 *   1. `data: { screenKey: '...' }` on the route (the deepest route declaring one wins),
 *   2. {@link SCREEN_KEYS_BY_ROUTE}, keyed by the full route template (routeConfig paths joined with '/'),
 *   3. a sanitised dotted form of the URL path.
 * Member screens use `<area>.*` keys (e.g. `auth.login`, `home.dashboard`); the feature is the first segment.
 */
export const SCREEN_KEYS_BY_ROUTE: Readonly<Record<string, string>> = {
  login: 'auth.login',
  register: 'auth.register',
  'register/verify': 'auth.register-verify',
  'register/done': 'auth.register-done',
  'change-password': 'auth.change-password',
  home: 'home.dashboard',
};

/** Master switch for screen-view reporting. */
export const SCREEN_VIEW_AUDIT_ENABLED = true;

/** Gateway path (below environment.gatewayUrl): Rider_AuditService serves `/api/v1/audit/...`. */
export const SCREEN_VIEWS_PATH = '/v1/audit/screen-views';

/** Channel this app reports under: members appear in the audit screen like the mobile app's (Rider_AuditService AppChannel.CUSTOMER_APP). */
export const SCREEN_VIEW_APP_CHANNEL = 'CUSTOMER_APP';

/** `details.platform` of every event. */
export const SCREEN_VIEW_PLATFORM = 'web';

/** Keys starting with this prefix take their feature from the first two segments (`admin.x`). */
export const ADMIN_SCREEN_KEY_PREFIX = 'admin.';

export const SCREEN_VIEW_MAX_BUFFERED = 200;
/** Events per request during normal operation. */
export const SCREEN_VIEW_BATCH_SIZE = 20;
/** Events per request when flushing on tab hide/unload (server maximum), to need fewer keepalive requests. */
export const SCREEN_VIEW_UNLOAD_BATCH_SIZE = 50;
export const SCREEN_VIEW_FLUSH_INTERVAL_MS = 15_000;
/** Stop sending for this long after the server answers 429. */
export const SCREEN_VIEW_RATE_LIMIT_PAUSE_MS = 60_000;
export const SCREEN_VIEW_MAX_KEY_LENGTH = 100;

/** Matches Rider_AuditService's screen key pattern. */
export const SCREEN_KEY_PATTERN = /^[a-z][a-z0-9_-]*(\.[a-z0-9_-]+)*$/;
