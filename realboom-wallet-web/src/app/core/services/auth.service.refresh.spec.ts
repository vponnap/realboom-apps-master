import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { ROU_PRIVILEGES_STORAGE_KEY } from 'rou-shared-lib';
import { vi } from 'vitest';
import { environment } from '../../../environments/environment';
import { LOGOUT_REASONS, UAM_PATHS } from '../constants/auth.constants';
import { authInterceptor } from '../interceptors/auth.interceptor';
import { AuthService } from './auth.service';

const REFRESH_URL = `${environment.uamApiUrl}${UAM_PATHS.refresh}`;
const LOGIN_URL = `${environment.uamApiUrl}${UAM_PATHS.login}`;
const PRIVILEGES_URL = `${environment.uamApiUrl}${UAM_PATHS.myPrivileges}`;
const LOGOUT_URL = `${environment.uamApiUrl}${UAM_PATHS.logout}`;

describe('AuthService session handling', () => {
  let service: AuthService;
  let http: HttpTestingController;

  function setUp(signedIn: boolean, withRefreshToken = true): void {
    localStorage.clear();
    if (signedIn) {
      localStorage.setItem('access_token', 'at');
      if (withRefreshToken) localStorage.setItem('refresh_token', 'rt');
      localStorage.setItem('user_data', JSON.stringify({ id: 'u1', role: 'AGENT' }));
    }
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [provideHttpClient(withInterceptors([authInterceptor])), provideHttpClientTesting(), provideRouter([])],
    });
    service = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
    vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
  }

  afterEach(() => {
    http.verify();
    localStorage.clear();
    TestBed.resetTestingModule();
  });

  it('restores the saved privileges of a signed-in user only', () => {
    setUp(true);
    localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: ['X'] }));
    service.restoreSession();
    expect(service.currentUser?.id).toBe('u1');
    expect(service.isAuthenticated()).toBe(true);
    TestBed.resetTestingModule();
    setUp(false);
    service.restoreSession();
    expect(service.isAuthenticated()).toBe(false);
  });

  it('refreshes the privileges only for a signed-in user', () => {
    setUp(false);
    service.refreshPrivileges();
    http.expectNone(PRIVILEGES_URL);
    TestBed.resetTestingModule();
    setUp(true);
    service.refreshPrivileges();
    http.expectOne(PRIVILEGES_URL).flush({ success: true, responseObject: { permissions: [] } });
  });

  it('ensures the privileges are known before a guard decides', () => {
    setUp(true);
    let done = false;
    service.ensurePrivileges().subscribe(() => (done = true));
    http.expectOne(PRIVILEGES_URL).flush({ success: true, responseObject: { permissions: [] } });
    expect(done).toBe(true);
  });

  it('rotates the tokens on refresh and reloads the privileges', () => {
    setUp(true);
    let token = '';
    service.refreshAccessToken().subscribe((t) => (token = t));
    const req = http.expectOne(REFRESH_URL);
    expect(req.request.body).toEqual({ requestObject: { refreshToken: 'rt' } });
    req.flush({ success: true, responseObject: { userId: 'u1', accessToken: 'new-at', refreshToken: 'new-rt', role: 'AGENT' } });
    http.expectOne(PRIVILEGES_URL).flush({ success: true, responseObject: { permissions: [] } });
    expect(token).toBe('new-at');
    expect(localStorage.getItem('access_token')).toBe('new-at');
    expect(localStorage.getItem('refresh_token')).toBe('new-rt');
  });

  it('shares one refresh between concurrent callers and allows another afterwards', () => {
    setUp(true);
    const tokens: string[] = [];
    service.refreshAccessToken().subscribe((t) => tokens.push(t));
    service.refreshAccessToken().subscribe((t) => tokens.push(t));
    http.expectOne(REFRESH_URL).flush({ success: true, responseObject: { userId: 'u1', accessToken: 'a2', refreshToken: 'r2' } });
    http.expectOne(PRIVILEGES_URL).flush({ success: true, responseObject: { permissions: [] } });
    expect(tokens).toEqual(['a2', 'a2']);
    service.refreshAccessToken().subscribe();
    http.expectOne(REFRESH_URL).flush({ success: true, responseObject: { userId: 'u1', token: 'legacy', refreshToken: 'r3' } });
    http.expectOne(PRIVILEGES_URL).flush({ success: true, responseObject: { permissions: [] } });
  });

  it('fails to refresh without a refresh token', () => {
    setUp(true, false);
    let error: unknown;
    service.refresh().subscribe({ error: (e) => (error = e) });
    expect(error).toBeInstanceOf(Error);
    http.expectNone(REFRESH_URL);
  });

  it('refuses an MFA challenge or an empty answer on refresh', () => {
    setUp(true);
    const errors: unknown[] = [];
    service.refresh().subscribe({ error: (e) => errors.push(e) });
    http.expectOne(REFRESH_URL).flush({ success: true, responseObject: { mfaRequired: true, mfaType: 'TOTP', message: 'code' } });
    service.refresh().subscribe({ error: (e) => errors.push(e) });
    http.expectOne(REFRESH_URL).flush({ success: false, message: 'revoked' });
    expect(errors).toHaveLength(2);
    expect((errors[1] as { error: { message: string } }).error.message).toBe('revoked');
  });

  it('uses the fallback sign-in message when UAM sends none', () => {
    setUp(false);
    let error: { error: { message: string } } | undefined;
    service.login({ username: 'a', password: 'b' }).subscribe({ error: (e) => (error = e) });
    http.expectOne(LOGIN_URL).flush({ success: false });
    expect(error?.error.message).toBeTruthy();
  });

  it('rejects a sign-in answer that has no access token', () => {
    setUp(false);
    let error: unknown;
    service.login({ username: 'a', password: 'b' }).subscribe({ error: (e) => (error = e) });
    http.expectOne(LOGIN_URL).flush({ success: true, responseObject: { userId: 'u1' } });
    expect((error as Error).message).toContain('access token');
  });

  it('derives the display user from the answer: email, name and role fall back in order', () => {
    setUp(false);
    service.login({ username: 'a', password: 'b' }).subscribe();
    http.expectOne(LOGIN_URL).flush({ success: true, responseObject: { userId: 'u9', token: 't', roles: ['ADMIN'], username: 'zed', userType: 'STAFF' } });
    http.expectOne(PRIVILEGES_URL).flush({ success: true, responseObject: { permissions: [] } });
    expect(service.currentUser).toMatchObject({ id: 'u9', email: 'zed', name: 'zed', role: 'ADMIN', userType: 'STAFF', mustChangePassword: false });
  });

  it('sends the bearer token when revoking and still signs out if revocation fails', () => {
    setUp(true);
    service.endSession();
    const req = http.expectOne(LOGOUT_URL);
    expect(req.request.headers.get('Authorization')).toBe('Bearer at');
    req.flush('boom', { status: 500, statusText: 'x' });
    expect(service.isAuthenticated()).toBe(false);
  });

  it('builds the login url with or without a reason', () => {
    setUp(false);
    expect(TestBed.inject(Router).serializeUrl(service.loginUrl())).toBe('/login');
    expect(TestBed.inject(Router).serializeUrl(service.loginUrl(LOGOUT_REASONS.sessionExpired))).toContain('reason=');
  });
});
