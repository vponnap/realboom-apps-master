import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Router, UrlTree } from '@angular/router';
import { Observable, of, throwError } from 'rxjs';
import { catchError, finalize, map, shareReplay, tap } from 'rxjs/operators';
import { environment } from '../../../environments/environment';
import {
  APPLICATION_CODE_HEADER,
  APPLICATION_CODE_STORAGE_KEY,
  DEFAULT_ROLE,
  LOGIN_PATH,
  LOGOUT_REASON_PARAM,
  LogoutReason,
  MEMBER_USER_TYPE,
  NO_APPLICATION_ACCESS_MESSAGE,
  SignInChannel,
  UAM_PATHS,
} from '../constants/auth.constants';
import {
  AuthFailure,
  LoginOutcome,
  LoginResponse,
  LoginResult,
  OtpSentResponse,
  UamEnvelope,
  User,
  isMfaChallenge,
} from '../models/auth.models';
import { SessionStore } from './session-store.service';

/**
 * Signs matrimony members in and out against Rider_UAM's self-service identity API: a one-time code sent to a phone
 * number or an email address (no password), then an authenticator code when the account has MFA. The session lives in
 * {@link SessionStore}. Every UAM call carries the application code, so UAM refuses an account that has no access to
 * the matrimony application.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly session = inject(SessionStore);

  readonly user$: Observable<User | null> = this.session.user$;

  /** The token refresh in flight, shared by every caller (the refresh token rotates, so two would clash). */
  private refreshInFlight$: Observable<string> | null = null;

  get currentUser(): User | null {
    return this.session.currentUser;
  }

  isAuthenticated(): boolean {
    return this.session.isAuthenticated();
  }

  /** Asks UAM to send a one-time code to the phone number (international form, e.g. +919876543210) or email address. */
  sendOtp(channel: SignInChannel, destination: string): Observable<OtpSentResponse> {
    const body = { requestObject: { [channel]: destination, userType: MEMBER_USER_TYPE } };
    return this.http
      .post<UamEnvelope<OtpSentResponse>>(`${environment.uamApiUrl}${UAM_PATHS.sendOtp(channel)}`, body, this.uamOptions())
      .pipe(map((response) => this.unwrap(response) ?? {}));
  }

  /**
   * Verifies the code. When the account has MFA the first call answers `mfaRequired`; resubmit the same code with
   * `totpCode`. On success the session is stored.
   */
  verifyOtp(channel: SignInChannel, destination: string, otp: string, totpCode?: string): Observable<LoginOutcome> {
    const body = {
      requestObject: {
        [channel]: destination,
        otp,
        userType: MEMBER_USER_TYPE,
        totpCode: totpCode || undefined,
      },
    };
    return this.withApplicationFallback((code) => this.http
      .post<UamEnvelope<LoginResult>>(`${environment.uamApiUrl}${UAM_PATHS.verifyOtp(channel)}`, body, this.uamOptions(code)))
      .pipe(
        map((response) => this.unwrap(response)),
        map((result): LoginOutcome => {
          if (isMfaChallenge(result)) {
            return { kind: 'mfaRequired', mfaType: result.mfaType, message: result.message };
          }
          return { kind: 'signedIn', user: this.applySession(result) };
        }),
      );
  }

  /**
   * The signed-in member sets their own password. UAM checks the current one (on a first sign-in, the temporary password) and
   * clears the "must change" flag, so the member is not sent back to this screen.
   */
  changePassword(oldPassword: string, newPassword: string): Observable<void> {
    const body = { requestObject: { oldPassword, newPassword } };
    return this.http
      .post<UamEnvelope<unknown>>(`${environment.uamApiUrl}${UAM_PATHS.changePassword}`, body, this.uamOptions())
      .pipe(
        tap((response) => {
          if (response.success === false) {
            const message = response.message ?? '';
            const failure: AuthFailure = { error: { detail: message, message } };
            throw failure;
          }
          this.session.markPasswordChanged();
        }),
        map(() => undefined),
      );
  }

  /**
   * Finishes "forgot password": UAM checks the one-time code that {@link sendOtp} emailed and sets the new password in the same
   * call. The code is used up by it; the member then signs in with the new password.
   */
  resetPassword(email: string, otp: string, newPassword: string): Observable<void> {
    const body = { requestObject: { email, otp, newPassword, userType: MEMBER_USER_TYPE } };
    return this.http
      .post<UamEnvelope<unknown>>(`${environment.uamApiUrl}${UAM_PATHS.resetPassword}`, body, this.uamOptions())
      .pipe(
        tap((response) => {
          if (response.success === false) {
            const message = response.message ?? '';
            const failure: AuthFailure = { error: { detail: message, message } };
            throw failure;
          }
        }),
        map(() => undefined),
      );
  }

  /**
   * Signs in with the email and password a member was sent when their registration was approved (UAM's single login
   * endpoint: it resolves the account by email, username or phone). When the account has MFA the first call answers
   * `mfaRequired`; resubmit the same email and password with `totpCode`. On success the session is stored.
   */
  loginWithPassword(email: string, password: string, totpCode?: string): Observable<LoginOutcome> {
    const body = { requestObject: { username: email, password, totpCode: totpCode || undefined } };
    return this.withApplicationFallback((code) => this.http
      .post<UamEnvelope<LoginResult>>(`${environment.uamApiUrl}${UAM_PATHS.login}`, body, this.uamOptions(code)))
      .pipe(
        map((response) => this.unwrap(response)),
        map((result): LoginOutcome => {
          if (isMfaChallenge(result)) {
            return { kind: 'mfaRequired', mfaType: result.mfaType, message: result.message };
          }
          return { kind: 'signedIn', user: this.applySession(result) };
        }),
      );
  }

  /** Rotating refresh token: exchanges the current one for a fresh access + refresh token pair. */
  refresh(): Observable<LoginResponse> {
    const refreshToken = this.session.refreshToken;
    if (!refreshToken) {
      return throwError(() => new Error('No refresh token available'));
    }
    const body = { requestObject: { refreshToken } };
    return this.http
      .post<UamEnvelope<LoginResult>>(`${environment.uamApiUrl}${UAM_PATHS.refresh}`, body, this.uamOptions())
      .pipe(
        map((response) => {
          const result = this.unwrap(response);
          if (isMfaChallenge(result)) {
            throw new Error('Unexpected MFA challenge on token refresh');
          }
          return result;
        }),
        tap((data) => this.applySession(data)),
      );
  }

  /** Refreshes the access token once for every concurrent caller and emits the new token. */
  refreshAccessToken(): Observable<string> {
    if (!this.refreshInFlight$) {
      this.refreshInFlight$ = this.refresh().pipe(
        map((data) => data.accessToken || data.token || ''),
        finalize(() => {
          this.refreshInFlight$ = null;
        }),
        shareReplay({ bufferSize: 1, refCount: false }),
      );
    }
    return this.refreshInFlight$;
  }

  /** Explicit sign-out (the member's "Log out", or the idle timeout): revokes the session at UAM, forgets it locally and opens the login page. */
  logout(reason?: LogoutReason): void {
    this.revoke(this.session.accessToken);
    this.clearSession();
    void this.router.navigateByUrl(this.loginUrl(reason));
  }

  /** Forgets the session locally only (the refresh token was rejected: there is nothing left to revoke). */
  clearSession(): void {
    this.session.clear();
  }

  /** The login page, carrying why the member was signed out when there is a reason. */
  loginUrl(reason?: LogoutReason): UrlTree {
    return this.router.createUrlTree([LOGIN_PATH], reason ? { queryParams: { [LOGOUT_REASON_PARAM]: reason } } : {});
  }

  private applySession(data: LoginResponse): User {
    const token = data.accessToken || data.token;
    if (!token) {
      throw new Error('Sign-in response did not include an access token');
    }
    const user: User = {
      id: data.userId,
      email: data.email ?? data.username ?? undefined,
      name: data.fullName ?? data.username ?? undefined,
      role: data.role ?? data.roles?.[0] ?? DEFAULT_ROLE,
      userType: data.userType ?? undefined,
      mustChangePassword: !!data.forcePasswordChange,
    };
    this.session.save(token, data.refreshToken, user);
    return user;
  }

  /** Revokes every refresh token of the token's owner at UAM; failures are ignored (the session is dropped anyway). */
  private revoke(accessToken: string | null): void {
    const headers = accessToken
      ? new HttpHeaders({ Authorization: `Bearer ${accessToken}`, [APPLICATION_CODE_HEADER]: this.activeApplicationCode })
      : new HttpHeaders({ [APPLICATION_CODE_HEADER]: this.activeApplicationCode });
    this.http.post(`${environment.uamApiUrl}${UAM_PATHS.logout}`, {}, { headers }).subscribe({ error: () => undefined });
  }

  private uamOptions(code: string = this.activeApplicationCode): { headers: HttpHeaders } {
    return { headers: new HttpHeaders({ [APPLICATION_CODE_HEADER]: code }) };
  }

  /** The application code this device signs in with: the one that last worked, else the deployment's preferred one. */
  private get activeApplicationCode(): string {
    const codes = environment.applicationCodes;
    try {
      const remembered = localStorage.getItem(APPLICATION_CODE_STORAGE_KEY);
      if (remembered && codes.includes(remembered)) return remembered;
    } catch {
      /* storage unavailable: use the preferred code */
    }
    return codes[0];
  }

  private rememberApplicationCode(code: string): void {
    try {
      localStorage.setItem(APPLICATION_CODE_STORAGE_KEY, code);
    } catch {
      /* storage unavailable: the code is simply asked for again next time */
    }
  }

  /**
   * Runs a sign-in call with the active application code and, when UAM says the member has no access to it, again with each
   * other code of the deployment (a member onboarded under another listed code). The code that worked is remembered.
   */
  private withApplicationFallback<T>(call: (code: string) => Observable<T>): Observable<T> {
    const active = this.activeApplicationCode;
    const order = [active, ...environment.applicationCodes.filter((code) => code !== active)];
    const attempt = (index: number): Observable<T> =>
      call(order[index]).pipe(
        tap(() => this.rememberApplicationCode(order[index])),
        catchError((error: unknown) =>
          index + 1 < order.length && isNoApplicationAccess(error) ? attempt(index + 1) : throwError(() => error)),
      );
    return attempt(0);
  }

  /** The envelope's payload; a `success: false` answer becomes an {@link AuthFailure} carrying UAM's own message. */
  private unwrap<T>(response: UamEnvelope<T>): T {
    if (response.success === false || response.responseObject === undefined || response.responseObject === null) {
      const message = response.message ?? '';
      const failure: AuthFailure = { error: { detail: message, message } };
      throw failure;
    }
    return response.responseObject;
  }
}

/** True for UAM's refusal because the member holds no access to the application code that was sent. */
function isNoApplicationAccess(error: unknown): boolean {
  const e = error as { status?: number; error?: { message?: string; detail?: string } };
  if (e?.status !== 403) return false;
  const text = `${e.error?.message ?? ''} ${e.error?.detail ?? ''}`.toLowerCase();
  return text.includes(NO_APPLICATION_ACCESS_MESSAGE);
}
