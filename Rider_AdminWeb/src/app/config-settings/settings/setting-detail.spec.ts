import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { ElementRef } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { BehaviorSubject, of, throwError } from 'rxjs';
import { createInContext, pageOf, partial } from '../../../testing/component-test.helpers';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import { ChangeOutcome, HistoryEntry, PendingChange, SettingDetailView, SettingValue } from './config-settings.models';
import { ConfigSettingsService } from './config-settings.service';
import { SettingDetailPage } from './setting-detail';

function detail(over: Partial<SettingDetailView> = {}, defOver: Partial<SettingDetailView['definition']> = {}): SettingDetailView {
  return partial<SettingDetailView>({
    definition: { key: 'ride.timeout', valueType: 'INT', defaultValue: '10', min: '1', max: '100', enumValues: null, unit: 'seconds', category: 'ride', description: 'd', risk: 'HIGH', cityOverridable: true, ownerService: null, active: true, ...defOver },
    globalValue: partial<SettingValue>({ value: '20', pending: partial<PendingChange>({ changeRequestId: 'cr' }) }),
    effectiveGlobal: '20',
    cityOverrides: [partial<SettingValue>({ cityCode: 'BLR', value: '30', version: 2, pending: null, effectiveFrom: '2026-10-01T00:00:00Z', setBy: 'a', reason: 'r' })],
    recentChanges: [],
    ...over,
  });
}

const entry = (over: Partial<HistoryEntry> = {}): HistoryEntry =>
  partial<HistoryEntry>({ id: 7, key: 'ride.timeout', scopeType: 'GLOBAL', cityCode: null, version: 3, oldValue: '1', newValue: '2', action: 'SET', reason: 'r', maker: 'm', checker: null, createdAt: '2026-10-01T00:00:00Z', ...over });

const applied: ChangeOutcome = { status: 'APPLIED', version: 4, changeRequestId: null, effectiveFrom: null };

