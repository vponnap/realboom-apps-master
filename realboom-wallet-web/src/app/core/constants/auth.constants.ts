/** localStorage keys of the session (same names as Rider_Web, so the two apps behave the same). */
export const ACCESS_TOKEN_STORAGE_KEY = 'access_token';
export const REFRESH_TOKEN_STORAGE_KEY = 'refresh_token';
export const USER_DATA_STORAGE_KEY = 'user_data';

/** Rider_UAM self-service identity endpoints, relative to environment.uamApiUrl. */
export const UAM_PATHS = {
  login: '/identity/auth/login',
  refresh: '/identity/auth/refresh',
  logout: '/identity/auth/logout',
  myPrivileges: '/identity/me/privileges',
} as const;

/** URL fragments of the auth calls the interceptor must never try to refresh for. */
export const AUTH_ROUTE_FRAGMENTS: readonly string[] = ['/auth/login', '/auth/refresh', '/auth/logout'];

/** Header carrying a per-request id, forwarded by the gateway to every service (Rider_ApiGateway CorrelationIdFilter). */
export const CORRELATION_ID_HEADER = 'X-Correlation-Id';

/** Role stored when the login response names none. */
export const DEFAULT_ROLE = 'CUSTOMER';

/**
 * Why the user was signed out; carried to the login page as `?reason=` so it can explain.
 * Values are URL codes, not translated text.
 */
export const LOGOUT_REASONS = {
  accessDenied: 'access_denied',
  passwordChange: 'password_change',
  sessionExpired: 'session_expired',
} as const;

export type LogoutReason = (typeof LOGOUT_REASONS)[keyof typeof LOGOUT_REASONS];

/** Query parameter name the login page reads the reason from. */
export const LOGOUT_REASON_PARAM = 'reason';

/** Translation key of the message shown on the login page for each sign-out reason. */
export const LOGOUT_REASON_MESSAGE_KEYS: Readonly<Record<LogoutReason, string>> = {
  access_denied: 'walletApp.login.errors.accessDenied',
  password_change: 'walletApp.login.errors.passwordChangeRequired',
  session_expired: 'walletApp.login.errors.sessionExpired',
};

/** Path of the login screen (absolute, for navigation). */
export const LOGIN_PATH = '/login';

/** Translation key of the generic sign-in failure shown when UAM gives no message. */
export const LOGIN_FAILED_MESSAGE_KEY = 'walletApp.login.errors.loginFailed';

/** Header carrying the bearer token. */
export const AUTHORIZATION_HEADER = 'Authorization';
