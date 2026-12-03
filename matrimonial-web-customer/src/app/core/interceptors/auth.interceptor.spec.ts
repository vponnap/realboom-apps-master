import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { environment } from '../../../environments/environment';
import { AUTHORIZATION_HEADER, CORRELATION_ID_HEADER } from '../constants/auth.constants';
import { AuthService } from '../services/auth.service';
import { SessionStore } from '../services/session-store.service';
import { authInterceptor } from './auth.interceptor';

describe('authInterceptor', () => {
  const url = `${environment.gatewayUrl}/v1/matrimony/things`;
  let http: HttpClient;
  let ctrl: HttpTestingController;
  let session: { accessToken: string | null; refreshToken: string | null };
  const auth = {
    refreshAccessToken: vi.fn(),
    clearSession: vi.fn(),
    loginUrl: vi.fn(() => '/login?reason=session_expired'),
  };
  const router = { navigateByUrl: vi.fn() };

  beforeEach(() => {
    session = { accessToken: 'tok', refreshToken: 'ref' };
    auth.refreshAccessToken.mockReset();
    auth.clearSession.mockClear();
    router.navigateByUrl.mockClear();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        { provide: SessionStore, useValue: session },
        { provide: AuthService, useValue: auth },
        { provide: Router, useValue: router },
      ],
    });
    http = TestBed.inject(HttpClient);
    ctrl = TestBed.inject(HttpTestingController);
  });

  it('leaves requests to other hosts alone', () => {
    http.get('https://other.example.com/x').subscribe();
    const req = ctrl.expectOne('https://other.example.com/x');
    expect(req.request.headers.has(AUTHORIZATION_HEADER)).toBe(false);
    expect(req.request.headers.has(CORRELATION_ID_HEADER)).toBe(false);
    req.flush({});
  });

  it('adds the bearer token and a correlation id to gateway calls', () => {
    http.get(url).subscribe();
    const req = ctrl.expectOne(url);
    expect(req.request.headers.get(AUTHORIZATION_HEADER)).toBe('Bearer tok');
    expect(req.request.headers.get(CORRELATION_ID_HEADER)).toBeTruthy();
    req.flush({});
  });

  it('sends only a correlation id when signed out', () => {
    session.accessToken = null;
    http.get(url).subscribe();
    const req = ctrl.expectOne(url);
    expect(req.request.headers.has(AUTHORIZATION_HEADER)).toBe(false);
    expect(req.request.headers.has(CORRELATION_ID_HEADER)).toBe(true);
    req.flush({});
  });

  it('keeps an Authorization header the caller set', () => {
    http.get(url, { headers: { Authorization: 'Bearer own' } }).subscribe();
    const req = ctrl.expectOne(url);
    expect(req.request.headers.get(AUTHORIZATION_HEADER)).toBe('Bearer own');
    req.flush({});
  });

  it('refreshes once on a 401 and retries with the new token', () => {
    auth.refreshAccessToken.mockReturnValue(of('new'));
    let body: unknown;
    http.get(url).subscribe((r) => (body = r));
    ctrl.expectOne(url).flush({}, { status: 401, statusText: 'Unauthorized' });
    const retry = ctrl.expectOne(url);
    expect(retry.request.headers.get(AUTHORIZATION_HEADER)).toBe('Bearer new');
    retry.flush({ ok: 1 });
    expect(body).toEqual({ ok: 1 });
    expect(auth.clearSession).not.toHaveBeenCalled();
  });

  it('signs the member out when the refresh fails', () => {
    auth.refreshAccessToken.mockReturnValue(throwError(() => new Error('nope')));
    let error: unknown;
    http.get(url).subscribe({ error: (e) => (error = e) });
    ctrl.expectOne(url).flush({}, { status: 401, statusText: 'Unauthorized' });
    expect((error as Error).message).toBe('nope');
    expect(auth.clearSession).toHaveBeenCalled();
    expect(router.navigateByUrl).toHaveBeenCalledWith('/login?reason=session_expired');
  });

  it('signs the member out at once on a 401 with no refresh token', () => {
    session.refreshToken = null;
    let error: unknown;
    http.get(url).subscribe({ error: (e) => (error = e) });
    ctrl.expectOne(url).flush({}, { status: 401, statusText: 'Unauthorized' });
    expect((error as Error).message).toBe('Session expired');
    expect(auth.refreshAccessToken).not.toHaveBeenCalled();
    expect(auth.clearSession).toHaveBeenCalled();
  });

  it('does not try to refresh for the auth calls themselves', () => {
    let error: { status?: number } | undefined;
    http.post(`${environment.gatewayUrl}/v1/uam/identity/auth/login`, {}).subscribe({ error: (e) => (error = e) });
    ctrl.expectOne(`${environment.gatewayUrl}/v1/uam/identity/auth/login`).flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(error?.status).toBe(401);
    expect(auth.refreshAccessToken).not.toHaveBeenCalled();
  });

  it('passes other errors through untouched', () => {
    let error: { status?: number } | undefined;
    http.get(url).subscribe({ error: (e) => (error = e) });
    ctrl.expectOne(url).flush({}, { status: 500, statusText: 'Server Error' });
    expect(error?.status).toBe(500);
    expect(auth.refreshAccessToken).not.toHaveBeenCalled();
  });

  it('does not refresh a 401 for a request that was sent without a token', () => {
    session.accessToken = null;
    let error: { status?: number } | undefined;
    http.get(url).subscribe({ error: (e) => (error = e) });
    ctrl.expectOne(url).flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(error?.status).toBe(401);
    expect(auth.refreshAccessToken).not.toHaveBeenCalled();
  });
});
