import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { beforeEach, describe, expect, it } from 'vitest';

import { environment } from '../../../environments/environment';
import { AuthService } from '../services/auth-service';
import { authInterceptorFn } from './auth-interceptor';

describe('authInterceptorFn', () => {
  let http: HttpClient;
  let ctrl: HttpTestingController;
  let token: string | null;

  beforeEach(() => {
    token = 'tok';
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptorFn])),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { getToken: () => token } },
      ],
    });
    http = TestBed.inject(HttpClient);
    ctrl = TestBed.inject(HttpTestingController);
  });

  it('adds the bearer token to matrimony api calls', () => {
    http.get(`${environment.apiUrl}/a`).subscribe();
    const req = ctrl.expectOne(`${environment.apiUrl}/a`);
    expect(req.request.headers.get('Authorization')).toBe('Bearer tok');
    req.flush({});
  });

  it('adds the bearer token to UAM calls', () => {
    http.get(`${environment.uamApiUrl}/a`).subscribe();
    const req = ctrl.expectOne(`${environment.uamApiUrl}/a`);
    expect(req.request.headers.get('Authorization')).toBe('Bearer tok');
    req.flush({});
  });

  it('never adds it to another origin', () => {
    http.get('https://elsewhere.example/a').subscribe();
    const req = ctrl.expectOne('https://elsewhere.example/a');
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush({});
  });

  it('keeps an Authorization header the request already carries', () => {
    http.get(`${environment.apiUrl}/a`, { headers: { Authorization: 'Bearer own' } }).subscribe();
    const req = ctrl.expectOne(`${environment.apiUrl}/a`);
    expect(req.request.headers.get('Authorization')).toBe('Bearer own');
    req.flush({});
  });

  it('sends the request unchanged when nobody is signed in', () => {
    token = null;
    http.get(`${environment.apiUrl}/a`).subscribe();
    const req = ctrl.expectOne(`${environment.apiUrl}/a`);
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush({});
  });
});
