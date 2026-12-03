import { TestBed } from '@angular/core/testing';
import { RouApplicationsService } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { applicationsLookupStub, testApplication } from '../../../testing/applications-lookup.stub';
import { APIPath } from '../../shared/api-enum';
import { PostService } from '../../shared/service/post.service';
import {
  ApplicationPickerData,
  applicationDisplayName,
  availableApplications,
  findApplication,
  isLegacyProductName,
  usedProductNamesOf,
} from './system-configuration-new.applications';
import { SystemConfigApplicationsService } from './system-configuration-new.applications.service';

const APPS = [testApplication('PAYMENTS_APP', 'Payments'), testApplication('MATRIMONY_APP', 'Matrimony', 2)];

describe('application picker helpers', () => {
  it('reads the distinct product names of a list response and ignores blanks and failures', () => {
    const ok = { success: true, responseObject: { records: [{ productName: 'A' }, { productName: 'A' }, { productName: '' }, {}] } };
    expect(usedProductNamesOf(ok)).toEqual(['A']);
    expect(usedProductNamesOf({ success: false, responseObject: ok.responseObject })).toEqual([]);
    expect(usedProductNamesOf(null)).toEqual([]);
    expect(usedProductNamesOf({ success: true })).toEqual([]);
  });

  it('finds an application by code and filters out the configured ones', () => {
    expect(findApplication(APPS, 'MATRIMONY_APP')?.name).toBe('Matrimony');
    expect(findApplication(APPS, 'NOPE')).toBeUndefined();
    expect(findApplication(APPS, '')).toBeUndefined();
    expect(availableApplications(APPS, ['PAYMENTS_APP']).map((a) => a.code)).toEqual(['MATRIMONY_APP']);
  });

  it('calls a stored name legacy when it is not a known code', () => {
    expect(isLegacyProductName('PAYMENTS_APP', APPS)).toBe(false);
    expect(isLegacyProductName('Payments', APPS)).toBe(true);
    expect(isLegacyProductName('', APPS)).toBe(false);
    expect(isLegacyProductName(null, APPS)).toBe(false);
  });

  it('displays "Name (CODE)" for a known code and the raw text otherwise', () => {
    expect(applicationDisplayName('PAYMENTS_APP', APPS)).toBe('Payments (PAYMENTS_APP)');
    expect(applicationDisplayName('old text', APPS)).toBe('old text');
    expect(applicationDisplayName(undefined, APPS)).toBe('');
  });
});

describe('SystemConfigApplicationsService', () => {
  let post: { doPostGetAllWithSearch: ReturnType<typeof vi.fn> };

  function setup(failing = false) {
    const lookup = applicationsLookupStub(APPS, failing);
    TestBed.configureTestingModule({
      providers: [
        { provide: RouApplicationsService, useValue: lookup },
        { provide: PostService, useValue: post },
      ],
    });
    return { service: TestBed.inject(SystemConfigApplicationsService), lookup };
  }

  beforeEach(() => {
    post = { doPostGetAllWithSearch: vi.fn(() => of({ success: true, responseObject: { records: [{ productName: 'PAYMENTS_APP' }] } })) };
  });

  it('combines the lookup with the configured codes when creating', () => {
    const { service } = setup();
    let data: ApplicationPickerData | undefined;
    service.load(true).subscribe((d) => (data = d));
    expect(data).toEqual({ applications: APPS, usedCodes: ['PAYMENTS_APP'] });
    expect(post.doPostGetAllWithSearch).toHaveBeenCalledWith(APIPath.SYSTEM_CONFIGURATION_GETALL, 0, 50, {});
  });

  it('reads the configurations page by page, 50 at a time, while a page comes back full', () => {
    const full = { success: true, responseObject: { records: Array.from({ length: 50 }, (_, i) => ({ productName: 'APP_' + i })) } };
    const last = { success: true, responseObject: { records: [{ productName: 'LAST_APP' }] } };
    post.doPostGetAllWithSearch = vi.fn((_path: unknown, page: number) => of(page === 0 ? full : last));
    const { service } = setup();
    let data: ApplicationPickerData | undefined;
    service.load(true).subscribe((d) => (data = d));
    expect(post.doPostGetAllWithSearch).toHaveBeenCalledTimes(2);
    expect(post.doPostGetAllWithSearch).toHaveBeenNthCalledWith(2, APIPath.SYSTEM_CONFIGURATION_GETALL, 1, 50, {});
    expect(data?.usedCodes).toHaveLength(51);
    expect(data?.usedCodes).toContain('LAST_APP');
  });

  it('never asks the search API for more than 50 rows and stops after 10 pages', () => {
    const full = { success: true, responseObject: { records: Array.from({ length: 50 }, (_, i) => ({ productName: 'APP_' + i })) } };
    post.doPostGetAllWithSearch = vi.fn(() => of(full));
    const { service } = setup();
    service.load(true).subscribe();
    expect(post.doPostGetAllWithSearch).toHaveBeenCalledTimes(10);
    post.doPostGetAllWithSearch.mock.calls.forEach((call: unknown[]) => expect(call[2] as number).toBeLessThanOrEqual(50));
  });

  it('skips the configurations list when editing and can force a refresh', () => {
    const { service, lookup } = setup();
    service.load(false, true).subscribe();
    expect(post.doPostGetAllWithSearch).not.toHaveBeenCalled();
    expect(lookup.refresh).toHaveBeenCalledTimes(1);
    expect(lookup.load).not.toHaveBeenCalled();
  });

  it('hides nothing when the configurations list cannot be read', () => {
    post.doPostGetAllWithSearch.mockReturnValue(throwError(() => new Error('403')));
    const { service } = setup();
    let data: ApplicationPickerData | undefined;
    service.load(true).subscribe((d) => (data = d));
    expect(data?.usedCodes).toEqual([]);
  });

  it('lets a failed lookup reach the screen', () => {
    const { service } = setup(true);
    let failed = false;
    service.load(true).subscribe({ error: () => (failed = true) });
    expect(failed).toBe(true);
  });
});
