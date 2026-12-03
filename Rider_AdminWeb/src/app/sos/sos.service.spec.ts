import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { SOS_URL } from '../shared/constants/service-urls.constants';
import { SosService } from './sos.service';

describe('SosService', () => {
  let service: SosService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(SosService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('searches with a zero-based page and the filters, and returns a one-based page view', () => {
    let result: { total: number; page: number; ids: string[] } | null = null;
    service.search(2, 20, 'NEW', 'DRIVER').subscribe((v) => (result = { total: v.total, page: v.page, ids: v.items.map((i) => i.id) }));
    const req = http.expectOne((r) => r.url === `${SOS_URL}/search`);
    expect(req.request.params.get('page')).toBe('1');
    expect(req.request.params.get('size')).toBe('20');
    expect(req.request.params.get('status')).toBe('NEW');
    expect(req.request.params.get('userType')).toBe('DRIVER');
    req.flush({ status: true, object: { content: [{ id: 'a' }], totalElements: 21, totalPages: 2, size: 20, number: 1 } });
    expect(result).toEqual({ total: 21, page: 2, ids: ['a'] });
  });

  it('omits empty filters', () => {
    service.search(1, 20, '', '').subscribe();
    const req = http.expectOne((r) => r.url === `${SOS_URL}/search`);
    expect(req.request.params.has('status')).toBe(false);
    expect(req.request.params.has('userType')).toBe(false);
    req.flush({ status: true, object: { content: [] } });
  });

  it('patches the status with a plain body', () => {
    service.updateStatus('a/1', { status: 'RESOLVED', note: 'done' }).subscribe();
    const req = http.expectOne(`${SOS_URL}/a%2F1/status`);
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual({ status: 'RESOLVED', note: 'done' });
    req.flush({ status: true, object: { id: 'a/1', status: 'RESOLVED' } });
  });

  it('surfaces status:false as an error', () => {
    let message = '';
    service.search(1, 20).subscribe({ error: (e: { message: string }) => (message = e.message) });
    http.expectOne((r) => r.url === `${SOS_URL}/search`).flush({ status: false, errorMsg: 'nope' });
    expect(message).toBe('nope');
  });
});
