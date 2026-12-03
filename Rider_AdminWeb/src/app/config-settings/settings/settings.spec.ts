import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { Subject, of, throwError } from 'rxjs';
import { createInContext, partial } from '../../../testing/component-test.helpers';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { PendingChange, SettingSummary, SettingValue } from './config-settings.models';
import { ConfigSettingsService } from './config-settings.service';
import { SettingsList } from './settings';

function item(key: string, over: Partial<SettingSummary['definition']> = {}, rest: Partial<SettingSummary> = {}): SettingSummary {
  return partial<SettingSummary>({
    definition: { key, valueType: 'INT', defaultValue: '1', min: null, max: null, enumValues: null, unit: 'seconds', category: 'ride', description: 'desc', risk: 'LOW', cityOverridable: false, ownerService: null, active: true, ...over },
    globalValue: null,
    effectiveGlobal: '5',
    cityOverrideCount: 0,
    ...rest,
  });
}

describe('SettingsList', () => {
  const errors = { messageFor: vi.fn(() => 'failed') };
  const router = { navigate: vi.fn(() => Promise.resolve(true)) };
  let service: ConfigSettingsService;
  let list: ReturnType<typeof vi.spyOn>;

  beforeEach(() => {
    vi.useFakeTimers();
    router.navigate.mockClear();
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ApiErrorService, useValue: errors },
        { provide: Router, useValue: router },
        { provide: ActivatedRoute, useValue: {} },
      ],
    });
    service = TestBed.inject(ConfigSettingsService);
    list = vi.spyOn(service, 'listAll').mockReturnValue(
      of([
        item('ride.timeout', { risk: 'HIGH', cityOverridable: true }, { globalValue: partial<SettingValue>({ pending: partial<PendingChange>({ changeRequestId: 'cr1' }) }), cityOverrideCount: 2 }),
        item('fare.base', { category: 'fare' }),
      ]),
    );
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
  });

  function create(): SettingsList {
    const c = createInContext(SettingsList);
    c.ngOnInit();
    return c;
  }

  it('loads, groups by category and computes stats', () => {
    const c = create();
    expect(c.count).toBe(2);
    expect(c.groups.map((g) => g.category)).toEqual(['fare', 'ride']);
    expect(c.categories).toEqual(['fare', 'ride']);
    expect(c.stats).toEqual({ total: 2, high: 1, pending: 1, cityOverridable: 1 });
    expect(c.statCards.length).toBeGreaterThan(0);
    expect(c.loading).toBe(false);
    c.ngOnDestroy();
  });

  it('keeps the headline stats while filtering and clears filters', () => {
    const c = create();
    c.q = 'ride';
    expect(c.hasFilters).toBe(true);
    list.mockReturnValue(of([item('ride.timeout')]));
    c.load();
    expect(c.count).toBe(1);
    expect(c.stats.total).toBe(2);
    c.clearFilters();
    expect(c.hasFilters).toBe(false);
    expect(list).toHaveBeenLastCalledWith({ q: '', category: '', risk: '' });
    c.category = 'fare';
    expect(c.hasFilters).toBe(true);
  });

  it('debounces the search box', () => {
    const c = create();
    c.q = 'x';
    c.onSearch();
    c.onSearch();
    expect(list).toHaveBeenCalledTimes(1);
    vi.advanceTimersByTime(2000);
    expect(list).toHaveBeenCalledTimes(2);
    c.ngOnDestroy();
  });

  it('shows an error and empties the list when loading fails', () => {
    list.mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    expect(c.errorMessage).toBe('failed');
    expect(c.groups).toEqual([]);
    expect(c.count).toBe(0);
  });

  it('toggles groups, navigates to a setting and labels risk', () => {
    const c = create();
    c.toggle('ride');
    expect(c.collapsed.has('ride')).toBe(true);
    c.toggle('ride');
    expect(c.collapsed.has('ride')).toBe(false);
    c.open(c.groups[0].items[0]);
    expect(router.navigate).toHaveBeenCalledWith(['fare.base'], { relativeTo: expect.anything() });
    expect(c.riskLabel('UNKNOWN')).toBe('UNKNOWN');
    expect(c.riskLabel('HIGH')).toBeTruthy();
    expect(c.trackCategory(0, c.groups[0])).toBe('fare');
    expect(typeof c.title(c.groups[0].items[0])).toBe('string');
    expect(c.display(c.groups[0].items[0]).text).toBe('5');
  });

  it('ignores a stale response and a stale failure', () => {
    const first = new Subject<SettingSummary[]>();
    const second = new Subject<SettingSummary[]>();
    list.mockReturnValueOnce(first).mockReturnValueOnce(second);
    const c = createInContext(SettingsList);
    c.ngOnInit();
    c.load();
    first.next([item('stale.one')]);
    expect(c.count).toBe(0);
    first.error(new Error('late'));
    expect(c.errorMessage).toBe('');
    second.next([item('fresh.one')]);
    expect(c.count).toBe(1);
    const third = new Subject<SettingSummary[]>();
    const fourth = new Subject<SettingSummary[]>();
    list.mockReturnValueOnce(third).mockReturnValueOnce(fourth);
    c.load();
    c.load();
    third.error(new Error('late'));
    expect(c.errorMessage).toBe('');
    expect(c.count).toBe(1);
    c.ngOnDestroy();
  });

  it('keeps the category list while a category is chosen and skips the stats for filtered loads', () => {
    const c = create();
    c.category = 'ride';
    list.mockReturnValue(of([item('ride.timeout', { category: 'ride' })]));
    c.load();
    expect(c.categories).toEqual(['fare', 'ride']);
    expect(c.stats.total).toBe(2);
    c.ngOnDestroy();
  });

  it('renders boolean, unit-less and empty cells', () => {
    const c = create();
    const cell = (key: string, row: SettingSummary): string | undefined => c.columns.find((x) => x.key === key)?.render?.(row);
    const flag = item('f.on', { valueType: 'BOOLEAN', unit: null }, { effectiveGlobal: 'true' });
    expect(cell('effectiveGlobal', flag)).toBe('adminConfigSettings.value.enabled');
    expect(cell('effectiveGlobal', item('f.n', { unit: null }, { effectiveGlobal: '7' }))).toBe('7');
    expect(cell('definition.description', item('f.d', { description: null }))).toBe('');
    const withValue = item('f.v', {}, { globalValue: partial<SettingValue>({ pending: null }), cityOverrideCount: 3 });
    expect(cell('source', withValue)).toBe('adminConfigSettings.source.cities');
    const pendingOnly = item('f.p', {}, { globalValue: partial<SettingValue>({ pending: partial<PendingChange>({ changeRequestId: 'x' }) }) });
    expect(cell('source', pendingOnly)).toBe('adminConfigSettings.pending.awaitingApproval');
    expect(cell('source', item('f.c', {}, { cityOverrideCount: 1 }))).toBe('adminConfigSettings.source.cities');
    c.ngOnDestroy();
  });

  it('renders the table cells (value, source, risk)', () => {
    const c = create();
    const [ride, fare] = [c.groups[1].items[0], c.groups[0].items[0]];
    const cell = (key: string, row: SettingSummary): string | undefined => c.columns.find((x) => x.key === key)?.render?.(row);
    expect(cell('effectiveGlobal', fare)).toBe('5 seconds');
    expect(cell('effectiveGlobal', item('k', {}, { effectiveGlobal: null }))).toBe('adminShared.fields.none');
    expect(cell('source', ride)).toContain('adminConfigSettings.pending.awaitingApproval');
    expect(cell('source', ride)).toContain('adminConfigSettings.source.cities');
    expect(cell('source', fare)).toBe('adminConfigSettings.source.default');
    expect(cell('source', item('k', {}, { globalValue: partial<SettingValue>({ pending: partial<PendingChange>({ changeRequestId: null }) }) }))).toBe('adminConfigSettings.pending.scheduled');
    expect(cell('keyCode', fare)).toBe('fare.base');
    expect(cell('definition.description', fare)).toBe('desc');
    expect(cell('definition.risk', ride)).toBeTruthy();
    expect(cell('definition.key', ride)).toBeTruthy();
  });
});
