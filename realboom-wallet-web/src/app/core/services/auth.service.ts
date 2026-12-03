import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { RouTimezoneService } from 'rou-shared-lib';
import { Router, UrlTree } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { Observable, of, throwError } from 'rxjs';
import { finalize, map, shareReplay, switchMap, tap } from 'rxjs/operators';
import { environment } from '../../../environments/environment';
import {
  DEFAULT_ROLE,
  LOGIN_FAILED_MESSAGE_KEY,
  LOGOUT_REASON_PARAM,
  LogoutReason,
  UAM_PATHS,
} from '../constants/auth.constants';
import {
  AuthFailure,
  LoginCredentials,
  LoginOutcome,
  LoginResponse,
  LoginResult,
  UamEnvelope,
  User,
  isMfaChallenge,
} from '../models/auth.models';
import { loginPath } from '../utils/wallet-host';
import { PrivilegeService } from './privilege.service';
import { SessionStore } from './session-store.service';

/**
 * Signs agents and wallet administrators in and out against Rider_UAM's self-service identity API (ported from
 * Rider_Web AuthService, username/password + MFA only). The session lives in {@link SessionStore}; this service
 * never decides whether the user may use the portal (see WalletAccessService).
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly session = inject(SessionStore);
  private readonly privileges = inject(PrivilegeService);

  readonly user$: Observable<User | null> = this.session.user$;

  /** The token refresh in flight, shared by every caller (the refresh token rotates, so two would clash). */
  private refreshInFlight$: Observable<string> | null = null;

  get currentUser(): User | null {
    return this.session.currentUser;
  }

  isAuthenticated(): boolean {
    return this.session.isAuthenticated();
  }

  /** Called once at app start: uses the privileges saved by the last visit until fresh ones arrive. */
  restoreSession(): void {
    if (this.isAuthenticated()) {
      this.privileges.restore();
    }
  }

  /**
   * Re-reads the signed-in user's privileges from UAM. Called once at app start (not from the constructor: the
   * HTTP interceptor injects this service, so a request cannot start while it is being constructed).
   */
  refreshPrivileges(): void {
    if (this.isAuthenticated()) {
      this.privileges.load().subscribe();
    }
  }

  /** Completes once the privileges are known (fetching them if needed); route guards wait on this. */
  ensurePrivileges(): Observable<void> {
    return this.privileges.ensureLoaded();
  }

  /**
   * Username/password sign-in. When the account has MFA the first call answers `mfaRequired`; resubmit with
   * `totpCode`. On success the session is stored and the privileges are loaded before `signedIn` is emitted.
   * Errors with an {@link AuthFailure} (or the HttpErrorResponse) when UAM refuses.
   */
  login(credentials: LoginCredentials): Observable<LoginOutcome> {
    const body = {
      requestObject: {
        username: credentials.username,
        password: credentials.password,
        totpCode: credentials.totpCode || undefined,
      },
    };
    return this.http.post<UamEnvelope<LoginResult>>(`${environment.uamApiUrl}${UAM_PATHS.login}`, body).pipe(
      map((response) => this.unwrap(response)),
      switchMap((result): Observable<LoginOutcome> => {
        if (isMfaChallenge(result)) {
          return of({ kind: 'mfaRequired', mfaType: result.mfaType, message: result.message });
        }
        if (result.forcePasswordChange) {
          // The password must be changed in the main RealBoom portal: the tokens issued for this attempt are never
          // stored. They are not revoked at UAM either (logout revokes every refresh token of the user, which would
          // also sign them out of the mobile app); the short-lived access token is simply dropped.
          this.clearSession();
          return of({ kind: 'passwordChangeRequired' });
        }
        const user = this.applySession(result);
        return this.privileges.load().pipe(map((): LoginOutcome => ({ kind: 'signedIn', user })));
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
    return this.http.post<UamEnvelope<LoginResult>>(`${environment.uamApiUrl}${UAM_PATHS.refresh}`, body).pipe(
      map((response) => {
        const result = this.unwrap(response);
        if (isMfaChallenge(result)) {
          throw new Error('Unexpected MFA challenge on token refresh');
        }
        return result;
      }),
      tap((data) => {
        this.applySession(data);
        // A refreshed session may carry changed grants: re-read what this user may open.
        this.privileges.load().subscribe();
      }),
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

  /**
   * Explicit sign-out (the user's "Log out", or the idle timeout): revokes the session at UAM, forgets it locally and
   * opens the login page (with an optional reason).
   */
  logout(reason?: LogoutReason): void {
    this.endSession();
    void this.router.navigateByUrl(this.loginUrl(reason));
  }

  /**
   * Revokes the session at UAM (best effort) and forgets it locally, without navigating. UAM logout revokes every
   * refresh token of the user (their mobile app sessions too), so only use this for an explicit sign-out; when this
   * portal merely refuses the user (no wallet access, password change required) use {@link clearSession}.
   */
  endSession(): void {
    this.revoke(this.session.accessToken);
    this.clearSession();
  }

  /**
   * Forgets the session locally only, without telling UAM: used when the refresh token was rejected (nothing to
   * revoke) and when this portal refuses a signed-in user, so their other RealBoom sessions stay signed in.
   */
  clearSession(): void {
    this.session.clear();
    this.privileges.clear();
    this.rouTimezone.reset();
  }

  /** The login page, carrying why the user was signed out when there is a reason. */
  loginUrl(reason?: LogoutReason): UrlTree {
    return this.router.createUrlTree([loginPath()], reason ? { queryParams: { [LOGOUT_REASON_PARAM]: reason } } : {});
  }

  private applySession(data: LoginResponse): User {
    const token = data.accessToken || data.token;
    if (!token) {
      throw new Error('Login response did not include an access token');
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
    const options = accessToken ? { headers: new HttpHeaders({ Authorization: `Bearer ${accessToken}` }) } : {};
    this.http.post(`${environment.uamApiUrl}${UAM_PATHS.logout}`, {}, options).subscribe({ error: () => undefined });
  }

  private unwrap(response: UamEnvelope<LoginResult>): LoginResult {
    if (!response.success || !response.responseObject) {
      const message = response.message || this.translate.instant(LOGIN_FAILED_MESSAGE_KEY);
      const failure: AuthFailure = { error: { detail: message, message } };
      throw failure;
    }
    return response.responseObject;
  }
}
