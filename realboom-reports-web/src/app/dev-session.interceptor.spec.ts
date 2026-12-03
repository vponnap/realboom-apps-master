import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { environment } from '../environments/environment';
import { devSessionInterceptor } from './dev-session.interceptor';

describe('devSessionInterceptor', () => {
  let http: HttpClient;
  let controller: HttpTestingController;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({ providers: [provideHttpClient(withInterceptors([devSessionInterceptor])), provideHttpClientTesting()] });
    http = TestBed.inject(HttpClient);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
    localStorage.clear();
  });

  it('adds the pasted access token to calls to the gateway', () => {
    localStorage.setItem('access_token', 'abc');
    http.get(`${environment.gatewayUrl}/v1/reports/x`).subscribe();
    expect(controller.expectOne(`${environment.gatewayUrl}/v1/reports/x`).request.headers.get('Authorization')).toBe('Bearer abc');
  });

  it('sends the call as it is when there is no token', () => {
    http.get(`${environment.gatewayUrl}/y`).subscribe();
    expect(controller.expectOne(`${environment.gatewayUrl}/y`).request.headers.has('Authorization')).toBe(false);
  });

  it('leaves calls to other hosts alone, token or not', () => {
    localStorage.setItem('access_token', 'abc');
    http.get('https://example.org/z').subscribe();
    expect(controller.expectOne('https://example.org/z').request.headers.has('Authorization')).toBe(false);
  });

  it('keeps an Authorization header the caller already set', () => {
    localStorage.setItem('access_token', 'abc');
    http.get(`${environment.gatewayUrl}/w`, { headers: { Authorization: 'Bearer own' } }).subscribe();
    expect(controller.expectOne(`${environment.gatewayUrl}/w`).request.headers.get('Authorization')).toBe('Bearer own');
  });
});
