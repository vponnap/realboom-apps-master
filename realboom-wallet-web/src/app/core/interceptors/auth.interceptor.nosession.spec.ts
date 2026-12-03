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

describe('authInterceptor without a refresh token', () => {
  let client: HttpClient;
  let http: HttpTestingController;
  let router: Router;

  beforeEach(() => {
    localStorage.clear();
    localStorage.setItem('access_token', 'old');
    localStorage.setItem('user_data', JSON.stringify({ id: 'u1', role: 'AGENT', mustChangePassword: false }));
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [provideHttpClient(withInterceptors([authInterceptor])), provideHttpClientTesting(), provideRouter([])],
    });
    client = TestBed.inject(HttpClient);
    http = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
  });
  afterEach(() => {
    http.verify();
    localStorage.clear();
    TestBed.resetTestingModule();
  });

  it('signs out at once on a 401, without trying to refresh', () => {
    let error: Error | undefined;
    client.get(WALLET_URL).subscribe({ error: (e) => (error = e) });
    http.expectOne(WALLET_URL).flush(null, { status: 401, statusText: 'Unauthorized' });
    http.expectNone(REFRESH_URL);
    expect(error?.message).toBe('Session expired');
    expect(localStorage.getItem('access_token')).toBeNull();
    expect(router.navigateByUrl).toHaveBeenCalled();
  });

  it('passes other errors through untouched and leaves non-gateway calls alone', () => {
    let status = 0;
    client.get(WALLET_URL).subscribe({ error: (e) => (status = e.status) });
    http.expectOne(WALLET_URL).flush(null, { status: 500, statusText: 'Server Error' });
    expect(status).toBe(500);
    client.get('https://elsewhere.example/x').subscribe();
    const req = http.expectOne('https://elsewhere.example/x');
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush({});
  });
});
