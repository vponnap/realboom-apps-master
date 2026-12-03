import { TestBed } from '@angular/core/testing';
import { firstValueFrom, of, throwError } from 'rxjs';
import { partial } from '../../../testing/component-test.helpers';
import { CITY_DISPATCH_SETTINGS } from '../city-settings.constants';
import { SettingDefinition, SettingDetailView } from '../settings/config-settings.models';
import { ConfigSettingsService } from '../settings/config-settings.service';
import { CityDispatchSettingsService } from './city-dispatch.service';

describe('CityDispatchSettingsService', () => {
  const settings = { detail: vi.fn(), set: vi.fn(), removeOverride: vi.fn() };
  let service: CityDispatchSettingsService;

  beforeEach(() => {
    settings.detail.mockReset();
    settings.set.mockReset().mockReturnValue(of({ status: 'APPLIED' }));
    settings.removeOverride.mockReset().mockReturnValue(of({ status: 'APPLIED' }));
    TestBed.configureTestingModule({ providers: [{ provide: ConfigSettingsService, useValue: settings }] });
    service = TestBed.inject(CityDispatchSettingsService);
  });

  it('loads one row per setting, a missing setting (404) as having no definition', async () => {
    settings.detail.mockImplementation((key: string) =>
      key === 'dispatch.maxPickupDistanceKm'
        ? throwError(() => ({ status: 404, message: 'nf' }))
        : of(partial<SettingDetailView>({ definition: partial<SettingDefinition>({ key, defaultValue: '1' }), globalValue: null, effectiveGlobal: null, cityOverrides: [] })),
    );
    const rows = await firstValueFrom(service.load('HYD'));
    expect(rows).toHaveLength(CITY_DISPATCH_SETTINGS.length);
    expect(rows.find((r) => r.def.key === 'dispatch.maxPickupDistanceKm')?.definition).toBeNull();
    expect(rows[0]).toMatchObject({ source: 'DEFAULT', effective: '1' });
  });

  it('fails the load on any other error', async () => {
    settings.detail.mockReturnValue(throwError(() => ({ status: 503 })));
    await expect(firstValueFrom(service.load('HYD'))).rejects.toEqual({ status: 503 });
    settings.detail.mockReturnValue(throwError(() => null));
    await expect(firstValueFrom(service.load('HYD'))).rejects.toBeNull();
  });

  it('sets a CITY-scope value and removes the override for "use global"', () => {
    service.save('dispatch.searchRadiiKm', ' hyd ', [2, 4], ' because ').subscribe();
    expect(settings.set).toHaveBeenCalledWith('dispatch.searchRadiiKm', { scope: 'CITY', cityCode: 'HYD', value: [2, 4], reason: 'because' });
    service.useGlobal('dispatch.searchRadiiKm', 'HYD', 'r').subscribe();
    expect(settings.removeOverride).toHaveBeenCalledWith('dispatch.searchRadiiKm', 'HYD', 'r');
  });
});
