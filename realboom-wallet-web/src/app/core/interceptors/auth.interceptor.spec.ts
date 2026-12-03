import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { vi } from 'vitest';
import { environment } from '../../../environments/environment';
import { UAM_PATHS } from '../constants/auth.constants';
import { authInterceptor } from './auth.interceptor';

const WALLET_URL = `${environment.walletApiUrl}/agent/me`;
const REFRESH_URL = `${environment.uamApiUrl}${UAM_PATHS.refresh}`;
const PRIVILEGES_URL = `${environment.uamApiUrl}${UAM_PATHS.myPrivileges}`;

describe('authInterceptor', () => {
  let client: HttpClient;
  let http: HttpTestingController;
  let router: Router;

  beforeEach(() => {
    localStorage.clear();
    localStorage.setItem('access_token', 'old');
    localStorage.setItem('refresh_token', 'rt');
    localStorage.setItem('user_data', JSON.stringify({ id: 'u1', role: 'AGENT', mustChangePassword: false }));
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        provideRouter([]),
      ],
    });
    client = TestBed.inject(HttpClient);
    http = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
  });

  afterEach(() => {
    http.verify();
    localStorage.clear();
  });

  it('adds the bearer token and a correlation id to gateway calls only', () => {
    client.get(WALLET_URL).subscribe();
    client.get('https://elsewhere.example.com/data').subscribe();

    const gateway = http.expectOne(WALLET_URL);
    expect(gateway.request.headers.get('Authorization')).toBe('Bearer old');
    expect(gateway.request.headers.get('X-Correlation-Id')).toMatch(/^[0-9a-f-]{36}$/);
    const other = http.expectOne('https://elsewhere.example.com/data');
    expect(other.request.headers.has('Authorization')).toBe(false);
    expect(other.request.headers.has('X-Correlation-Id')).toBe(false);
    gateway.flush({});
    other.flush({});
  });

  it('uses a fresh correlation id per request', () => {
    client.get(WALLET_URL).subscribe();
    client.get(WALLET_URL).subscribe();
    const [a, b] = http.match(WALLET_URL);
    expect(a.request.headers.get('X-Correlation-Id')).not.toBe(b.request.headers.get('X-Correlation-Id'));
    a.flush({});
    b.flush({});
  });

  it('refreshes once for concurrent 401s and retries each request with the new token', () => {
    const results: unknown[] = [];
    client.get(WALLET_URL).subscribe((r) => results.push(r));
    client.get(`${WALLET_URL}?x=1`).subscribe((r) => results.push(r));

    http.expectOne(WALLET_URL).flush(null, { status: 401, statusText: 'Unauthorized' });
    http.expectOne(`${WALLET_URL}?x=1`).flush(null, { status: 401, statusText: 'Unauthorized' });

    const refresh = http.expectOne(REFRESH_URL);
    expect(refresh.request.body).toEqual({ requestObject: { refreshToken: 'rt' } });
    refresh.flush({ success: true, responseObject: { userId: 'u1', accessToken: 'new', refreshToken: 'rt2', role: 'AGENT' } });
    http.expectOne(PRIVILEGES_URL).flush({ success: true, responseObject: { roles: [], permissions: [], privilegeIds: [] } });

    const retries = http.match((r) => r.url.startsWith(WALLET_URL));
    expect(retries.length).toBe(2);
    for (const retry of retries) {
      expect(retry.request.headers.get('Authorization')).toBe('Bearer new');
      retry.flush({ ok: true });
    }
    expect(results).toEqual([{ ok: true }, { ok: true }]);
    expect(localStorage.getItem('refresh_token')).toBe('rt2');
  });

  it('signs the user out to the login page when the refresh fails', () => {
    let failed = false;
    client.get(WALLET_URL).subscribe({ error: () => (failed = true) });
    http.expectOne(WALLET_URL).flush(null, { status: 401, statusText: 'Unauthorized' });
    http.expectOne(REFRESH_URL).flush(null, { status: 401, statusText: 'Unauthorized' });

    expect(failed).toBe(true);
    expect(localStorage.getItem('access_token')).toBeNull();
    const target = vi.mocked(router.navigateByUrl).mock.calls[0][0];
    expect(router.serializeUrl(target as ReturnType<Router['parseUrl']>)).toBe('/login?reason=session_expired');
  });

  it('never tries to refresh for the login call itself', () => {
    let status = 0;
    client.post(`${environment.uamApiUrl}${UAM_PATHS.login}`, {}).subscribe({ error: (e) => (status = e.status) });
    http.expectOne(`${environment.uamApiUrl}${UAM_PATHS.login}`).flush(null, { status: 401, statusText: 'Unauthorized' });
    http.expectNone(REFRESH_URL);
    expect(status).toBe(401);
  });
});
