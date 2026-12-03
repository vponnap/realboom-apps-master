import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { FormControl } from '@angular/forms';
import { CONFIG_CITIES_URL, CONFIG_SETTINGS_URL } from '../../shared/constants/service-urls.constants';
import { UnwrappedError } from '../../shared/models/api-envelopes.models';
import { ConfigSettingsService } from './config-settings.service';
import { SettingDefinition, SettingSummary } from './config-settings.models';
import { toFormText, toPayloadValue, valueValidators } from './setting-validators';
import { constraintOf, formatDuration, formatValue } from './setting-value.formatter';

function def(over: Partial<SettingDefinition> = {}): SettingDefinition {
  return {
    key: 'dispatch.batchSize', valueType: 'INT', defaultValue: '3', min: '1', max: '20', enumValues: null, unit: 'drivers',
    category: 'Dispatch', description: 'd', risk: 'LOW', cityOverridable: true, ownerService: 'x', active: true, ...over,
  };
}

function summary(d: SettingDefinition): SettingSummary {
  return { definition: d, globalValue: null, effectiveGlobal: d.defaultValue, cityOverrideCount: 0 };
}

function pageOf(items: SettingSummary[], number: number, totalPages: number) {
  return { success: true, responseObject: { content: items, totalElements: 3, totalPages, size: 1, number } };
}

