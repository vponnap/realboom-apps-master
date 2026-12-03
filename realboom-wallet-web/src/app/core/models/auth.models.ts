/** The signed-in user, as kept in localStorage `user_data` (same shape as Rider_Web's User). */
export interface User {
  id: string;
  role: string;
  userType?: string;
  email?: string;
  name?: string;
  mustChangePassword: boolean;
}

/** Successful sign-in or token refresh (Rider_UAM LoginResponse). */
export interface LoginResponse {
  userId: string;
  token?: string;
  accessToken: string;
  refreshToken?: string;
  username?: string;
  role?: string;
  roles?: string[];
  email?: string;
  fullName?: string;
  userType?: string;
  forcePasswordChange?: boolean;
}

/** Returned instead of a token when the account has an MFA method; resubmit with `totpCode`. */
export interface MfaChallengeRequiredResponse {
  mfaRequired: true;
  mfaType?: string;
  message?: string;
}

export type LoginResult = LoginResponse | MfaChallengeRequiredResponse;

/** What the login form submits. */
export interface LoginCredentials {
  username: string;
  password: string;
  totpCode?: string;
}

/** Rider_UAM CommonResponseObject envelope (only the fields this app reads). */
export interface UamEnvelope<T> {
  success?: boolean;
  message?: string;
  responseObject?: T;
}

/** Error thrown by AuthService when UAM answers with `success: false` (same shape as an HttpErrorResponse body). */
export interface AuthFailure {
  error: { detail: string; message: string };
}

/** The signed-in caller's privileges (Rider_UAM MyPrivilegesResponse). */
export interface MyPrivileges {
  roles: string[];
  permissions: string[];
  privilegeIds: number[];
}

/** 'idle': nothing known yet; 'loading': fetching with nothing cached; 'loaded': a snapshot is available; 'failed': UAM could not say. */
export type PrivilegeStatus = 'idle' | 'loading' | 'loaded' | 'failed';

export function isMfaChallenge(result: LoginResult): result is MfaChallengeRequiredResponse {
  return 'mfaRequired' in result && result.mfaRequired === true;
}

/**
 * What a sign-in attempt ended in, for the login screen:
 * - `signedIn`: the session is stored and the user's privileges have been loaded (check wallet access next);
 * - `mfaRequired`: resubmit the same credentials with `totpCode`;
 * - `passwordChangeRequired`: UAM wants a new password first; that is done in the main RealBoom portal, so the
 *   tokens issued for this attempt have been discarded locally (not revoked at UAM, which would
 *   sign the user out of their other apps too).
 */
export type LoginOutcome =
  | { kind: 'signedIn'; user: User }
  | { kind: 'mfaRequired'; mfaType?: string; message?: string }
  | { kind: 'passwordChangeRequired' };
