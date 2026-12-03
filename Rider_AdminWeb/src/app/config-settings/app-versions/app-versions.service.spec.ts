import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { CONFIG_APP_VERSIONS_URL } from '../../shared/constants/service-urls.constants';
import { APP_VERSION_PATTERN, EMPTY_APP_VERSION_FILTER } from './app-versions.constants';
import { AppVersionView } from './app-versions.models';
import { ConfigAppVersionsService, compareVersions, toAppVersionRequest } from './app-versions.service';

const VIEW: AppVersionView = {
  id: 9,
  app: 'CUSTOMER',
  platform: 'ANDROID',
  minVersion: '2.0.0',
  latestVersion: '2.4.1',
  forceUpdate: false,
  message: null,
  cityCode: null,
  active: true,
  createdBy: null,
  updatedBy: null,
  createdAt: '',
  updatedAt: '',
};

describe('ConfigAppVersionsService', () => {
  let service: ConfigAppVersionsService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(ConfigAppVersionsService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('queries by app and platform', async () => {
    const result = new Promise((resolve) =>
      service.list(1, 20, { ...EMPTY_APP_VERSION_FILTER, app: 'DRIVER', platform: 'IOS' }).subscribe(resolve),
    );
    const req = http.expectOne((r) => r.url === CONFIG_APP_VERSIONS_URL);
    expect(req.request.params.get('app')).toBe('DRIVER');
    expect(req.request.params.get('platform')).toBe('IOS');
    expect(req.request.params.has('active')).toBe(false);
    req.flush({ success: true, responseObject: { content: [], totalElements: 0, totalPages: 0, size: 20, number: 0 } });
    expect(await result).toMatchObject({ total: 0, items: [] });
  });

  it('maps the form: upper-cases codes, trims versions, omits blank message/city', () => {
    const body = toAppVersionRequest({
      app: 'customer',
      platform: 'ios',
      minVersion: ' 2.0.0 ',
      latestVersion: '2.4.1',
      forceUpdate: true,
      message: ' ',
      cityCode: '',
      active: true,
    });
    expect(body).toEqual({ app: 'CUSTOMER', platform: 'IOS', minVersion: '2.0.0', latestVersion: '2.4.1', forceUpdate: true, message: undefined, cityCode: undefined, active: true });
  });

  it('PUTs the whole row when toggling active', () => {
    service.setActive(VIEW, false).subscribe();
    const req = http.expectOne(`${CONFIG_APP_VERSIONS_URL}/9`);
    expect(req.request.method).toBe('PUT');
    expect(req.request.body.requestObject).toMatchObject({ app: 'CUSTOMER', platform: 'ANDROID', minVersion: '2.0.0', latestVersion: '2.4.1', active: false });
    req.flush({ success: true, responseObject: VIEW });
  });

  it('surfaces the server rule "minVersion cannot be higher than latestVersion"', async () => {
    const failure = new Promise<{ status: number; message: string }>((resolve) =>
      service.update(9, { app: 'CUSTOMER', platform: 'IOS', minVersion: '3.0.0', latestVersion: '2.0.0', forceUpdate: false, message: '', cityCode: '', active: true }).subscribe({
        error: (e) => resolve(e),
      }),
    );
    http.expectOne(`${CONFIG_APP_VERSIONS_URL}/9`).flush({ success: false, message: 'minVersion cannot be higher than latestVersion' }, { status: 400, statusText: 'Bad Request' });
    expect(await failure).toMatchObject({ status: 400, message: 'minVersion cannot be higher than latestVersion' });
  });

  const FORM = { app: 'customer', platform: 'ios', minVersion: '1.0.0', latestVersion: '2.0.0', forceUpdate: true, message: ' Update now ', cityCode: 'blr', active: false };

  it('creates with the mapped body, keeping message and upper-cased city', () => {
    service.create(FORM).subscribe();
    const req = http.expectOne(CONFIG_APP_VERSIONS_URL);
    expect(req.request.method).toBe('POST');
    expect(req.request.body.requestObject).toEqual({
      app: 'CUSTOMER', platform: 'IOS', minVersion: '1.0.0', latestVersion: '2.0.0', forceUpdate: true, message: 'Update now', cityCode: 'BLR', active: false,
    });
    req.flush({ success: true, responseObject: VIEW });
  });

  it('updates by id', () => {
    service.update(4, FORM).subscribe();
    const req = http.expectOne(`${CONFIG_APP_VERSIONS_URL}/4`);
    expect(req.request.method).toBe('PUT');
    req.flush({ success: true, responseObject: VIEW });
  });

  it('deletes by id', async () => {
    const done = new Promise<void>((resolve) => service.remove(9).subscribe({ complete: resolve }));
    const req = http.expectOne(`${CONFIG_APP_VERSIONS_URL}/9`);
    expect(req.request.method).toBe('DELETE');
    req.flush({ success: true, responseObject: null });
    await done;
  });

  it('lists with the active flag and an upper-cased city', () => {
    service.list(1, 20, { ...EMPTY_APP_VERSION_FILTER, cityCode: 'blr', active: true }).subscribe();
    const req = http.expectOne((r) => r.url === CONFIG_APP_VERSIONS_URL);
    expect(req.request.params.get('cityCode')).toBe('BLR');
    expect(req.request.params.get('active')).toBe('true');
    req.flush({ success: true, responseObject: { content: [], totalElements: 0, totalPages: 0, size: 20, number: 0 } });
  });

  it('keeps message and city when rebuilding a request from a view', () => {
    service.setActive({ ...VIEW, message: 'Hi', cityCode: 'BLR', forceUpdate: true }, true).subscribe();
    const req = http.expectOne(`${CONFIG_APP_VERSIONS_URL}/9`);
    expect(req.request.body.requestObject).toMatchObject({ message: 'Hi', cityCode: 'BLR', forceUpdate: true, active: true });
    req.flush({ success: true, responseObject: VIEW });
  });

  it('treats non-numeric segments as zero when comparing', () => {
    expect(compareVersions('x.1', '0.1')).toBe(0);
    expect(compareVersions(' 1.2 ', '1.2.1')).toBe(-1);
  });

  it('compares dotted versions numerically', () => {
    expect(compareVersions('2.10.0', '2.9.9')).toBe(1);
    expect(compareVersions('2.0', '2.0.0')).toBe(0);
    expect(compareVersions('1.9.9', '2.0.0')).toBe(-1);
    expect(compareVersions('2.0.0-beta', '2.0.0')).toBe(0);
  });

  it('accepts the same version shapes as the server pattern', () => {
    expect(APP_VERSION_PATTERN.test('2.4.1')).toBe(true);
    expect(APP_VERSION_PATTERN.test('2')).toBe(true);
    expect(APP_VERSION_PATTERN.test('2.4.1-rc.1')).toBe(true);
    expect(APP_VERSION_PATTERN.test('v2')).toBe(false);
    expect(APP_VERSION_PATTERN.test('')).toBe(false);
  });
});
