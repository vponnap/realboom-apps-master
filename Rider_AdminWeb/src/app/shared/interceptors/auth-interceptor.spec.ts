import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { vi } from 'vitest';
import { environment } from '../../../environments/environment';
import { authInterceptorFn } from './auth-interceptor';

describe('authInterceptorFn', () => {
  let http: HttpClient;
  let ctrl: HttpTestingController;
  let navigate: ReturnType<typeof vi.fn>;

  beforeEach(() => {
    localStorage.clear();
    navigate = vi.fn();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptorFn])),
        provideHttpClientTesting(),
        { provide: Router, useValue: { navigate } },
      ],
    });
    http = TestBed.inject(HttpClient);
    ctrl = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    ctrl.verify();
    localStorage.clear();
  });

  it('adds the bearer token when one is stored', () => {
    localStorage.setItem('access_token', 'tok');
    http.get('/x').subscribe();
    const req = ctrl.expectOne('/x');
    expect(req.request.headers.get('Authorization')).toBe('Bearer tok');
    req.flush({});
  });

  it('sends the request untouched without a token', () => {
    http.get('/x').subscribe();
    const req = ctrl.expectOne('/x');
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush({});
  });

  it('clears the session and goes to login on a 401 from the admin API', () => {
    localStorage.setItem('access_token', 'tok');
    localStorage.setItem('user_data', '{}');
    let status = 0;
    http.get(`${environment.apiUrl}/things`).subscribe({ error: (e) => (status = e.status) });
    ctrl.expectOne(`${environment.apiUrl}/things`).flush('no', { status: 401, statusText: 'Unauthorized' });
    expect(status).toBe(401);
    expect(localStorage.getItem('access_token')).toBeNull();
    expect(localStorage.getItem('user_data')).toBeNull();
    expect(navigate).toHaveBeenCalledWith(['/auth/login']);
  });

  it('keeps the session on a 401 from the auth routes, from other hosts, or without a token', () => {
    localStorage.setItem('access_token', 'tok');
    http.get(`${environment.apiUrl}/auth/login`).subscribe({ error: () => {} });
    ctrl.expectOne(`${environment.apiUrl}/auth/login`).flush('', { status: 401, statusText: 'x' });
    http.get(`${environment.apiUrl}/auth/refresh`).subscribe({ error: () => {} });
    ctrl.expectOne(`${environment.apiUrl}/auth/refresh`).flush('', { status: 401, statusText: 'x' });
    http.get('https://other.example/api').subscribe({ error: () => {} });
    ctrl.expectOne('https://other.example/api').flush('', { status: 401, statusText: 'x' });
    expect(localStorage.getItem('access_token')).toBe('tok');

    localStorage.removeItem('access_token');
    http.get(`${environment.apiUrl}/things`).subscribe({ error: () => {} });
    ctrl.expectOne(`${environment.apiUrl}/things`).flush('', { status: 401, statusText: 'x' });
    expect(navigate).not.toHaveBeenCalled();
  });

  it('passes other errors through without touching the session', () => {
    localStorage.setItem('access_token', 'tok');
    let status = 0;
    http.get(`${environment.apiUrl}/things`).subscribe({ error: (e) => (status = e.status) });
    ctrl.expectOne(`${environment.apiUrl}/things`).flush('', { status: 500, statusText: 'x' });
    expect(status).toBe(500);
    expect(localStorage.getItem('access_token')).toBe('tok');
  });
});
