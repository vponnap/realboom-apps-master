import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { beforeEach, describe, expect, it } from 'vitest';
import { environment } from '../../../environments/environment';
import { ApiService } from './api.service';

describe('ApiService', () => {
  let api: ApiService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(ApiService);
    http = TestBed.inject(HttpTestingController);
  });

  it('GETs below the matrimony base and drops blank, null and missing query values', () => {
    let body: unknown;
    api.get('/x', { a: 1, b: '', c: null, d: undefined, e: false, f: 'z' }).subscribe((r) => (body = r));
    const req = http.expectOne((r) => r.url === `${environment.matrimonyApiUrl}/x`);
    expect(req.request.method).toBe('GET');
    expect(req.request.params.keys().sort()).toEqual(['a', 'e', 'f']);
    expect(req.request.params.get('e')).toBe('false');
    req.flush({ ok: true });
    expect(body).toEqual({ ok: true });
  });

  it('GETs without params', () => {
    api.get('/plain').subscribe();
    const req = http.expectOne(`${environment.matrimonyApiUrl}/plain`);
    expect(req.request.params.keys()).toEqual([]);
    req.flush({});
  });

  it('sends a call to the NMS or wallet base when asked', () => {
    api.get('/n', undefined, 'nms').subscribe();
    http.expectOne(`${environment.nmsApiUrl}/n`).flush({});
    api.get('/w', undefined, 'wallet').subscribe();
    http.expectOne(`${environment.walletApiUrl}/w`).flush({});
    api.patch('/p', { a: 1 }, 'nms').subscribe();
    const patch = http.expectOne(`${environment.nmsApiUrl}/p`);
    expect(patch.request.method).toBe('PATCH');
    expect(patch.request.body).toEqual({ a: 1 });
    patch.flush({});
  });

  it('PATCH defaults to an empty body on the matrimony base', () => {
    api.patch('/p').subscribe();
    const req = http.expectOne(`${environment.matrimonyApiUrl}/p`);
    expect(req.request.body).toEqual({});
    req.flush({});
  });

  it('POSTs, PUTs and DELETEs with the right verb and body', () => {
    api.post('/a', { x: 1 }).subscribe();
    const post = http.expectOne(`${environment.matrimonyApiUrl}/a`);
    expect(post.request.method).toBe('POST');
    expect(post.request.body).toEqual({ x: 1 });
    post.flush({});

    api.post('/a').subscribe();
    const post2 = http.expectOne(`${environment.matrimonyApiUrl}/a`);
    expect(post2.request.body).toEqual({});
    post2.flush({});

    api.put('/b', { y: 2 }).subscribe();
    const put = http.expectOne(`${environment.matrimonyApiUrl}/b`);
    expect(put.request.method).toBe('PUT');
    expect(put.request.body).toEqual({ y: 2 });
    put.flush({});

    api.put('/b').subscribe();
    const put2 = http.expectOne(`${environment.matrimonyApiUrl}/b`);
    expect(put2.request.body).toEqual({});
    put2.flush({});

    api.delete('/c').subscribe();
    const del = http.expectOne(`${environment.matrimonyApiUrl}/c`);
    expect(del.request.method).toBe('DELETE');
    del.flush({});
  });

  it('fetches a binary resource as a blob', () => {
    let blob: Blob | undefined;
    api.getBlob('/photo').subscribe((b) => (blob = b));
    const req = http.expectOne(`${environment.matrimonyApiUrl}/photo`);
    expect(req.request.responseType).toBe('blob');
    req.flush(new Blob(['abc']));
    expect(blob?.size).toBe(3);
  });
});
