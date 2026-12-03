import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { PrivilegeStub, partial } from '../../../testing/component-test.helpers';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import { CITY_DISPATCH_SETTINGS } from '../city-settings.constants';
import { CitySettingRow } from '../city-settings.models';
import { PendingChange, SettingDefinition } from '../settings/config-settings.models';
import { ConfigSettingsService } from '../settings/config-settings.service';
import { CityView } from './cities.models';
import { CityDispatchSettings } from './city-dispatch-settings';
import { CityDispatchSettingsService } from './city-dispatch.service';

const defOf = (key: string) => CITY_DISPATCH_SETTINGS.find((d) => d.key === key)!;
const definition = (over: Partial<SettingDefinition>): SettingDefinition =>
  partial<SettingDefinition>({ valueType: 'DECIMAL', cityOverridable: true, active: true, risk: 'HIGH', unit: null, min: null, max: null, enumValues: null, ...over });
const row = (key: string, over: Partial<CitySettingRow> = {}): CitySettingRow => ({
  def: defOf(key),
  definition: definition({ key }),
  cityValue: null,
  effective: null,
  source: 'DEFAULT',
  pending: null,
  ...over,
});

const ROWS: CitySettingRow[] = [
  row('dispatch.searchRadiiKm', { definition: definition({ key: 'dispatch.searchRadiiKm', valueType: 'JSON' }), effective: '[2,4,6]', source: 'CITY' }),
  row('dispatch.searchRadiiKmByVehicleType', { definition: definition({ key: 'dispatch.searchRadiiKmByVehicleType', valueType: 'JSON' }), effective: '{"BIKE":[2,3]}', source: 'GLOBAL' }),
  row('dispatch.maxPickupDistanceKm', { effective: '8', definition: definition({ key: 'dispatch.maxPickupDistanceKm', unit: 'km', min: '1', max: '100' }) }),
  row('dispatch.restrictToCityDrivers', { definition: definition({ key: 'dispatch.restrictToCityDrivers', valueType: 'BOOLEAN' }), effective: 'false' }),
  row('ride.dropOutsideArea', { definition: definition({ key: 'ride.dropOutsideArea', valueType: 'ENUM', enumValues: ['ALLOW', 'BLOCK', 'ODD'] }), effective: 'BLOCK' }),
  row('dispatch.maxPickupEtaMinutes', { definition: null }),
  row('geo.nearbyDisplayRadiusKm', { definition: definition({ key: 'geo.nearbyDisplayRadiusKm', cityOverridable: false }), effective: '3', pending: partial<PendingChange>({ action: 'SET' }) }),
];

