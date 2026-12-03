import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { ApiService } from './api-service';

describe('ApiService', () => {
  let api: ApiService;
  let ctrl: HttpTestingController;
  const base = environment.apiUrl;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(ApiService);
    ctrl = TestBed.inject(HttpTestingController);
  });
  afterEach(() => ctrl.verify());

  it('gets with only the non-empty params and unwraps a successful envelope', () => {
    let out: unknown;
    api.get('/things', { a: 1, b: '', c: null, d: undefined, e: 'x' }).subscribe((v) => (out = v));
    const req = ctrl.expectOne((r) => r.url === `${base}/things`);
    expect(req.request.params.keys().sort()).toEqual(['a', 'e']);
    req.flush({ status: true, data: { id: 1 } });
    expect(out).toEqual({ id: 1 });
  });

  it('gets without params and returns a plain body as is (also null)', () => {
    const results: unknown[] = [];
    api.get('/plain').subscribe((v) => results.push(v));
    ctrl.expectOne(`${base}/plain`).flush({ id: 9 });
    api.get('/nul').subscribe((v) => results.push(v));
    ctrl.expectOne(`${base}/nul`).flush(null);
    expect(results).toEqual([{ id: 9 }, null]);
  });

  it('turns a failed envelope into an error with the message and code', () => {
    let err: { error: { detail: string; message: string; errorCode?: string } } | null = null;
    api.get('/bad').subscribe({ error: (e) => (err = e) });
    ctrl.expectOne(`${base}/bad`).flush({ status: false, message: 'nope', errorCode: 'E1' });
    expect(err).toEqual({ error: { detail: 'nope', message: 'nope', errorCode: 'E1' } });
  });

  it('uses a default message when a failed envelope has none', () => {
    let err: { error: { detail: string } } | null = null;
    api.get('/bad').subscribe({ error: (e) => (err = e) });
    ctrl.expectOne(`${base}/bad`).flush({ status: false });
    expect(err!.error.detail).toBe('Request failed');
  });

  it('posts, patches, puts and deletes through the base url and unwraps the result', () => {
    const results: unknown[] = [];
    api.post('/p', { a: 1 }).subscribe((v) => results.push(v));
    const post = ctrl.expectOne(`${base}/p`);
    expect(post.request.method).toBe('POST');
    expect(post.request.body).toEqual({ a: 1 });
    post.flush({ status: true, data: 'p' });

    api.patch('/p', { a: 2 }).subscribe((v) => results.push(v));
    const patch = ctrl.expectOne(`${base}/p`);
    expect(patch.request.method).toBe('PATCH');
    patch.flush({ status: true, data: 'patch' });

    api.put('/p', { a: 3 }).subscribe((v) => results.push(v));
    const put = ctrl.expectOne(`${base}/p`);
    expect(put.request.method).toBe('PUT');
    put.flush({ status: true, data: 'put' });

    api.delete('/p').subscribe((v) => results.push(v));
    const del = ctrl.expectOne(`${base}/p`);
    expect(del.request.method).toBe('DELETE');
    del.flush('gone');

    expect(results).toEqual(['p', 'patch', 'put', 'gone']);
  });

  it('downloads a blob with params', () => {
    let blob: Blob | null = null;
    api.getBlob('/file', { q: 'a' }).subscribe((b) => (blob = b));
    const req = ctrl.expectOne((r) => r.url === `${base}/file`);
    expect(req.request.responseType).toBe('blob');
    expect(req.request.params.get('q')).toBe('a');
    req.flush(new Blob(['x']));
    expect(blob).toBeInstanceOf(Blob);
  });

  it('posts multipart form data and unwraps the envelope', () => {
    const form = new FormData();
    form.append('f', 'v');
    let out: unknown;
    api.postMultipart('/up', form).subscribe((v) => (out = v));
    const req = ctrl.expectOne(`${base}/up`);
    expect(req.request.body).toBe(form);
    req.flush({ status: true, data: { ok: 1 } });
    expect(out).toEqual({ ok: 1 });
  });
});
