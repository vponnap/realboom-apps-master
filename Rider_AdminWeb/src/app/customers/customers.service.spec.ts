import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { throwError } from 'rxjs';
import { CUSTOMERS_ADMIN_URL } from '../shared/constants/service-urls.constants';
import { CustomersService } from './customers.service';

describe('CustomersService', () => {
  let service: CustomersService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(CustomersService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('lists with a zero-based page, size, search and status, and returns a one-based page view', () => {
    let result: { total: number; page: number; ids: string[] } | null = null;
    service.list(3, 20, ' asha ', 'SUSPENDED').subscribe((v) => (result = { total: v.total, page: v.page, ids: v.items.map((i) => i.id) }));
    const req = http.expectOne((r) => r.url === CUSTOMERS_ADMIN_URL);
    expect(req.request.params.get('page')).toBe('2');
    expect(req.request.params.get('size')).toBe('20');
    expect(req.request.params.get('search')).toBe('asha');
    expect(req.request.params.get('status')).toBe('SUSPENDED');
    req.flush({ content: [{ id: 'c1' }], totalElements: 41, totalPages: 3, currentPage: 2, pageSize: 20 });
    expect(result).toEqual({ total: 41, page: 3, ids: ['c1'] });
  });

  it('reads the customer counts by status', () => {
    let total = -1;
    service.stats().subscribe((s) => (total = s.total));
    const req = http.expectOne(`${CUSTOMERS_ADMIN_URL}/stats`);
    expect(req.request.method).toBe('GET');
    req.flush({ total: 10, active: 7, suspended: 2, banned: 1, monthly: [] });
    expect(total).toBe(10);
  });

  it('omits empty filters', () => {
    service.list(1, 20, '  ', '').subscribe();
    const req = http.expectOne((r) => r.url === CUSTOMERS_ADMIN_URL);
    expect(req.request.params.has('search')).toBe(false);
    expect(req.request.params.has('status')).toBe(false);
    req.flush({ content: [], totalElements: 0, totalPages: 0, currentPage: 0, pageSize: 20 });
  });

  it('posts block and unblock with the reason and an encoded id', () => {
    service.block('a/1', { reason: 'abuse' }).subscribe();
    const block = http.expectOne(`${CUSTOMERS_ADMIN_URL}/a%2F1/block`);
    expect(block.request.method).toBe('POST');
    expect(block.request.body).toEqual({ reason: 'abuse' });
    block.flush({ id: 'a/1', status: 'SUSPENDED' });

    service.unblock('a/1', { reason: 'appeal' }).subscribe();
    const unblock = http.expectOne(`${CUSTOMERS_ADMIN_URL}/a%2F1/unblock`);
    expect(unblock.request.body).toEqual({ reason: 'appeal' });
    unblock.flush({ id: 'a/1', status: 'ACTIVE' });
  });

  it('fetches one customer by encoded id', () => {
    let id = '';
    service.get('a/1').subscribe((c) => (id = c.id));
    http.expectOne(`${CUSTOMERS_ADMIN_URL}/a%2F1`).flush({ id: 'a/1' });
    expect(id).toBe('a/1');
  });

  it('falls back to defaults for an empty list body', () => {
    let result: unknown = null;
    service.list(1, 25).subscribe((v) => (result = v));
    http.expectOne((r) => r.url === CUSTOMERS_ADMIN_URL).flush(null);
    expect(result).toEqual({ items: [], total: 0, page: 1, pageSize: 25, totalPages: 0 });
  });

  it('converts a failing stats call to an UnwrappedError', () => {
    let status = 0;
    service.stats().subscribe({ error: (e: { status: number }) => (status = e.status) });
    http.expectOne(`${CUSTOMERS_ADMIN_URL}/stats`).flush({ error: 'no' }, { status: 403, statusText: 'Forbidden' });
    expect(status).toBe(403);
  });

  it('passes non-http errors through unchanged', () => {
    const boom = new Error('boom');
    (service as unknown as { http: { get: () => unknown } }).http = { get: () => throwError(() => boom) };
    let seen: unknown;
    service.stats().subscribe({ error: (e) => (seen = e) });
    expect(seen).toBe(boom);
  });

  it('turns the service error body into an UnwrappedError', () => {
    let error: { message: string; status: number } | null = null;
    service.get('c1').subscribe({ error: (e: { message: string; status: number }) => (error = e) });
    http.expectOne(`${CUSTOMERS_ADMIN_URL}/c1`).flush({ error: 'Customer not found: c1' }, { status: 404, statusText: 'Not Found' });
    expect(error).toEqual(expect.objectContaining({ message: 'Customer not found: c1', status: 404 }));
  });
  it('converts failures of list, block and unblock to UnwrappedErrors', () => {
    const statuses: number[] = [];
    service.list(1, 10).subscribe({ error: (e: { status: number }) => statuses.push(e.status) });
    http.expectOne((r) => r.url === CUSTOMERS_ADMIN_URL).flush({ error: 'a' }, { status: 500, statusText: 'x' });
    service.block('c1', { reason: 'r' }).subscribe({ error: (e: { status: number }) => statuses.push(e.status) });
    http.expectOne(`${CUSTOMERS_ADMIN_URL}/c1/block`).flush({ error: 'b' }, { status: 409, statusText: 'x' });
    service.unblock('c1', { reason: 'r' }).subscribe({ error: (e: { status: number }) => statuses.push(e.status) });
    http.expectOne(`${CUSTOMERS_ADMIN_URL}/c1/unblock`).flush({ error: 'c' }, { status: 404, statusText: 'x' });
    expect(statuses).toEqual([500, 409, 404]);
  });
});
