import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';

import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { APIPath } from '../api-enum';
import { REPORTS_BASE_URL, SEARCH_BASE_URL } from '../constants/reports-url.constants';
import { PostService } from './post.service';

/** A list path of the report service itself (not the search service): the plain request shapes are checked on it. */
const LEGACY_LIST_PATH = '/legacy/list' as APIPath;

describe('PostService', () => {
  let service: PostService;
  let http: HttpTestingController;
  const notifier = { error: vi.fn(), success: vi.fn() };
  const can = vi.fn();

  beforeEach(() => {
    notifier.error.mockClear();
    can.mockReset();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: Router, useValue: {} },
        { provide: RouNotificationService, useValue: notifier },
        { provide: RouPrivilegeAccessService, useValue: { can } },
      ],
    });
    service = TestBed.inject(PostService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('prefixes relative API paths with the reports base URL', () => {
    service.doPost(APIPath.DASHBOARD_LIVERMETRICS, { frequencyEnum: 'LAST_7_DAYS' }).subscribe();
    const req = http.expectOne(`${REPORTS_BASE_URL}/stats/count`);
    expect(req.request.method).toBe('POST');
    req.flush({ success: true });
  });

  it('reads a search-service list from the search service and answers in the shape the screens read', () => {
    let result: any;
    service.doPostGetAllWithSearch(APIPath.REPORTS_GETALL, 1, 10, {
      requestObject: { group: { group: [{ group: [{ field: 'productName', operator: 'EQUAL', value: 'Matrimony' }] }] } },
    }).subscribe((r) => (result = r));
    const req = http.expectOne(`${SEARCH_BASE_URL}/elastic/report/getall`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      requestType: 'LIST', pageNo: 1, pageSize: 10,
      searchQuery: { group: { criteria1: 0, group: [{ field: 'text1', operator: 'EQ', value: 'Matrimony' }] } },
    });
    req.flush({ success: true, object: { content: [{ modelKey: 'r1', text1: 'Matrimony' }], totalElements: 1 } });
    expect(result.responseObject.records).toEqual([{ id: 'r1', productName: 'Matrimony' }]);
    expect(result.responseObject.total).toBe(1);
  });

  it('lists a search-service model page by page without a filter', () => {
    service.doPostGetAll(APIPath.REPORTS_TEMPLATE_CONFIGURATION_GETALL, 2, 25).subscribe();
    const req = http.expectOne(`${SEARCH_BASE_URL}/elastic/report-template/getall`);
    expect(req.request.body).toEqual({ requestType: 'LIST', pageNo: 2, pageSize: 25 });
    req.flush({ success: true, object: { content: [], totalElements: 0 } });
  });

  it('shows the error toast when the search service fails', () => {
    let failed = false;
    service.doPostGetAll(APIPath.REPORTS_GETALL, 0, 10).subscribe({ error: () => (failed = true) });
    http.expectOne(`${SEARCH_BASE_URL}/elastic/report/getall`).flush({ message: 'Search index is currently unavailable' }, { status: 503, statusText: 'Unavailable' });
    expect(failed).toBe(true);
    expect(notifier.error).toHaveBeenCalledWith('Search index is currently unavailable');
  });

  it('wraps the payload in requestObject and drops empty values from the body', () => {
    service.doPost(APIPath.DASHBOARD_ACTIVE_PRODUCTS, { a: 'x', b: '', c: null, d: [] }).subscribe();
    const req = http.expectOne(`${REPORTS_BASE_URL}/stats/active-products`);
    expect(req.request.body).toEqual({ requestObject: { a: 'x' } });
    req.flush({});
  });

  it('sends list reads as POST with page, size and DESC order, and the search-after cursor when given', () => {
    service.doGetAll(LEGACY_LIST_PATH, 2, 25, [1, 2]).subscribe();
    const req = http.expectOne(`${REPORTS_BASE_URL}${LEGACY_LIST_PATH}`);
    expect(req.request.body).toEqual({ page: 2, size: 25, sortOrder: 'DESC', searchAfter: [1, 2] });
    req.flush({});
  });

  it('keeps an absolute URL untouched', () => {
    service.get('https://example.org/x').subscribe();
    http.expectOne('https://example.org/x').flush({});
  });

  it('shows the server message as an error toast and rethrows', () => {
    let failed = false;
    service.doPost(APIPath.DASHBOARD_LIVERMETRICS, { a: 1 }).subscribe({ error: () => (failed = true) });
    http.expectOne(`${REPORTS_BASE_URL}/stats/count`).flush({ message: 'Boom' }, { status: 500, statusText: 'Server Error' });
    expect(failed).toBe(true);
    expect(notifier.error).toHaveBeenCalledWith('Boom');
  });

  it('falls back to a generic error toast when the server sends no message', () => {
    service.doPost(APIPath.DASHBOARD_LIVERMETRICS, { a: 1 }).subscribe({ error: () => undefined });
    http.expectOne(`${REPORTS_BASE_URL}/stats/count`).flush(null, { status: 500, statusText: 'Server Error' });
    expect(notifier.error).toHaveBeenCalledWith('Something went wrong. Please try again.');
  });

  it('uploads multipart form data as it is', () => {
    const form = new FormData();
    form.append('file', new Blob(['x']), 'x.txt');
    service.uploadFile(APIPath.FILE_UPLOAD, form).subscribe();
    const req = http.expectOne(`${REPORTS_BASE_URL}/files/upload`);
    expect(req.request.body).toBe(form);
    req.flush({});
  });

  it('getPriv maps the legacy privilege number to its code and asks the host privileges; unmapped numbers are denied', () => {
    can.mockReturnValue(true);
    expect(service.getPriv(1)).toBe(true);
    expect(can).toHaveBeenCalledWith(REPORTS_PRIVILEGES.systemConfigCreate);
    expect(service.getPriv(999)).toBe(false);
    can.mockReturnValue(false);
    expect(service.getPriv(43)).toBe(false);
    expect(can).toHaveBeenLastCalledWith(REPORTS_PRIVILEGES.generatedDownloadCreate);
  });
});
