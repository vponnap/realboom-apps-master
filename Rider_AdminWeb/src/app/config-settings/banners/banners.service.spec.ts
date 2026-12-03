import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { CONFIG_BANNERS_URL } from '../../shared/constants/service-urls.constants';
import { EMPTY_BANNER_FILTER } from './banners.constants';
import { BannerFormValue, BannerView } from './banners.models';
import { ConfigBannersService, instantToLocalInput, localInputToInstant, requestFromView, toBannerRequest } from './banners.service';

const FORM: BannerFormValue = {
  title: ' Diwali ',
  imageUrl: ' https://cdn.example/x.png ',
  linkUrl: '',
  audience: 'customer',
  cityCode: ' blr',
  language: '',
  startsAt: '',
  endsAt: '2026-11-01T10:30',
  displayOrder: null,
  active: true,
};

const VIEW: BannerView = {
  id: 7,
  title: 'T',
  imageUrl: 'https://i/x.png',
  linkUrl: null,
  audience: 'ALL',
  cityCode: null,
  language: 'en',
  startsAt: '2026-01-01T00:00:00Z',
  endsAt: null,
  displayOrder: 3,
  active: true,
  createdBy: null,
  updatedBy: null,
  createdAt: '',
  updatedAt: '',
};

describe('ConfigBannersService', () => {
  let service: ConfigBannersService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(ConfigBannersService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('builds the list query from filters, dropping blanks, with one-based page', async () => {
    const result = new Promise((resolve) =>
      service.list(2, 20, { ...EMPTY_BANNER_FILTER, q: 'sale', cityCode: 'blr', active: false }).subscribe(resolve),
    );
    const req = http.expectOne((r) => r.url === CONFIG_BANNERS_URL);
    expect(req.request.params.get('q')).toBe('sale');
    expect(req.request.params.get('cityCode')).toBe('BLR');
    expect(req.request.params.get('active')).toBe('false');
    expect(req.request.params.get('page')).toBe('2');
    expect(req.request.params.get('pageSize')).toBe('20');
    expect(req.request.params.has('audience')).toBe(false);
    expect(req.request.params.has('language')).toBe(false);
    req.flush({ success: true, responseObject: { content: [VIEW], totalElements: 41, totalPages: 3, size: 20, number: 1 } });
    expect(await result).toMatchObject({ total: 41, page: 2, totalPages: 3, items: [VIEW] });
  });

  it('maps the form to a request: trims, upper-cases codes, omits blanks, defaults order', () => {
    const body = toBannerRequest(FORM);
    expect(body.title).toBe('Diwali');
    expect(body.imageUrl).toBe('https://cdn.example/x.png');
    expect(body.audience).toBe('CUSTOMER');
    expect(body.cityCode).toBe('BLR');
    expect(body.linkUrl).toBeUndefined();
    expect(body.language).toBeUndefined();
    expect(body.startsAt).toBeUndefined();
    expect(body.endsAt).toBe(new Date('2026-11-01T10:30').toISOString());
    expect(body.displayOrder).toBe(0);
  });

  it('PUTs a full replace when toggling active', () => {
    service.setActive(VIEW, false).subscribe();
    const req = http.expectOne(`${CONFIG_BANNERS_URL}/7`);
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({ requestObject: { ...requestFromView(VIEW), active: false } });
    expect(req.request.body.requestObject.title).toBe('T');
    expect(req.request.body.requestObject.language).toBe('en');
    req.flush({ success: true, responseObject: { ...VIEW, active: false } });
  });

  it('deletes by id and tolerates a null responseObject', async () => {
    const done = new Promise<void>((resolve) => service.remove(7).subscribe({ complete: resolve }));
    const req = http.expectOne(`${CONFIG_BANNERS_URL}/7`);
    expect(req.request.method).toBe('DELETE');
    req.flush({ success: true, message: 'Deleted', responseObject: null });
    await done;
  });

  it('surfaces validation failures with field errors', async () => {
    const failure = new Promise<{ fieldErrors?: { field: string }[] }>((resolve) =>
      service.create(FORM).subscribe({ error: (e) => resolve(e) }),
    );
    http.expectOne(CONFIG_BANNERS_URL).flush(
      { success: false, message: 'Validation failed', errorCode: 'VALIDATION_ERROR', responseObject: [{ field: 'imageUrl', message: 'bad' }] },
      { status: 400, statusText: 'Bad Request' },
    );
    expect((await failure).fieldErrors).toEqual([{ field: 'imageUrl', message: 'bad' }]);
  });

  it('keeps optional fields and the display order when they are set', () => {
    const body = toBannerRequest({ ...FORM, linkUrl: ' https://x/y ', language: 'EN', startsAt: '2026-10-01T08:00', displayOrder: 5 });
    expect(body).toMatchObject({ linkUrl: 'https://x/y', language: 'en', displayOrder: 5, startsAt: new Date('2026-10-01T08:00').toISOString() });
  });

  it('creates and updates with the mapped body', () => {
    service.create(FORM).subscribe();
    const created = http.expectOne(CONFIG_BANNERS_URL);
    expect(created.request.method).toBe('POST');
    expect(created.request.body.requestObject.title).toBe('Diwali');
    created.flush({ success: true, responseObject: VIEW });
    service.update(7, FORM).subscribe();
    const updated = http.expectOne(`${CONFIG_BANNERS_URL}/7`);
    expect(updated.request.method).toBe('PUT');
    updated.flush({ success: true, responseObject: VIEW });
  });

  it('lists with the audience, language and active flag', () => {
    service.list(1, 10, { ...EMPTY_BANNER_FILTER, audience: 'DRIVER', language: 'hi', active: true }).subscribe();
    const req = http.expectOne((r) => r.url === CONFIG_BANNERS_URL);
    expect(req.request.params.get('audience')).toBe('DRIVER');
    expect(req.request.params.get('language')).toBe('hi');
    expect(req.request.params.get('active')).toBe('true');
    req.flush({ success: true, responseObject: { content: [], totalElements: 0, totalPages: 0, size: 10, number: 0 } });
  });

  it('rebuilds a request from a fully populated banner', () => {
    const full = { ...VIEW, linkUrl: 'https://x', cityCode: 'BLR', endsAt: '2026-12-01T00:00:00Z' };
    expect(requestFromView(full)).toMatchObject({ linkUrl: 'https://x', cityCode: 'BLR', endsAt: '2026-12-01T00:00:00Z', startsAt: '2026-01-01T00:00:00Z' });
    expect(requestFromView({ ...VIEW, startsAt: null, language: null })).toMatchObject({ startsAt: undefined, language: undefined });
  });

  it('returns an empty local input for an unparsable instant', () => {
    expect(instantToLocalInput('not a date')).toBe('');
    expect(instantToLocalInput(undefined)).toBe('');
  });

  it('round-trips local datetime inputs', () => {
    const iso = localInputToInstant('2026-11-01T10:30');
    expect(iso).toBe(new Date('2026-11-01T10:30').toISOString());
    expect(instantToLocalInput(iso)).toBe('2026-11-01T10:30');
    expect(localInputToInstant('')).toBeUndefined();
    expect(localInputToInstant('garbage')).toBeUndefined();
    expect(instantToLocalInput(null)).toBe('');
  });
});
