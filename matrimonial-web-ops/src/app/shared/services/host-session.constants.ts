/**
 * Where the signed-in session lives. Rider_Web owns sign-in (UAM) and writes these keys to
 * localStorage; the matrimony portal only reads them (same keys Rider_AdminWeb reads), so a
 * sign-out or token refresh in the host is seen here without any message passing.
 */
export const HOST_ACCESS_TOKEN_KEY = 'access_token';
export const HOST_USER_KEY = 'user_data';
export const HOST_REFRESH_TOKEN_KEY = 'refresh_token';

/** The host's sign-in route (Rider_Web). The portal never has a login screen of its own. */
export const HOST_LOGIN_ROUTE = '/auth/login';
/** Route shown when the portal runs standalone (local development) without a session in storage. */
export const STANDALONE_NO_SESSION_ROUTE = '/session-required';

/** UAM roles that grant every ops screen (mirrors matrimonial-api's UAM ops-role mapping). */
export const UAM_OPS_ROLES: readonly string[] = ['SUPER_ADMIN', 'ADMIN', 'OPS'];
export const UAM_AGENT_ROLE = 'AGENT';
/** The portal's own role names, which nav-items and screens are written against. */
export const PORTAL_OPS_ROLE = 'OPS';
export const PORTAL_AGENT_ROLE = 'AGENT';
