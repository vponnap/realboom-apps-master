/** The signed-in member, as kept in localStorage `user_data` (same shape as Rider_Web's User). */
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

/** Answer to "send me a code": how long it lives and when another may be asked for (UAM OtpSentResponse). */
export interface OtpSentResponse {
  expiresInSeconds?: number;
  resendAfterSeconds?: number;
  message?: string;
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

export function isMfaChallenge(result: LoginResult): result is MfaChallengeRequiredResponse {
  return 'mfaRequired' in result && result.mfaRequired === true;
}

/**
 * What verifying a code ended in, for the login screen:
 * - `signedIn`: the session is stored;
 * - `mfaRequired`: resubmit the same code with `totpCode`.
 */
export type LoginOutcome = { kind: 'signedIn'; user: User } | { kind: 'mfaRequired'; mfaType?: string; message?: string };
