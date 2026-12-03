import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { environment } from '../../../environments/environment';
import { ApiService } from './api-service';
import { AuthService } from './auth-service';

describe('ApiService', () => {
  let api: ApiService;
  let http: HttpTestingController;
  const expireSession = vi.fn();

  beforeEach(() => {
    expireSession.mockReset();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { expireSession } },
      ],
    });
    api = TestBed.inject(ApiService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('GETs under the api base url, sending only meaningful params', () => {
    let body: unknown;
    api.get('/ops/x', { a: 1, b: '', c: null, d: undefined, e: 'z' }).subscribe((v) => (body = v));
    const req = http.expectOne((r) => r.url === `${environment.apiUrl}/ops/x`);
    expect(req.request.method).toBe('GET');
    expect(req.request.params.keys().sort()).toEqual(['a', 'e']);
    expect(req.request.params.get('a')).toBe('1');
    req.flush({ ok: true });
    expect(body).toEqual({ ok: true });
  });

  it('GETs without params', () => {
    api.get('/ops/y').subscribe();
    const req = http.expectOne(`${environment.apiUrl}/ops/y`);
    expect(req.request.params.keys()).toEqual([]);
    req.flush({});
  });

  it('POST and PUT send the body, defaulting to an empty object', () => {
    api.post('/p', { a: 1 }).subscribe();
    const post = http.expectOne(`${environment.apiUrl}/p`);
    expect(post.request.method).toBe('POST');
    expect(post.request.body).toEqual({ a: 1 });
    post.flush({});

    api.post('/p').subscribe();
    const post2 = http.expectOne(`${environment.apiUrl}/p`);
    expect(post2.request.body).toEqual({});
    post2.flush({});

    api.put('/q', { b: 2 }).subscribe();
    const put = http.expectOne(`${environment.apiUrl}/q`);
    expect(put.request.method).toBe('PUT');
    expect(put.request.body).toEqual({ b: 2 });
    put.flush({});

    api.put('/q').subscribe();
    const put2 = http.expectOne(`${environment.apiUrl}/q`);
    expect(put2.request.body).toEqual({});
    put2.flush({});
  });

  it('DELETEs', () => {
    api.delete('/d').subscribe();
    const req = http.expectOne(`${environment.apiUrl}/d`);
    expect(req.request.method).toBe('DELETE');
    req.flush({});
  });

  it('ends the session on a 401 and still surfaces the error', () => {
    const onError = vi.fn();
    api.get('/ops/x').subscribe({ error: onError });
    http.expectOne(`${environment.apiUrl}/ops/x`).flush('no', { status: 401, statusText: 'Unauthorized' });
    expect(expireSession).toHaveBeenCalledTimes(1);
    expect(onError).toHaveBeenCalled();
  });

  it('does not end the session on other errors', () => {
    const onError = vi.fn();
    api.get('/ops/x').subscribe({ error: onError });
    http.expectOne(`${environment.apiUrl}/ops/x`).flush('boom', { status: 500, statusText: 'Server' });
    expect(expireSession).not.toHaveBeenCalled();
    expect(onError).toHaveBeenCalled();
  });
});
