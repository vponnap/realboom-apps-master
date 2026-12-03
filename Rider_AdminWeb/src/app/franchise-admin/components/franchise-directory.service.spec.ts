const indexed = (rows: unknown[]) => ({ requestType: 'LIST', success: true, errors: [], object: { content: rows.map(payload => ({ payload })), totalElements: rows.length } });
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { FRANCHISE_URL } from '../franchise-admin.constants';
import { FranchiseDirectory } from './franchise-directory.service';

const LIST = [
  { unitId: 'id-2', code: 'RBM-00002', status: 'ACTIVE', applications: [{ applicationCode: 'PASUPU', locationName: 'Guntur' }] },
  { unitId: 'id-1', code: 'RBM-00001', status: 'SUSPENDED', applications: [] },
];

describe('FranchiseDirectory', () => {
  let directory: FranchiseDirectory;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    directory = TestBed.inject(FranchiseDirectory);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('has read nothing until it is asked, and shows an unknown id as itself', () => {
    expect(directory.state()).toBe('idle');
    expect(directory.all()).toEqual([]);
    expect(directory.codeOf('id-2')).toBe('id-2');
    expect(directory.labelOf('id-2')).toBe('id-2');
    expect(directory.codeOf('')).toBe('');
    expect(directory.codeOf(null)).toBe('');
    expect(directory.labelOf(undefined)).toBe('');
  });

  it('reads the franchises once however many ask, orders them by code and answers codes and labels', () => {
    directory.load();
    directory.load();
    directory.load();
    expect(directory.state()).toBe('loading');
    const req = http.expectOne(request => request.url.endsWith('/FRANCHISE_FRANCHISE/getall'));
    expect(req.request.method).toBe('POST');
    req.flush(indexed(LIST));

    expect(directory.state()).toBe('ready');
    expect(directory.all().map((f) => f.code)).toEqual(['RBM-00001', 'RBM-00002']);
    expect(directory.codeOf('id-2')).toBe('RBM-00002');
    expect(directory.labelOf('id-2')).toBe('RBM-00002 · PASUPU @ Guntur');
    expect(directory.labelOf('id-1')).toBe('RBM-00001 · suspended');
    expect(directory.codeOf('someone-else')).toBe('someone-else');

    directory.load();
    http.expectNone(request => request.url.endsWith('/FRANCHISE_FRANCHISE/getall'));
  });

  it('is failed when the list cannot be read (no access, or the service is down), keeps showing ids, and a forced load tries again', () => {
    directory.load();
    http.expectOne(request => request.url.endsWith('/FRANCHISE_FRANCHISE/getall')).flush({ success: false, message: 'Forbidden' }, { status: 403, statusText: 'Forbidden' });

    expect(directory.state()).toBe('failed');
    expect(directory.all()).toEqual([]);
    expect(directory.codeOf('id-2')).toBe('id-2');

    directory.load(true);
    expect(directory.state()).toBe('loading');
    http.expectOne(request => request.url.endsWith('/FRANCHISE_FRANCHISE/getall')).flush(indexed(LIST));
    expect(directory.state()).toBe('ready');
    expect(directory.codeOf('id-1')).toBe('RBM-00001');
  });

  it('does not start a second read while one is under way, even when forced', () => {
    directory.load();
    directory.load(true);

    const pending = http.match(FRANCHISE_URL);
    expect(pending).toHaveLength(1);
    pending[0].flush({ success: true, responseObject: [] });
    expect(directory.state()).toBe('ready');
    expect(directory.all()).toEqual([]);
  });

  it('can be refreshed after it was read, to pick up a franchise opened meanwhile', () => {
    directory.load();
    http.expectOne(request => request.url.endsWith('/FRANCHISE_FRANCHISE/getall')).flush({ success: true, responseObject: [LIST[1]] });
    expect(directory.codeOf('id-2')).toBe('id-2');

    directory.load(true);
    http.expectOne(request => request.url.endsWith('/FRANCHISE_FRANCHISE/getall')).flush(indexed(LIST));
    expect(directory.codeOf('id-2')).toBe('RBM-00002');
  });
});
