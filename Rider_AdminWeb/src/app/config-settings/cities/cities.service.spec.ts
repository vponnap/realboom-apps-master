import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { UnwrappedError } from '../../shared/models/api-envelopes.models';
import { CONFIG_CITIES_URL } from '../../shared/constants/service-urls.constants';
import { CityView } from './cities.models';
import { ConfigCitiesService, isValidTimezone, timezoneOptions } from './cities.service';

const CITY: CityView = {
  code: 'BLR',
  name: 'Bengaluru',
  timezone: 'Asia/Kolkata',
  active: true,
  createdBy: null,
  updatedBy: null,
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-01T00:00:00Z',
};

describe('ConfigCitiesService', () => {
  let service: ConfigCitiesService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(ConfigCitiesService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lists cities as a plain array and sends activeOnly only when set', async () => {
    const all = new Promise<CityView[]>((resolve) => service.list(false).subscribe(resolve));
    const req = http.expectOne((r) => r.url === CONFIG_CITIES_URL);
    expect(req.request.params.has('activeOnly')).toBe(false);
    req.flush({ success: true, responseObject: [CITY] });
    expect(await all).toEqual([CITY]);

    const active = new Promise<CityView[]>((resolve) => service.list(true).subscribe(resolve));
    const req2 = http.expectOne((r) => r.url === CONFIG_CITIES_URL);
    expect(req2.request.params.get('activeOnly')).toBe('true');
    req2.flush({ success: true, responseObject: [] });
    expect(await active).toEqual([]);
  });

  it('creates with an upper-cased, trimmed code in a requestObject wrapper', () => {
    service.create({ code: ' blr ', name: ' Bengaluru ', timezone: 'Asia/Kolkata' }).subscribe();
    const req = http.expectOne(CONFIG_CITIES_URL);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ requestObject: { code: 'BLR', name: 'Bengaluru', timezone: 'Asia/Kolkata' } });
    req.flush({ success: true, responseObject: CITY });
  });

  it('sends the service-area fields that are given on create', () => {
    service.create({ code: 'hyd', name: 'H', timezone: 'UTC', tier: 'METRO', boundary: [[1, 2]], centerLat: undefined }).subscribe();
    const req = http.expectOne(CONFIG_CITIES_URL);
    expect(req.request.body).toEqual({ requestObject: { code: 'HYD', name: 'H', timezone: 'UTC', tier: 'METRO', boundary: [[1, 2]] } });
    req.flush({ success: true, responseObject: CITY });
  });

  it('patches name/timezone and activates through the same PATCH', () => {
    service.update('BLR', { name: 'B' }).subscribe();
    const req = http.expectOne(`${CONFIG_CITIES_URL}/BLR`);
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual({ requestObject: { name: 'B' } });
    req.flush({ success: true, responseObject: CITY });

    service.activate('BLR').subscribe();
    const req2 = http.expectOne(`${CONFIG_CITIES_URL}/BLR`);
    expect(req2.request.body).toEqual({ requestObject: { active: true } });
    req2.flush({ success: true, responseObject: CITY });
  });

  it('deactivates with a body-less PATCH', () => {
    service.deactivate('BLR').subscribe();
    const req = http.expectOne(`${CONFIG_CITIES_URL}/BLR/deactivate`);
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toBeNull();
    req.flush({ success: true, responseObject: CITY });
  });

  it('surfaces a conflict as an UnwrappedError with the server message', async () => {
    const failure = new Promise<UnwrappedError>((resolve) =>
      service.create({ code: 'BLR', name: 'x', timezone: 'UTC' }).subscribe({ error: (e: UnwrappedError) => resolve(e) }),
    );
    http.expectOne(CONFIG_CITIES_URL).flush({ success: false, message: 'City BLR already exists' }, { status: 409, statusText: 'Conflict' });
    expect(await failure).toMatchObject({ status: 409, message: 'City BLR already exists' });
  });

  it('filters by code and name text', () => {
    const list = [CITY, { ...CITY, code: 'DEL', name: 'Delhi' }];
    expect(ConfigCitiesService.filter(list, 'del').map((c) => c.code)).toEqual(['DEL']);
    expect(ConfigCitiesService.filter(list, 'beng').map((c) => c.code)).toEqual(['BLR']);
    expect(ConfigCitiesService.filter(list, '  ')).toHaveLength(2);
  });

  it('validates time zones', () => {
    expect(isValidTimezone('Asia/Kolkata')).toBe(true);
    expect(isValidTimezone('Mars/Olympus')).toBe(false);
    expect(isValidTimezone('')).toBe(false);
    expect(timezoneOptions().length).toBeGreaterThan(0);
  });
});