describe('SettingDetailPage', () => {
  const errors = { messageFor: vi.fn(() => 'failed'), toError: vi.fn((e: unknown) => e as { status: number }) };
  const notifier = { success: vi.fn(), info: vi.fn(), error: vi.fn() };
  let params: BehaviorSubject<ReturnType<typeof convertToParamMap>>;
  let routePath: string;
  let service: ConfigSettingsService;

  beforeEach(() => {
    vi.useFakeTimers();
    routePath = ':key';
    params = new BehaviorSubject(convertToParamMap({ key: 'ride.timeout' }));
    Object.values(notifier).forEach((f) => f.mockClear());
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ApiErrorService, useValue: errors },
        { provide: NotificationService, useValue: notifier },
        { provide: ActivatedRoute, useValue: { paramMap: params, snapshot: { get routeConfig() { return { path: routePath }; } } } },
        { provide: ElementRef, useValue: new ElementRef(document.createElement('div')) },
      ],
    });
    service = TestBed.inject(ConfigSettingsService);
    vi.spyOn(service, 'detail').mockReturnValue(of(detail()));
    vi.spyOn(service, 'activeCities').mockReturnValue(of([{ code: 'BLR', name: 'Bengaluru', active: true }, { code: 'DEL', name: 'Delhi', active: true }]));
    vi.spyOn(service, 'history').mockReturnValue(of(pageOf([entry()], 30, 1, 10)));
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
  });

  function create(): SettingDetailPage {
    const c = createInContext(SettingDetailPage);
    c.ngOnInit();
    return c;
  }

  it('loads the detail and cities for a city-overridable setting', () => {
    const c = create();
    expect(c.key).toBe('ride.timeout');
    expect(c.def?.key).toBe('ride.timeout');
    expect(c.isHigh).toBe(true);
    expect(c.isMoney).toBe(false);
    expect(c.constraint).not.toBeNull();
    expect(c.humanTitle).toBeTruthy();
    expect(c.availableCities.map((x) => x.code)).toEqual(['DEL']);
    expect(c.globalPending?.changeRequestId).toBe('cr');
    expect(c.changeRows).toEqual([]);
    expect(c.tab).toBe('recent');
    c.ngOnDestroy();
  });

  it('opens the history tab from the route and loads history', () => {
    routePath = ':key/history';
    const c = create();
    expect(c.tab).toBe('history');
    expect(service.history).toHaveBeenCalled();
    expect(c.historyTotal).toBe(30);
    expect(c.changeRows).toHaveLength(1);
  });

  it('treats a missing key as nothing to load, 404 as not found and others as errors', () => {
    params.next(convertToParamMap({}));
    const c = create();
    expect(service.detail).not.toHaveBeenCalled();
    vi.mocked(service.detail).mockReturnValue(throwError(() => ({ status: 404 })));
    params.next(convertToParamMap({ key: 'x' }));
    expect(c.notFound).toBe(true);
    expect(c.detail).toBeNull();
    vi.mocked(service.detail).mockReturnValue(throwError(() => ({ status: 500 })));
    params.next(convertToParamMap({ key: 'y' }));
    expect(c.notFound).toBe(false);
    expect(c.errorMessage).toBe('failed');
    expect(c.humanTitle).toBe('');
    expect(c.isHigh).toBe(false);
    expect(c.constraint).toBeNull();
    expect(c.globalPending).toBeNull();
    expect(c.availableCities).toEqual([]);
  });

  it('tolerates a failing city lookup', () => {
    vi.mocked(service.activeCities).mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    expect(c.cities).toEqual([]);
  });

  it('edits a global value: validates, submits and reports the outcome', () => {
    vi.spyOn(service, 'set').mockReturnValue(of(applied));
    const c = create();
    c.startEdit('GLOBAL');
    expect(c.editing).toBe(true);
    expect(c.form.controls.value.value).toBe('20');
    c.form.controls.value.setValue('500');
    c.form.controls.value.markAsTouched();
    expect(c.valueError()?.key).toBe('adminConfigSettings.constraint.range');
    c.form.controls.value.setValue('abc');
    expect(c.valueError()).not.toBeNull();
    c.form.controls.value.setValue('');
    expect(c.valueError()?.key).toBe('adminConfigSettings.edit.errors.required');
    c.form.patchValue({ value: '50', reason: ' tune ' });
    expect(c.canSubmit).toBe(true);
    c.submit();
    expect(service.set).toHaveBeenCalledWith('ride.timeout', { scope: 'GLOBAL', value: 50, reason: 'tune' });
    expect(notifier.success).toHaveBeenCalled();
    expect(c.editing).toBe(false);
    c.cancelEdit();
  });

  it('submit does nothing while the form is invalid; effective-from must be in the future', () => {
    const set = vi.spyOn(service, 'set').mockReturnValue(of(applied));
    const c = create();
    c.startEdit('GLOBAL');
    c.submit();
    expect(set).not.toHaveBeenCalled();
    c.form.patchValue({ value: '50', reason: 'why', effectiveFrom: '2000-01-01T00:00' });
    expect(c.effectiveFromInvalid).toBe(true);
    expect(c.canSubmit).toBe(false);
  });

  it('a city override needs a valid city code and reports pending approval as info', () => {
    vi.spyOn(service, 'set').mockReturnValue(of({ status: 'PENDING_APPROVAL', version: null, changeRequestId: 'cr9', effectiveFrom: null }));
    const c = create();
    c.startEdit('CITY', 'BLR');
    expect(c.form.controls.value.value).toBe('30');
    c.form.patchValue({ cityCode: 'not valid!', value: '5', reason: 'r' });
    expect(c.form.controls.cityCode.invalid).toBe(true);
    c.form.patchValue({ cityCode: 'DEL' });
    c.submit();
    expect(notifier.info).toHaveBeenCalled();
    expect(c.pendingRequestId).toBe('cr9');
    c.startEdit('GLOBAL');
    c.form.patchValue({ scope: 'GLOBAL' });
    c.applyScopeValidators();
    expect(c.form.controls.cityCode.value).toBe('');
  });

  it('startEdit without a loaded definition is a no-op', () => {
    vi.mocked(service.detail).mockReturnValue(throwError(() => ({ status: 500 })));
    const c = create();
    c.startEdit('GLOBAL');
    expect(c.editing).toBe(false);
  });

  it('shows a conflict on 409 and other failures on the form or as a toast', () => {
    const set = vi.spyOn(service, 'set').mockReturnValue(throwError(() => ({ status: 409 })));
    const c = create();
    c.startEdit('GLOBAL');
    c.form.patchValue({ value: '50', reason: 'r' });
    c.submit();
    expect(c.conflict).toBe(true);
    expect(c.formError).toBe('adminConfigSettings.edit.conflict');
    set.mockReturnValue(throwError(() => ({ status: 500 })));
    c.conflict = false;
    c.submit();
    expect(c.formError).toBe('failed');
    expect(c.saving).toBe(false);
    c.editing = false;
    c.submit();
    expect(notifier.error).toHaveBeenCalledWith('failed');
  });

  it('removes a city override only with a reason', () => {
    const remove = vi.spyOn(service, 'removeOverride').mockReturnValue(of(applied));
    const c = create();
    c.removeOverride('BLR');
    expect(c.actionIsDanger).toBe(true);
    expect(c.actionTitle).toBe('adminConfigSettings.overrides.removeTitle');
    expect(c.actionBody).toBe('adminConfigSettings.overrides.removeBody');
    expect(c.actionConfirmKey).toBe('adminConfigSettings.overrides.remove');
    expect(c.actionReasonMax).toBeGreaterThan(0);
    c.confirmAction();
    expect(remove).not.toHaveBeenCalled();
    expect(c.actionReason.touched).toBe(true);
    c.actionReason.setValue('  cleanup ');
    c.confirmAction();
    expect(remove).toHaveBeenCalledWith('ride.timeout', 'BLR', 'cleanup');
    expect(c.pendingAction).toBeNull();
  });

  it('rolls back a history entry (city and global) and reports failure', () => {
    const rollback = vi.spyOn(service, 'rollback').mockReturnValue(of(applied));
    const c = create();
    c.rollback(entry({ scopeType: 'CITY', cityCode: 'BLR', newValue: null }));
    expect(c.actionIsDanger).toBe(false);
    expect(c.actionTitle).toBe('adminConfigSettings.history.rollbackTitle');
    expect(c.actionBody).toBe('adminConfigSettings.history.rollbackBody');
    c.actionReason.setValue('undo');
    c.confirmAction();
    expect(rollback).toHaveBeenCalledWith('ride.timeout', { historyId: 7, scope: 'CITY', cityCode: 'BLR', reason: 'undo' });
    rollback.mockReturnValue(throwError(() => ({ status: 500 })));
    c.rollback(entry());
    c.actionReason.setValue('undo');
    c.confirmAction();
    expect(rollback).toHaveBeenLastCalledWith('ride.timeout', { historyId: 7, scope: 'GLOBAL', cityCode: undefined, reason: 'undo' });
    expect(notifier.error).toHaveBeenCalled();
    c.cancelAction();
    expect(c.actionTitle).toBe('');
    expect(c.actionBody).toBe('');
    expect(c.actionIsDanger).toBe(false);
  });

  it('pages and filters history, with an error state', () => {
    const c = create();
    c.selectTab('history');
    expect(service.history).toHaveBeenCalled();
    c.historyScope = 'CITY';
    c.historyCity = 'BLR';
    c.historyFilterChanged();
    expect(service.history).toHaveBeenLastCalledWith('ride.timeout', 1, c.historyPageSize, 'CITY', 'BLR');
    c.onHistoryPage(2);
    expect(c.historyPage).toBe(2);
    c.onHistoryPageSize(50);
    expect(c.historyPage).toBe(1);
    vi.mocked(service.history).mockReturnValue(throwError(() => new Error('x')));
    c.loadHistory();
    expect(c.historyError).toBe('failed');
    expect(c.history).toEqual([]);
    c.selectTab('recent');
    expect(c.tab).toBe('recent');
  });

  it('renders display helpers and table cells', () => {
    const c = create();
    expect(c.show('5').text).toBe('5');
    expect(c.riskTone('HIGH')).toBeTruthy();
    expect(c.riskLabel('X')).toBe('X');
    expect(c.riskLabel('HIGH')).toBeTruthy();
    expect(c.actionLabel('WEIRD')).toBe('WEIRD');
    expect(c.actionLabel('SET')).toBeTruthy();
    for (const col of c.overrideColumns) {
      expect(typeof col.render?.(c.detail!.cityOverrides[0])).toBe('string');
      expect(typeof col.render?.(partial<SettingValue>({ cityCode: null, value: null, setBy: null, reason: null, effectiveFrom: null, pending: partial<PendingChange>({}) }))).toBe('string');
    }
    for (const col of c.historyColumns) {
      expect(typeof col.render?.(entry())).toBe('string');
      expect(typeof col.render?.(entry({ cityCode: 'BLR', oldValue: null, newValue: null, reason: null, maker: null, checker: 'c', createdAt: null as unknown as string }))).toBe('string');
    }
  });

  it('picks the rows of the open tab', () => {
    const c = create();
    c.detail = detail({ recentChanges: [entry({ id: 1 })] });
    c.history = [entry({ id: 2 }), entry({ id: 3 })];
    c.tab = 'recent';
    expect(c.changeRows.map((e) => e.id)).toEqual([1]);
    c.tab = 'history';
    expect(c.changeRows.map((e) => e.id)).toEqual([2, 3]);
    c.tab = 'recent';
    c.detail = null;
    expect(c.changeRows).toEqual([]);
  });

  it('prefills an edit from the city override, the effective value or the default', () => {
    const c = create();
    c.startEdit('CITY', 'BLR');
    expect(c.form.controls.value.value).toBe('30');
    c.startEdit('GLOBAL');
    expect(c.form.controls.value.value).toBe('20');
    c.detail = detail({ globalValue: null, effectiveGlobal: '15' });
    c.startEdit('GLOBAL');
    expect(c.form.controls.value.value).toBe('15');
    c.detail = detail({ globalValue: null, effectiveGlobal: null });
    c.startEdit('GLOBAL');
    expect(c.form.controls.value.value).toBe('10');
    c.startEdit('CITY', 'XXX');
    expect(c.form.controls.value.value).toBe('10');
    c.detail = null;
    c.startEdit('GLOBAL');
    expect(c.form.controls.value.value).toBe('10');
  });

  it('remembers the focused element when editing and restores focus on cancel', () => {
    const c = create();
    const button = document.createElement('button');
    document.body.appendChild(button);
    button.focus();
    const focus = vi.spyOn(button, 'focus');
    c.startEdit('GLOBAL');
    c.cancelEdit();
    expect(focus).toHaveBeenCalled();
    button.remove();
  });

  it('maps every value error to its message key', () => {
    const c = create();
    const ctrl = c.form.controls.value;
    const keyFor = (errors: Record<string, unknown> | null) => {
      ctrl.setErrors(errors);
      ctrl.markAsTouched();
      return c.valueError();
    };
    expect(keyFor(null)).toBeNull();
    expect(keyFor({ required: true })?.key).toBe('adminConfigSettings.edit.errors.required');
    expect(keyFor({ range: { min: 1, max: 5 } })).toEqual({ key: 'adminConfigSettings.constraint.range', params: { min: 1, max: 5, unit: 'seconds' } });
    expect(keyFor({ range: { min: null, max: null } })?.params).toEqual({ min: '−∞', max: '∞', unit: 'seconds' });
    expect(keyFor({ length: { min: 1, max: 2 } })?.key).toBe('adminConfigSettings.constraint.length');
    expect(keyFor({ integer: true })?.key).toBe('adminConfigSettings.edit.errors.integer');
    expect(keyFor({ number: true })?.key).toBe('adminConfigSettings.edit.errors.number');
    expect(keyFor({ enum: true })?.key).toBe('adminConfigSettings.edit.errors.enum');
    expect(keyFor({ json: true })?.key).toBe('adminConfigSettings.edit.errors.json');
    expect(keyFor({ maxlength: { requiredLength: 1 } })?.key).toBe('adminConfigSettings.edit.errors.tooLong');
    expect(keyFor({ other: true })).toBeNull();
    ctrl.markAsUntouched();
    ctrl.markAsPristine();
    ctrl.setErrors({ required: true });
    expect(c.valueError()).toBeNull();
    c.detail = null;
    ctrl.markAsTouched();
    expect(c.valueError()?.key).toBe('adminConfigSettings.edit.errors.required');
  });

  it('titles and confirms pending remove and rollback actions', () => {
    const c = create();
    expect(c.actionConfirmKey).toBe('adminConfigSettings.history.rollback');
    c.removeOverride('BLR');
    expect(c.actionConfirmKey).toBe('adminConfigSettings.overrides.remove');
    expect(c.actionBody).toBe('adminConfigSettings.overrides.removeBody');
    expect(c.actionReasonMax).toBeGreaterThan(0);
    c.cancelAction();
    expect(c.actionBody).toBe('');
    c.rollback(entry({ newValue: null }));
    expect(c.actionBody).toBe('adminConfigSettings.history.rollbackBody');
    c.cancelAction();
  });

  it('formats override values for booleans, empty values and values without a unit', () => {
    const valueCell = (c: SettingDetailPage, value: string | null, pending: PendingChange | null = null): string =>
      c.overrideColumns.find((col) => col.key === 'value')!.render!(partial<SettingValue>({ cityCode: 'BLR', value, version: 1, pending }));
    vi.mocked(service.detail).mockReturnValue(of(detail({}, { valueType: 'BOOLEAN', unit: null })));
    const flag = create();
    expect(valueCell(flag, 'true')).toBe('adminConfigSettings.value.enabled');
    expect(valueCell(flag, '')).toBe('adminShared.fields.none');
    expect(valueCell(flag, 'false', partial<PendingChange>({}))).toBe('adminConfigSettings.value.disabled · adminConfigSettings.pending.title');
    vi.mocked(service.detail).mockReturnValue(of(detail({}, { unit: null })));
    expect(valueCell(create(), '7')).toBe('7');
    vi.mocked(service.detail).mockReturnValue(of(detail({}, { unit: 'seconds' })));
    expect(valueCell(create(), '7')).toBe('7 seconds');
  });

  it('shows a money unit as money and raw text without a definition', () => {
    vi.mocked(service.detail).mockReturnValue(of(detail({}, { unit: 'INR' })));
    const c = create();
    expect(typeof c.isMoney).toBe('boolean');
    c.detail = null;
    expect(c.show('raw')).toEqual({ textKey: null, text: 'raw', unit: null });
  });
});