describe('CityDispatchSettings', () => {
  const service = { load: vi.fn(), save: vi.fn(), useGlobal: vi.fn() };
  const settings = { describeOutcome: vi.fn((o: { status: string }) => ({ key: `outcome.${o.status}`, params: {} })) };
  const errors = { messageFor: vi.fn(() => 'failed'), toError: vi.fn((e: unknown) => (e ?? {}) as { status?: number }) };
  const notifier = { success: vi.fn(), info: vi.fn(), error: vi.fn() };
  let access: PrivilegeStub;
  let fixture: ComponentFixture<CityDispatchSettings>;
  let c: CityDispatchSettings;

  const city = (over: Partial<CityView> = {}): CityView => partial<CityView>({ code: 'HYD', name: 'Hyderabad', tier: 'METRO', ...over });

  beforeEach(async () => {
    access = new PrivilegeStub(['CONFIG_SETTING_UPDATE', 'CONFIG_SETTING_OVERRIDE_DELETE']);
    service.load.mockReset().mockReturnValue(of(ROWS));
    service.save.mockReset().mockReturnValue(of({ status: 'APPLIED', version: 2, changeRequestId: null, effectiveFrom: null }));
    service.useGlobal.mockReset().mockReturnValue(of({ status: 'PENDING_APPROVAL', version: null, changeRequestId: 'cr-1', effectiveFrom: null }));
    Object.values(notifier).forEach((m) => m.mockClear());
    await TestBed.configureTestingModule({
      declarations: [CityDispatchSettings],
      imports: [CommonModule, FormsModule, ReactiveFormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: CityDispatchSettingsService, useValue: service },
        { provide: ConfigSettingsService, useValue: settings },
        { provide: ApiErrorService, useValue: errors },
        { provide: NotificationService, useValue: notifier },
        { provide: RouPrivilegeAccessService, useValue: access },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(CityDispatchSettings);
    c = fixture.componentInstance;
    fixture.componentRef.setInput('city', city());
    fixture.detectChanges();
  });

  const rowOf = (key: string) => c.rows().find((r) => r.def.key === key)!;
  const text = () => (fixture.nativeElement as HTMLElement).textContent ?? '';

  it('loads the city rows, groups them and shows values with their source', () => {
    expect(service.load).toHaveBeenCalledWith('HYD');
    expect(c.rowsOf('dispatch').length).toBeGreaterThan(0);
    expect(c.rowsOf('pricing')).toEqual([]);
    expect(c.valueText(rowOf('dispatch.searchRadiiKm'))).toBe('2 → 4 → 6 km');
    expect(c.valueText(rowOf('dispatch.searchRadiiKm'), 'x')).toBe('x');
    expect(c.valueText(rowOf('dispatch.searchRadiiKmByVehicleType'))).toBe('BIKE: 2 → 3');
    expect(c.valueText(rowOf('dispatch.searchRadiiKmByVehicleType'), '{}')).toBe('adminConfigCities.dispatch.noVehicleSteps');
    expect(c.valueText(rowOf('dispatch.maxPickupDistanceKm'))).toBe('8 km');
    expect(c.valueText(rowOf('dispatch.restrictToCityDrivers'))).toBe('adminConfigSettings.value.disabled');
    expect(c.valueText(rowOf('ride.dropOutsideArea'))).toBe('adminConfigCities.dropOutsideArea.BLOCK');
    expect(c.valueText(rowOf('ride.dropOutsideArea'), 'ODD')).toBe('ODD');
    expect(c.valueText(rowOf('dispatch.maxPickupEtaMinutes'))).toBe('adminShared.fields.none');
    expect(c.valueText(rowOf('dispatch.maxPickupEtaMinutes'), '5')).toBe('5');
    expect(c.valueText(rowOf('geo.nearbyDisplayRadiusKm'))).toBe('3');
    expect(c.sourceLabel(rowOf('dispatch.searchRadiiKm'))).toBe('adminConfigCities.source.CITY');
    expect(c.sourceLabel({ ...rowOf('dispatch.searchRadiiKm'), source: 'ODD' as 'CITY' })).toBe('ODD');
    expect(c.sourceTone(rowOf('dispatch.searchRadiiKm'))).toBe('info');
    expect(c.riskLabel('HIGH')).toBe('adminConfigSettings.risk.HIGH');
    expect(c.riskLabel('ODD')).toBe('ODD');
    expect(c.label(rowOf('dispatch.searchRadiiKm'))).toBe('adminConfigCities.settings.searchRadiiKm');
    expect(c.enumOptions(rowOf('ride.dropOutsideArea')).map((o) => o.label)).toEqual([
      'adminConfigCities.dropOutsideArea.ALLOW', 'adminConfigCities.dropOutsideArea.BLOCK', 'ODD',
    ]);
    expect(c.enumOptions(rowOf('dispatch.maxPickupEtaMinutes'))).toEqual([]);
    expect(c.maxPickupKm).toBe(8);
    expect(text()).toContain('adminConfigCities.dispatch.notInCatalogue');
    expect(text()).toContain('adminConfigCities.dispatch.notCityOverridable');
  });

  it('reports a load failure', () => {
    service.load.mockReturnValue(throwError(() => new Error('x')));
    c.load();
    expect(c.loadError()).toBe('failed');
  });

  it('edits radius steps with validation, the tier suggestion and a saved outcome', () => {
    const r = rowOf('dispatch.searchRadiiKm');
    c.startEdit(r);
    expect(c.isEditing(r)).toBe(true);
    expect(c.stepsDraft).toEqual(['2', '4', '6']);
    c.setStep(2, '10');
    expect(c.draftError(r)?.key).toBe('adminConfigCities.dispatch.errors.stepsAboveMax');
    c.setStep(2, '');
    expect(c.draftError(r)?.key).toBe('adminConfigCities.dispatch.errors.stepsNumber');
    c.removeStep(2);
    c.addStep();
    c.setStep(2, 'abc');
    expect(c.draftError(r)?.key).toBe('adminConfigCities.dispatch.errors.stepsNumber');
    c.applyTierSuggestion();
    expect(c.stepsDraft).toEqual(['2', '4', '6']);
    for (let i = 0; i < 6; i++) c.addStep();
    expect(c.stepsDraft).toHaveLength(6);
    c.applyTierSuggestion();
    // no reason yet: nothing is sent
    c.save(r);
    expect(service.save).not.toHaveBeenCalled();
    c.reasonControl.setValue('tune');
    c.save(r);
    expect(service.save).toHaveBeenCalledWith('dispatch.searchRadiiKm', 'HYD', [2, 4, 6], 'tune');
    expect(notifier.success).toHaveBeenCalledWith('outcome.APPLIED');
    expect(c.editingKey()).toBeNull();
    expect(service.load).toHaveBeenCalledTimes(2);
  });

  it('starts an empty steps editor with one blank step and offers no suggestion without a tier', () => {
    const r = { ...rowOf('dispatch.searchRadiiKm'), effective: null };
    c.startEdit(r);
    expect(c.stepsDraft).toEqual(['']);
    fixture.componentRef.setInput('city', city({ code: 'VJA', tier: null }));
    fixture.detectChanges();
    expect(c.editingKey()).toBeNull();
    expect(c.tierSuggestion).toBeNull();
    c.applyTierSuggestion();
    expect(c.stepsDraft).toEqual([]);
  });

  it('edits per-vehicle rows', () => {
    const r = rowOf('dispatch.searchRadiiKmByVehicleType');
    c.startEdit(r);
    expect(c.vehicleDraft).toEqual([{ vehicleType: 'BIKE', steps: '2, 3' }]);
    c.addVehicleRow();
    expect(c.draftError(r)?.key).toBe('adminConfigCities.dispatch.errors.vehicleRequired');
    c.setVehicleRow(1, 'vehicleType', 'AUTO');
    c.setVehicleRow(1, 'steps', '3, 5');
    expect(c.draftError(r)).toBeNull();
    c.removeVehicleRow(0);
    c.reasonControl.setValue('r');
    c.save(r);
    expect(service.save).toHaveBeenCalledWith('dispatch.searchRadiiKmByVehicleType', 'HYD', { AUTO: [3, 5] }, 'r');
  });

  it('edits plain values with the catalogue validators and maps their errors', () => {
    const r = rowOf('dispatch.maxPickupDistanceKm');
    c.startEdit(r);
    expect(c.valueControl.value).toBe('8');
    c.valueControl.setValue('');
    expect(c.draftError(r)?.key).toBe('adminConfigSettings.edit.errors.required');
    c.valueControl.setValue('500');
    expect(c.draftError(r)).toEqual({ key: 'adminConfigSettings.constraint.range', params: { min: 1, max: 100, unit: 'km' } });
    c.valueControl.setValue('x');
    expect(c.draftError(r)?.key).toBe('adminConfigSettings.edit.errors.number');
    c.valueControl.setValue('9.5');
    expect(c.draftError(r)).toBeNull();
    c.reasonControl.setValue('r');
    service.save.mockReturnValue(throwError(() => ({ status: 409 })));
    c.save(r);
    expect(c.formError()).toBe('adminConfigSettings.edit.conflict');
    service.save.mockReturnValue(throwError(() => ({ status: 500 })));
    c.save(r);
    expect(c.formError()).toBe('failed');
    expect(service.save).toHaveBeenLastCalledWith('dispatch.maxPickupDistanceKm', 'HYD', 9.5, 'r');

    const flag = rowOf('dispatch.restrictToCityDrivers');
    c.startEdit(flag);
    c.valueControl.setValue('maybe');
    expect(c.draftError(flag)?.key).toBe('adminConfigSettings.edit.errors.enum');
    c.cancelEdit();
    expect(c.editingKey()).toBeNull();
  });

  it('maps integer errors', () => {
    const r = { ...rowOf('dispatch.maxPickupDistanceKm'), definition: definition({ key: 'x', valueType: 'INT' }) };
    c.startEdit(r);
    c.valueControl.setValue('1.5');
    expect(c.draftError(r)?.key).toBe('adminConfigSettings.edit.errors.integer');
  });

  it('does not edit without the privilege, a catalogue entry or a city override allowance', () => {
    c.startEdit(rowOf('dispatch.maxPickupEtaMinutes'));
    c.startEdit(rowOf('geo.nearbyDisplayRadiusKm'));
    expect(c.editingKey()).toBeNull();
    expect(c.editable({ ...rowOf('dispatch.maxPickupDistanceKm'), definition: definition({ key: 'x', active: false }) })).toBe(false);
    access.grant([]);
    c.startEdit(rowOf('dispatch.maxPickupDistanceKm'));
    expect(c.editingKey()).toBeNull();
    expect(c.canUpdate).toBe(false);
  });

  it('shows the change buttons only with their privileges', () => {
    expect(text()).toContain('adminConfigCities.dispatch.setForCity');
    expect(text()).toContain('adminConfigCities.dispatch.useGlobal');
    access.grant(['CONFIG_SETTING_UPDATE']);
    fixture.detectChanges();
    expect(text()).not.toContain('adminConfigCities.dispatch.useGlobal');
    access.grant([]);
    fixture.detectChanges();
    expect(text()).not.toContain('adminConfigCities.dispatch.setForCity');
  });

  it('uses the global value after a reasoned confirmation and shows a pending approval', () => {
    c.askUseGlobal(rowOf('dispatch.maxPickupDistanceKm'));
    expect(c.resetRow()).toBeNull();
    c.askUseGlobal(rowOf('dispatch.searchRadiiKm'));
    expect(c.resetRow()?.def.key).toBe('dispatch.searchRadiiKm');
    fixture.detectChanges();
    expect(text()).toContain('adminConfigCities.dispatch.useGlobalTitle');
    c.confirmUseGlobal();
    expect(service.useGlobal).not.toHaveBeenCalled();
    c.resetReason.setValue('back to normal');
    c.confirmUseGlobal();
    expect(service.useGlobal).toHaveBeenCalledWith('dispatch.searchRadiiKm', 'HYD', 'back to normal');
    expect(notifier.info).toHaveBeenCalledWith('outcome.PENDING_APPROVAL');
    expect(c.pendingRequestId()).toBe('cr-1');
    fixture.detectChanges();
    expect(text()).toContain('cr-1');

    c.askUseGlobal(rowOf('dispatch.searchRadiiKm'));
    c.cancelUseGlobal();
    expect(c.resetRow()).toBeNull();
    c.askUseGlobal(rowOf('dispatch.searchRadiiKm'));
    c.resetReason.setValue('r');
    service.useGlobal.mockReturnValue(throwError(() => ({ status: 403 })));
    c.confirmUseGlobal();
    expect(notifier.error).toHaveBeenCalledWith('failed');
  });

  it('ignores a second save while one is running', () => {
    const r = rowOf('dispatch.maxPickupDistanceKm');
    c.startEdit(r);
    c.reasonControl.setValue('r');
    c.saving.set(true);
    c.save(r);
    expect(service.save).not.toHaveBeenCalled();
  });
});
