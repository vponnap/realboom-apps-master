import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { EnvelopeHttpService } from './envelope-http.service';
import { UnwrappedError } from '../models/api-envelopes.models';

describe('EnvelopeHttpService', () => {
  let service: EnvelopeHttpService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(EnvelopeHttpService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function failure(obs: ReturnType<EnvelopeHttpService['get']>): Promise<UnwrappedError> {
    return new Promise((resolve, reject) => {
      obs.subscribe({ next: () => reject(new Error('expected an error')), error: (e: UnwrappedError) => resolve(e) });
    });
  }

  it('GET unwraps responseObject and drops blank params', async () => {
    const result = new Promise((resolve) => service.get('train', '/t/x', { a: 1, b: '', c: undefined }).subscribe(resolve));
    const req = http.expectOne((r) => r.url === '/t/x');
    expect(req.request.params.keys().sort()).toEqual(['a']);
    req.flush({ success: true, message: 'Success', responseObject: { id: 1 } });
    expect(await result).toEqual({ id: 1 });
  });

  it('surfaces success:false answered with HTTP 200 as an error (never undefined data)', async () => {
    const pending = failure(service.get('train', '/t/x'));
    http.expectOne('/t/x').flush({ success: false, message: 'Already refunded', errorCode: 'ALREADY' });
    expect(await pending).toMatchObject({ message: 'Already refunded', errorCode: 'ALREADY', status: 200 });
  });

  it('maps an HTTP 400 validation envelope to field errors', async () => {
    const pending = failure(service.post('config', '/c/x', { name: '' }));
    http.expectOne('/c/x').flush(
      { success: false, message: 'Validation failed', errorCode: 'VALIDATION_ERROR', responseObject: [{ field: 'name', message: 'must not be blank' }] },
      { status: 400, statusText: 'Bad Request' },
    );
    const err = await pending;
    expect(err.status).toBe(400);
    expect(err.errorCode).toBe('VALIDATION_ERROR');
    expect(err.fieldErrors).toEqual([{ field: 'name', message: 'must not be blank' }]);
  });

  it('maps a network failure to status 0 and a 502 with a plain body', async () => {
    const network = failure(service.get('train', '/n'));
    http.expectOne('/n').error(new ProgressEvent('error'));
    expect((await network).status).toBe(0);

    const gateway = failure(service.get('workflow', '/g'));
    http.expectOne('/g').flush('Bad gateway', { status: 502, statusText: 'Bad Gateway' });
    expect(await gateway).toMatchObject({ status: 502, message: 'Bad gateway' });
  });

  it('wraps train and config writes as { requestObject } and leaves workflow bodies plain', async () => {
    const train = new Promise((r) => service.post('train', '/t', { amount: 5 }).subscribe(r));
    const t = http.expectOne('/t');
    expect(t.request.body).toEqual({ requestObject: { amount: 5 } });
    t.flush({ success: true, responseObject: 'ok' });
    expect(await train).toBe('ok');

    const workflow = new Promise((r) => service.post('workflow', '/w', { comment: 'x' }).subscribe(r));
    const w = http.expectOne('/w');
    expect(w.request.body).toEqual({ comment: 'x' });
    w.flush({ status: true, object: { id: '1' } });
    expect(await workflow).toEqual({ id: '1' });

    const put = new Promise((r) => service.put('config', '/c', { v: 1 }, { wrap: false }).subscribe(r));
    const p = http.expectOne('/c');
    expect(p.request.method).toBe('PUT');
    expect(p.request.body).toEqual({ v: 1 });
    p.flush({ success: true, responseObject: null });
    await put;
  });

  it('sends no body for an action without one (no empty requestObject)', async () => {
    const done = new Promise((r) => service.post('train', '/t/sync').subscribe(r));
    const req = http.expectOne('/t/sync');
    expect(req.request.body).toBeNull();
    req.flush({ success: true });
    await done;
  });

  it('DELETE opens the envelope', async () => {
    const done = new Promise((r) => service.delete('config', '/c/1', { force: true }).subscribe(r));
    const req = http.expectOne((r) => r.url === '/c/1');
    expect(req.request.method).toBe('DELETE');
    expect(req.request.params.get('force')).toBe('true');
    req.flush({ success: true });
    await done;
  });

  it('getPage sends one-based page/pageSize to train and zero-based page/size to workflow', async () => {
    const train = new Promise((r) => service.getPage('train', '/t/list', 3, 20, { status: 'All' }).subscribe(r));
    const t = http.expectOne((r) => r.url === '/t/list');
    expect(t.request.params.get('page')).toBe('3');
    expect(t.request.params.get('pageSize')).toBe('20');
    expect(t.request.params.get('status')).toBe('All');
    t.flush({ success: true, responseObject: { items: ['a'], total: 41, page: 3, pageSize: 20 } });
    expect(await train).toMatchObject({ items: ['a'], total: 41, page: 3, totalPages: 3 });

    const wf = new Promise((r) => service.getPage('workflow', '/w/list', 1, 10, { mine: true }).subscribe(r));
    const w = http.expectOne((r) => r.url === '/w/list');
    expect(w.request.params.get('page')).toBe('0');
    expect(w.request.params.get('size')).toBe('10');
    expect(w.request.params.has('pageSize')).toBe(false);
    w.flush({ status: true, object: { items: [], page: 0, size: 10, total: 0 } }, { headers: { 'X-Total-Count': '0' } });
    expect(await wf).toMatchObject({ items: [], total: 0, page: 1 });
  });

  it('getPage reads the Spring PageResult shape', async () => {
    const done = new Promise((r) => service.getPage('config', '/c/list', 2, 10).subscribe(r));
    http.expectOne((r) => r.url === '/c/list').flush({ success: true, responseObject: { content: ['x'], totalElements: 11, totalPages: 2, size: 10, number: 1 } });
    expect(await done).toMatchObject({ items: ['x'], total: 11, page: 2, totalPages: 2 });
  });

  it('getBlob returns the file and the Content-Disposition filename (no envelope)', async () => {
    const done = new Promise<{ blob: Blob; filename: string | null }>((r) => service.getBlob('/t/export', { status: 'All' }).subscribe(r));
    const req = http.expectOne((r) => r.url === '/t/export');
    expect(req.request.responseType).toBe('blob');
    req.flush(new Blob(['a,b\n1,2']), { headers: { 'Content-Disposition': 'attachment; filename="bookings-2026-10-06.csv"' } });
    const result = await done;
    expect(result.filename).toBe('bookings-2026-10-06.csv');
    expect(result.blob.size).toBeGreaterThan(0);
  });

  it('getBlob parses a JSON error that arrives as a Blob into an UnwrappedError', async () => {
    const pending = new Promise<UnwrappedError>((resolve, reject) =>
      service.getBlob('/t/export').subscribe({ next: () => reject(new Error('expected error')), error: resolve }),
    );
    const body = new Blob([JSON.stringify({ success: false, message: 'Too many rows', errorCode: 'EXPORT_LIMIT' })], { type: 'application/json' });
    http.expectOne('/t/export').flush(body, { status: 400, statusText: 'Bad Request' });
    expect(await pending).toMatchObject({ status: 400, message: 'Too many rows', errorCode: 'EXPORT_LIMIT' });
  });

  it('download saves the blob under the server filename, or the fallback', async () => {
    const createObjectURL = vi.fn(() => 'blob:test');
    const revokeObjectURL = vi.fn();
    Object.assign(URL, { createObjectURL, revokeObjectURL });
    const clicked: string[] = [];
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
      clicked.push(this.download);
    });

    const named = new Promise((r) => service.download('/t/export', 'fallback.csv').subscribe(r));
    http.expectOne('/t/export').flush(new Blob(['x']), { headers: { 'Content-Disposition': 'attachment; filename="server.csv"' } });
    expect(await named).toBe('server.csv');

    const unnamed = new Promise((r) => service.download('/t/export2', 'fallback.csv').subscribe(r));
    http.expectOne('/t/export2').flush(new Blob(['x']));
    expect(await unnamed).toBe('fallback.csv');

    expect(clicked).toEqual(['server.csv', 'fallback.csv']);
    expect(createObjectURL).toHaveBeenCalledTimes(2);
    click.mockRestore();
  });
});
