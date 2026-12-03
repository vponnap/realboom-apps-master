import { environment } from '../../../environments/environment';

/** localStorage keys of the session (same names as Rider_Web and the other web apps). */
export const ACCESS_TOKEN_STORAGE_KEY = 'access_token';
export const REFRESH_TOKEN_STORAGE_KEY = 'refresh_token';
export const USER_DATA_STORAGE_KEY = 'user_data';

/** Rider_UAM self-service identity endpoints, relative to environment.uamApiUrl. */
export const UAM_PATHS = {
  /** `{channel}` is `phone` or `email`. */
  sendOtp: (channel: string) => `/identity/auth/${channel}/send-otp`,
  verifyOtp: (channel: string) => `/identity/auth/${channel}/verify-otp`,
  login: '/identity/auth/login',
  /** Verifies the emailed one-time code and sets the new password in one step (forgot password). */
  resetPassword: '/identity/auth/reset-password',
  /** A signed-in member changes their own password (the first-sign-in change after a temporary password too). */
  changePassword: '/identity/account/change-password',
  refresh: '/identity/auth/refresh',
  logout: '/identity/auth/logout',
} as const;

/** URL fragments of the auth calls the interceptor must never try to refresh for. */
export const AUTH_ROUTE_FRAGMENTS: readonly string[] = ['/auth/', '/identity/auth'];

/** Header carrying a per-request id, forwarded by the gateway to every service (Rider_ApiGateway CorrelationIdFilter). */
export const CORRELATION_ID_HEADER = 'X-Correlation-Id';

/** Header carrying the bearer token. */
export const AUTHORIZATION_HEADER = 'Authorization';

/** Makes UAM refuse a sign-in by someone with no access to the matrimony application. */
export const APPLICATION_CODE_HEADER = 'X-Application-Code';
/** The preferred application code of this deployment (the first of its list). */
export const APPLICATION_CODE = environment.applicationCodes[0];

/** localStorage key of the application code that last signed this device in (one of the deployment's codes). */
export const APPLICATION_CODE_STORAGE_KEY = 'application_code';

/** The words UAM's refusal contains when the member holds no access to the code that was sent. */
export const NO_APPLICATION_ACCESS_MESSAGE = 'access to this application';

/** UAM user type of a matrimony member. */
export const MEMBER_USER_TYPE = 'CUSTOMER';

/** Role stored when the sign-in response names none. */
export const DEFAULT_ROLE = 'CUSTOMER';

/** How a one-time code is delivered and verified. */
export type SignInChannel = 'phone' | 'email';

/** The ways to sign in: a one-time code to a phone or an email, or the email and password sent after approval. */
export type LoginMode = SignInChannel | 'password';

/** Digits of the one-time code and of an authenticator (TOTP) code. */
export const OTP_CODE_LENGTH = 6;
export const OTP_CODE_PATTERN = /^[0-9]{6}$/;

/** The shortest new password UAM accepts when a forgotten password is reset. */
export const MIN_PASSWORD_LENGTH = 8;

/**
 * Why the user was signed out; carried to the login page as `?reason=` so it can explain.
 * Values are URL codes, not translated text.
 */
export const LOGOUT_REASONS = {
  sessionExpired: 'session_expired',
  idle: 'idle',
} as const;

export type LogoutReason = (typeof LOGOUT_REASONS)[keyof typeof LOGOUT_REASONS];

/** Query parameter name the login page reads the reason from. */
export const LOGOUT_REASON_PARAM = 'reason';

/** Translation key of the message shown on the login page for each sign-out reason. */
export const LOGOUT_REASON_MESSAGE_KEYS: Readonly<Record<LogoutReason, string>> = {
  session_expired: 'customerApp.login.errors.sessionExpired',
  idle: 'customerApp.login.errors.idle',
};

/** Path of the login screen (absolute, for navigation). */
export const LOGIN_PATH = '/login';

/** Where a signed-in member lands. */
export const HOME_PATH = '/home';
/** The member's own profile page. */
export const PROFILE_PATH = '/profile';

/** Where a member who signed in with a temporary password must choose their own password before anything else. */
export const CHANGE_PASSWORD_PATH = '/change-password';

/** Translation key of the generic sign-in failure shown when UAM gives no message. */
export const LOGIN_FAILED_MESSAGE_KEY = 'customerApp.login.errors.loginFailed';