describe('ConfigSettingsService', () => {
  let service: ConfigSettingsService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(ConfigSettingsService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('list query: one-based page, pageSize 100, blank filters dropped', async () => {
    const result = new Promise((resolve) => service.listPage(1, { q: ' fee ', category: '', risk: 'HIGH' }).subscribe(resolve));
    const req = http.expectOne((r) => r.url === CONFIG_SETTINGS_URL);
    expect(req.request.params.get('page')).toBe('1');
    expect(req.request.params.get('pageSize')).toBe('100');
    expect(req.request.params.get('q')).toBe('fee');
    expect(req.request.params.get('risk')).toBe('HIGH');
    expect(req.request.params.has('category')).toBe(false);
    req.flush(pageOf([summary(def())], 0, 1));
    expect(await result).toMatchObject({ page: 1, total: 3 });
  });

  it('listAll loops pages while totalPages says more', async () => {
    const result = new Promise<SettingSummary[]>((resolve) => service.listAll({}).subscribe(resolve));
    http.expectOne((r) => r.params.get('page') === '1').flush(pageOf([summary(def({ key: 'a' }))], 0, 2));
    http.expectOne((r) => r.params.get('page') === '2').flush(pageOf([summary(def({ key: 'b' }))], 1, 2));
    expect((await result).map((s) => s.definition.key)).toEqual(['a', 'b']);
  });

  it('set PUTs a wrapped body and returns the 202 outcome with the change request id', async () => {
    const request = service.buildSetRequest(def({ risk: 'HIGH' }), { scope: 'GLOBAL', cityCode: 'x', value: '7', reason: ' why ', effectiveFrom: '' });
    expect(request).toEqual({ scope: 'GLOBAL', value: 7, reason: 'why' });
    const result = new Promise((resolve) => service.set('a.b', request).subscribe(resolve));
    const req = http.expectOne(`${CONFIG_SETTINGS_URL}/a.b`);
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({ requestObject: request });
    req.flush({ success: true, message: 'Submitted for approval', responseObject: { status: 'PENDING_APPROVAL', version: null, changeRequestId: 'cr-1', effectiveFrom: null } }, { status: 202, statusText: 'Accepted' });
    const outcome = (await result) as { status: string; changeRequestId: string };
    expect(outcome).toMatchObject({ status: 'PENDING_APPROVAL', changeRequestId: 'cr-1' });
    expect(service.describeOutcome(outcome as never).key).toBe('adminConfigSettings.toast.sentForApproval');
  });

  it('describes applied and scheduled outcomes', () => {
    expect(service.describeOutcome({ status: 'APPLIED', version: 3, changeRequestId: null, effectiveFrom: null }).key).toBe('adminConfigSettings.toast.updated');
    expect(service.describeOutcome({ status: 'SCHEDULED', version: 3, changeRequestId: null, effectiveFrom: 'D' })).toEqual({ key: 'adminConfigSettings.toast.scheduled', params: { date: 'D' } });
  });

  it('CITY requests carry an upper-case city and an ISO instant; GLOBAL never carries a city', () => {
    const city = service.buildSetRequest(def(), { scope: 'CITY', cityCode: 'blr', value: '5', reason: 'r', effectiveFrom: '2030-01-01T10:00' });
    expect(city.cityCode).toBe('BLR');
    expect(city.effectiveFrom).toMatch(/^2030-01-01T\d\d:\d\d:00\.000Z$/);
    expect(service.buildSetRequest(def(), { scope: 'GLOBAL', cityCode: 'blr', value: '5', reason: 'r', effectiveFrom: '' }).cityCode).toBeUndefined();
    expect(service.isFuture('2000-01-01T00:00')).toBe(false);
    expect(service.isFuture('2999-01-01T00:00')).toBe(true);
  });

  it('removeOverride DELETEs with the reason query param', async () => {
    const result = new Promise((resolve) => service.removeOverride('a.b', 'BLR', ' no longer needed ').subscribe(resolve));
    const req = http.expectOne((r) => r.url === `${CONFIG_SETTINGS_URL}/a.b/cities/BLR`);
    expect(req.request.method).toBe('DELETE');
    expect(req.request.params.get('reason')).toBe('no longer needed');
    req.flush({ success: true, responseObject: { status: 'APPLIED', version: 4, changeRequestId: null, effectiveFrom: null } });
    expect(await result).toMatchObject({ status: 'APPLIED' });
  });

  it('history filters scope and city; rollback posts exactly the given selector', async () => {
    const h = new Promise((resolve) => service.history('a.b', 2, 10, 'CITY', ' BLR ').subscribe(resolve));
    const hr = http.expectOne((r) => r.url === `${CONFIG_SETTINGS_URL}/a.b/history`);
    expect(hr.request.params.get('page')).toBe('2');
    expect(hr.request.params.get('scope')).toBe('CITY');
    expect(hr.request.params.get('cityCode')).toBe('BLR');
    hr.flush({ success: true, responseObject: { content: [], totalElements: 0, totalPages: 0, size: 10, number: 1 } });
    await h;

    const r = new Promise((resolve) => service.rollback('a.b', { historyId: 9, scope: 'GLOBAL', reason: 'oops' }).subscribe(resolve));
    const rr = http.expectOne(`${CONFIG_SETTINGS_URL}/a.b/rollback`);
    expect(rr.request.body).toEqual({ requestObject: { historyId: 9, scope: 'GLOBAL', reason: 'oops' } });
    rr.flush({ success: true, responseObject: { status: 'APPLIED', version: 5, changeRequestId: null, effectiveFrom: null } });
    await r;
  });

  it('maps a 409 conflict and a 400 validation message', async () => {
    const a = new Promise<UnwrappedError>((resolve) => service.set('a', { scope: 'GLOBAL', value: 1, reason: 'r' }).subscribe({ error: resolve }));
    http.expectOne(`${CONFIG_SETTINGS_URL}/a`).flush({ success: false, message: 'stale' }, { status: 409, statusText: 'Conflict' });
    expect((await a).status).toBe(409);

    const b = new Promise<UnwrappedError>((resolve) => service.set('a', { scope: 'GLOBAL', value: 99, reason: 'r' }).subscribe({ error: resolve }));
    http.expectOne(`${CONFIG_SETTINGS_URL}/a`).flush({ success: false, message: 'Setting a is above the maximum (allowed 1 to 20)' }, { status: 400, statusText: 'Bad Request' });
    expect(await b).toMatchObject({ status: 400, message: 'Setting a is above the maximum (allowed 1 to 20)' });
  });

  it('loads active cities and excludes ones that already have an override', async () => {
    const result = new Promise<{ code: string }[]>((resolve) => service.activeCities().subscribe(resolve));
    const req = http.expectOne((r) => r.url === CONFIG_CITIES_URL);
    expect(req.request.params.get('activeOnly')).toBe('true');
    req.flush({ success: true, responseObject: [{ code: 'BLR', name: 'B', active: true }, { code: 'DEL', name: 'D', active: true }] });
    const cities = await result;
    expect(service.availableCities(cities as never, [{ cityCode: 'BLR' }]).map((c) => c.code)).toEqual(['DEL']);
  });

  it('groups by category alphabetically and lists categories', () => {
    const items = [summary(def({ key: 'z', category: 'Safety' })), summary(def({ key: 'a', category: 'Dispatch' })), summary(def({ key: 'b', category: 'Dispatch' }))];
    const groups = service.groupByCategory(items);
    expect(groups.map((g) => [g.category, g.items.length])).toEqual([['Dispatch', 2], ['Safety', 1]]);
    expect(service.categoriesOf(items)).toEqual(['Dispatch', 'Safety']);
  });

  it('fetches one setting by encoded key', async () => {
    const result = new Promise<{ effectiveGlobal: string | null }>((resolve) => service.detail('a.b/c').subscribe(resolve));
    http.expectOne(`${CONFIG_SETTINGS_URL}/a.b%2Fc`).flush({ success: true, responseObject: { definition: def(), effectiveGlobal: '5', cityOverrides: [], recentChanges: [], globalValue: null } });
    expect((await result).effectiveGlobal).toBe('5');
  });

  it('history sends the city only for the CITY scope and only when not blank', () => {
    const flush = (req: ReturnType<HttpTestingController['expectOne']>) =>
      req.flush({ success: true, responseObject: { content: [], totalElements: 0, totalPages: 0, size: 10, number: 0 } });
    service.history('k', 1, 10, 'CITY', ' BLR ').subscribe();
    let req = http.expectOne((r) => r.url.endsWith('/k/history'));
    expect(req.request.params.get('scope')).toBe('CITY');
    expect(req.request.params.get('cityCode')).toBe('BLR');
    flush(req);
    service.history('k', 1, 10, 'CITY', '  ').subscribe();
    req = http.expectOne((r) => r.url.endsWith('/k/history'));
    expect(req.request.params.has('cityCode')).toBe(false);
    flush(req);
    service.history('k', 1, 10, '', 'BLR').subscribe();
    req = http.expectOne((r) => r.url.endsWith('/k/history'));
    expect(req.request.params.has('scope')).toBe(false);
    expect(req.request.params.has('cityCode')).toBe(false);
    flush(req);
    service.history('k', 1, 10, 'CITY').subscribe();
    req = http.expectOne((r) => r.url.endsWith('/k/history'));
    expect(req.request.params.has('cityCode')).toBe(false);
    flush(req);
  });

  it('treats a non-array cities answer as no cities', async () => {
    const result = new Promise<unknown[]>((resolve) => service.activeCities().subscribe(resolve));
    http.expectOne((r) => r.url === CONFIG_CITIES_URL).flush({ success: true, responseObject: null });
    expect(await result).toEqual([]);
  });

  it('converts local date-times and checks the future', () => {
    expect(service.toInstant('')).toBeNull();
    expect(service.toInstant(null)).toBeNull();
    expect(service.toInstant('garbage')).toBeNull();
    expect(service.toInstant('2026-11-01T10:30')).toBe(new Date('2026-11-01T10:30').toISOString());
    expect(service.isFuture('garbage')).toBe(false);
    expect(service.isFuture('2026-11-01T10:30', new Date('2026-10-01').getTime())).toBe(true);
    expect(service.isFuture('2026-11-01T10:30', new Date('2026-12-01').getTime())).toBe(false);
  });

  it('builds a set request without an effective time and with a trimmed reason', () => {
    const request = service.buildSetRequest(def(), { scope: 'GLOBAL', cityCode: '', value: '5', reason: '  why  ', effectiveFrom: '' });
    expect(request).toEqual({ scope: 'GLOBAL', value: 5, reason: 'why' });
  });

  it('describes a scheduled outcome without a date and a pending approval', () => {
    expect(service.describeOutcome({ status: 'SCHEDULED', version: 1, changeRequestId: null, effectiveFrom: null }).params).toEqual({ date: '' });
    expect(service.describeOutcome({ status: 'PENDING_APPROVAL', version: 1, changeRequestId: 'c', effectiveFrom: null }).key).toBe('adminConfigSettings.toast.sentForApproval');
  });
});

describe('setting validators and formatting', () => {
  const check = (d: SettingDefinition, value: string) => {
    const c = new FormControl(value, valueValidators(d));
    return c.errors;
  };

  it('INT respects pattern and bounds', () => {
    expect(check(def(), '5')).toBeNull();
    expect(check(def(), '0')).toHaveProperty('range');
    expect(check(def(), '21')).toHaveProperty('range');
    expect(check(def(), '2.5')).toHaveProperty('integer');
    expect(check(def(), '')).toHaveProperty('required');
  });

  it('DURATION, DECIMAL, ENUM, BOOLEAN, STRING length, JSON', () => {
    expect(check(def({ valueType: 'DURATION_SECONDS', min: '5', max: '300' }), '-1')).toHaveProperty('integer');
    expect(check(def({ valueType: 'DECIMAL', min: '0', max: '100' }), '12.5')).toBeNull();
    expect(check(def({ valueType: 'DECIMAL', min: '0', max: '100' }), '100.1')).toHaveProperty('range');
    expect(check(def({ valueType: 'ENUM', enumValues: ['A', 'B'] }), 'C')).toHaveProperty('enum');
    expect(check(def({ valueType: 'BOOLEAN' }), 'true')).toBeNull();
    expect(check(def({ valueType: 'STRING', min: '3', max: '5' }), 'ab')).toHaveProperty('length');
    expect(check(def({ valueType: 'JSON' }), '{bad')).toHaveProperty('json');
    expect(check(def({ valueType: 'JSON' }), '{"a":1}')).toBeNull();
  });

  it('converts form text to payload values and back', () => {
    expect(toPayloadValue(def(), ' 7 ')).toBe(7);
    expect(toPayloadValue(def({ valueType: 'BOOLEAN' }), 'false')).toBe(false);
    expect(toPayloadValue(def({ valueType: 'JSON' }), '{"a":[1]}')).toEqual({ a: [1] });
    expect(toPayloadValue(def({ valueType: 'STRING' }), ' x ')).toBe(' x ');
    expect(toFormText(def({ valueType: 'JSON' }), '{"a":1}')).toBe('{\n  "a": 1\n}');
    expect(toFormText(def(), null)).toBe('');
  });

  it('formats typed values', () => {
    expect(formatValue(def({ valueType: 'BOOLEAN' }), 'true').textKey).toBe('adminConfigSettings.value.enabled');
    expect(formatValue(def({ valueType: 'DURATION_SECONDS', unit: 'seconds' }), '5400')).toMatchObject({ text: '5400 (1h 30m)', unit: 'seconds' });
    expect(formatValue(def({ valueType: 'DECIMAL', unit: 'INR' }), '12.5')).toMatchObject({ text: '12.5', unit: 'INR' });
    expect(formatValue(def({ valueType: 'JSON', unit: null }), `{"a":"${'x'.repeat(100)}"}`).text.endsWith('…')).toBe(true);
    expect(formatValue(def(), null).text).toBe('');
    expect(formatDuration(45)).toBe('45s');
  });

  it('describes constraints', () => {
    expect(constraintOf(def())).toEqual({ key: 'adminConfigSettings.constraint.range', params: { min: '1', max: '20', unit: 'drivers' } });
    expect(constraintOf(def({ valueType: 'ENUM', enumValues: ['A', 'B'] }))?.params).toEqual({ values: 'A, B' });
    expect(constraintOf(def({ valueType: 'BOOLEAN' }))).toBeNull();
  });
});
