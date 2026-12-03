import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { ROU_PRIVILEGES_STORAGE_KEY } from 'rou-shared-lib';
import { vi } from 'vitest';
import { environment } from '../../../environments/environment';
import { UAM_PATHS } from '../constants/auth.constants';
import { authInterceptor } from '../interceptors/auth.interceptor';
import { LoginOutcome } from '../models/auth.models';
import { AuthService } from './auth.service';
import { PrivilegeService } from './privilege.service';

const LOGIN_URL = `${environment.uamApiUrl}${UAM_PATHS.login}`;
const LOGOUT_URL = `${environment.uamApiUrl}${UAM_PATHS.logout}`;
const PRIVILEGES_URL = `${environment.uamApiUrl}${UAM_PATHS.myPrivileges}`;

describe('AuthService', () => {
  let service: AuthService;
  let http: HttpTestingController;
  let router: Router;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        provideRouter([]),
      ],
    });
    service = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
  });

  afterEach(() => {
    http.verify();
    localStorage.clear();
  });

  function login(totpCode?: string): LoginOutcome[] {
    const outcomes: LoginOutcome[] = [];
    service.login({ username: 'agent1', password: 'secret', totpCode }).subscribe((o) => outcomes.push(o));
    return outcomes;
  }

  it('signs in, stores the session, loads privileges, then reports signedIn', () => {
    const outcomes = login();
    const req = http.expectOne(LOGIN_URL);
    expect(req.request.body).toEqual({ requestObject: { username: 'agent1', password: 'secret', totpCode: undefined } });
    expect(req.request.headers.has('X-Application-Code')).toBe(false);
    req.flush({
      success: true,
      responseObject: { userId: 'u1', accessToken: 'at', refreshToken: 'rt', username: 'agent1', role: 'AGENT' },
    });

    expect(localStorage.getItem('access_token')).toBe('at');
    expect(localStorage.getItem('refresh_token')).toBe('rt');
    expect(JSON.parse(localStorage.getItem('user_data')!)).toMatchObject({ id: 'u1', role: 'AGENT', mustChangePassword: false });
    expect(outcomes).toEqual([]); // waits for the privileges

    http.expectOne(PRIVILEGES_URL).flush({
      success: true,
      responseObject: { roles: ['AGENT'], permissions: ['WALLET_AGENT_SELF_READ'], privilegeIds: [1] },
    });
    expect(outcomes).toEqual([{ kind: 'signedIn', user: expect.objectContaining({ id: 'u1' }) }]);
    expect(service.isAuthenticated()).toBe(true);
    expect(TestBed.inject(PrivilegeService).isLoaded).toBe(true);
  });

  it('reports an MFA challenge without storing anything, and sends the code on the second attempt', () => {
    const first = login();
    http.expectOne(LOGIN_URL).flush({ success: true, responseObject: { mfaRequired: true, mfaType: 'TOTP' } });
    expect(first).toEqual([{ kind: 'mfaRequired', mfaType: 'TOTP', message: undefined }]);
    expect(localStorage.getItem('access_token')).toBeNull();

    let failure: unknown;
    service.login({ username: 'agent1', password: 'secret', totpCode: '123456' }).subscribe({ error: (e) => (failure = e) });
    const req = http.expectOne(LOGIN_URL);
    expect(req.request.body.requestObject.totpCode).toBe('123456');
    req.flush({ success: false, message: 'Invalid code' });
    expect(failure).toEqual({ error: { detail: 'Invalid code', message: 'Invalid code' } });
  });

  it('does not keep the session when a password change is required, and does not call UAM logout', () => {
    const outcomes = login();
    http.expectOne(LOGIN_URL).flush({
      success: true,
      responseObject: { userId: 'u1', accessToken: 'issued', refreshToken: 'rt', forcePasswordChange: true },
    });
    http.expectNone(LOGOUT_URL);
    expect(outcomes).toEqual([{ kind: 'passwordChangeRequired' }]);
    expect(localStorage.getItem('access_token')).toBeNull();
    expect(service.isAuthenticated()).toBe(false);
  });

  it('errors with the UAM message when sign-in is refused', () => {
    let failure: unknown;
    service.login({ username: 'x', password: 'y' }).subscribe({ error: (e) => (failure = e) });
    http.expectOne(LOGIN_URL).flush({ success: false, message: 'Bad credentials' });
    expect(failure).toEqual({ error: { detail: 'Bad credentials', message: 'Bad credentials' } });
  });

  it('clearSession forgets the session locally without calling UAM logout', () => {
    login();
    http.expectOne(LOGIN_URL).flush({ success: true, responseObject: { userId: 'u1', accessToken: 'at', refreshToken: 'rt' } });
    http.expectOne(PRIVILEGES_URL).flush({ success: true, responseObject: { roles: [], permissions: ['A'], privilegeIds: [] } });

    service.clearSession();
    http.expectNone(LOGOUT_URL);
    expect(localStorage.getItem('access_token')).toBeNull();
    expect(localStorage.getItem(ROU_PRIVILEGES_STORAGE_KEY)).toBeNull();
    expect(service.isAuthenticated()).toBe(false);
  });

  it('logout revokes at UAM, clears the session and privileges, and opens the login page with the reason', () => {
    login();
    http.expectOne(LOGIN_URL).flush({ success: true, responseObject: { userId: 'u1', accessToken: 'at', refreshToken: 'rt' } });
    http.expectOne(PRIVILEGES_URL).flush({ success: true, responseObject: { roles: [], permissions: ['A'], privilegeIds: [] } });

    service.logout('session_expired');
    const req = http.expectOne(LOGOUT_URL);
    expect(req.request.headers.get('Authorization')).toBe('Bearer at');
    req.flush({ success: true });

    expect(localStorage.getItem('access_token')).toBeNull();
    expect(localStorage.getItem('refresh_token')).toBeNull();
    expect(localStorage.getItem('user_data')).toBeNull();
    expect(localStorage.getItem(ROU_PRIVILEGES_STORAGE_KEY)).toBeNull();
    expect(service.currentUser).toBeNull();
    const target = vi.mocked(router.navigateByUrl).mock.calls[0][0];
    expect(router.serializeUrl(target as ReturnType<Router['parseUrl']>)).toBe('/login?reason=session_expired');
  });
});
