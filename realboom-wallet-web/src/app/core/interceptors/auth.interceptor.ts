import { HttpErrorResponse, HttpEvent, HttpHandlerFn, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, throwError } from 'rxjs';
import { catchError, switchMap } from 'rxjs/operators';
import { environment } from '../../../environments/environment';
import {
  AUTHORIZATION_HEADER,
  AUTH_ROUTE_FRAGMENTS,
  CORRELATION_ID_HEADER,
  LOGOUT_REASONS,
} from '../constants/auth.constants';
import { AuthService } from '../services/auth.service';
import { SessionStore } from '../services/session-store.service';

/**
 * Adds the bearer token and a fresh correlation id to every Rider_ApiGateway request (never to other hosts, so
 * the token cannot leak), and on a 401 refreshes the session once (shared by concurrent requests) and retries.
 * When the refresh fails the session is dropped and the user is sent to the login page.
 * A request that already carries an Authorization header (the logout revoke call) keeps it.
 */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  if (!req.url.startsWith(environment.gatewayUrl)) {
    return next(req);
  }
  const session = inject(SessionStore);
  const auth = inject(AuthService);
  const router = inject(Router);
  const token = session.accessToken;

  const outgoing = decorate(req, req.headers.has(AUTHORIZATION_HEADER) ? null : token);
  return next(outgoing).pipe(
    catchError((err: unknown) => {
      const isAuthRoute = AUTH_ROUTE_FRAGMENTS.some((fragment) => req.url.includes(fragment));
      if (err instanceof HttpErrorResponse && err.status === 401 && token && !isAuthRoute) {
        return handleUnauthorized(req, next, auth, router, session);
      }
      return throwError(() => err);
    }),
  );
};

function decorate(req: HttpRequest<unknown>, token: string | null): HttpRequest<unknown> {
  const headers: Record<string, string> = { [CORRELATION_ID_HEADER]: crypto.randomUUID() };
  if (token) {
    headers[AUTHORIZATION_HEADER] = `Bearer ${token}`;
  }
  return req.clone({ setHeaders: headers });
}

function handleUnauthorized(
  req: HttpRequest<unknown>,
  next: HttpHandlerFn,
  auth: AuthService,
  router: Router,
  session: SessionStore,
): Observable<HttpEvent<unknown>> {
  if (!session.refreshToken) {
    forceLogout(auth, router);
    return throwError(() => new Error('Session expired'));
  }
  return auth.refreshAccessToken().pipe(
    catchError((refreshErr: unknown) => {
      forceLogout(auth, router);
      return throwError(() => refreshErr);
    }),
    // Only a failed refresh signs the user out; an error from the retried request reaches the caller as-is.
    switchMap((newToken) => next(decorate(req, newToken))),
  );
}

/** The refresh token was rejected: there is nothing left to revoke, so forget the session and go to login. */
function forceLogout(auth: AuthService, router: Router): void {
  auth.clearSession();
  void router.navigateByUrl(auth.loginUrl(LOGOUT_REASONS.sessionExpired));
}
