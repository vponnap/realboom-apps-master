import { TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { of, throwError } from 'rxjs';
import { PrivilegeStub } from '../../../testing/component-test.helpers';
import { buttonsLabelled, configureScreen, feeRow, pageOf, scope, texts } from '../../../testing/franchise-admin.testing';
import { FranchiseScopeFields } from '../components/franchise-scope-fields';
import { FranchiseScopeFilter } from '../components/franchise-scope-filter';
import { RULE_FORM_MODE_ROUTE_DATA, RULE_FORM_ROW_STATE, RULE_LIST_PATH_ROUTE_DATA } from '../franchise-admin.constants';
import { RuleListFilter } from '../franchise-admin.models';
import { RuleFormMode } from '../rule-screen.base';
import { FeeScheduleScreen } from './fee-schedule';

const ALL = ['FRANCHISE_FEE_SCHEDULE_CREATE', 'FRANCHISE_FEE_SCHEDULE_UPDATE'];
const service = { listFeeSchedules: vi.fn(), createFeeSchedule: vi.fn(), updateFeeSchedule: vi.fn(), getFeeSchedule: vi.fn() };
const notifier = { success: vi.fn(), error: vi.fn() };

const upcoming = feeRow({ id: 'up', effectiveFrom: '2026-12-01' });
const inForce = feeRow({ id: 'now', effectiveFrom: '2026-01-01', version: 4 });
const ended = feeRow({ id: 'old', effectiveFrom: '2025-01-01', effectiveTo: '2025-12-31' });

async function create(privileges = ALL) {
  const access = await configureScreen(FeeScheduleScreen, service, privileges, notifier);
  const fixture = TestBed.createComponent(FeeScheduleScreen);
  const screen = fixture.componentInstance;
  screen.today.set('2026-10-31');
  fixture.detectChanges();
  return { fixture, screen, el: fixture.nativeElement as HTMLElement, access };
}

/** The screen opened at its list route (mode null) or one of its form page routes, with the given row in history.state. */
async function createPage(mode: RuleFormMode | null, id: string | null = null, handed: unknown = undefined, privileges = ALL) {
  history.replaceState(handed === undefined ? null : { [RULE_FORM_ROW_STATE]: handed }, '');
  const parent = { snapshot: { data: {} } };
  const route = {
    parent,
    snapshot: {
      data: { [RULE_LIST_PATH_ROUTE_DATA]: 'fee-schedule', ...(mode ? { [RULE_FORM_MODE_ROUTE_DATA]: mode } : {}) },
      paramMap: convertToParamMap(id ? { id } : {}),
    },
  };
  await configureScreen(FeeScheduleScreen, service, privileges, notifier, [{ provide: ActivatedRoute, useValue: route }]);
  const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
  const fixture = TestBed.createComponent(FeeScheduleScreen);
  const screen = fixture.componentInstance;
  screen.today.set('2026-10-31');
  fixture.detectChanges();
  return { fixture, screen, el: fixture.nativeElement as HTMLElement, navigate, parent };
}

function fillValid(screen: FeeScheduleScreen): void {
  screen.scope.patchValue({ scopeLevel: 'CITY_VERTICAL', cityCode: 'blr', vertical: 'ride' });
  screen.period.patchValue({ effectiveFrom: '2026-11-01' });
  screen.terms.patchValue({ feeType: 'FIXED', fixedAmount: '100000.50', gstTreatment: 'INCLUSIVE' });
  screen.form.patchValue({ maxAgents: 25 });
}

describe('FeeScheduleScreen', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    service.listFeeSchedules.mockReturnValue(of(pageOf([upcoming, inForce, ended], 3)));
    service.createFeeSchedule.mockReturnValue(of(inForce));
    service.updateFeeSchedule.mockReturnValue(of(inForce));
  });

  describe('list', () => {
    it('loads the first page for an empty filter and shows each row with its phase', async () => {
      const { screen, el } = await create();
      expect(service.listFeeSchedules).toHaveBeenCalledWith(
        { scopeLevel: '', franchiseId: '', cityCode: '', vertical: '', activeOn: '' }, 0, 20);
      expect(screen.rows()).toHaveLength(3);
      expect(screen.total()).toBe(3);
      expect(el.querySelectorAll('tbody tr')).toHaveLength(3);
      expect(screen.rows().map((row) => screen.phaseOf(row))).toEqual(['UPCOMING', 'IN_FORCE', 'ENDED']);
      expect(texts(el, 'tbody tr td:nth-child(5)')).toEqual(['1', '1', '1']);
      expect(screen.phaseOf(inForce)).toBe('IN_FORCE');
      expect(screen.scopeText(inForce)).toBe('RIDE');
      expect(screen.enumLabel(screen.scopeKeys, 'VERTICAL')).toBe('adminFranchise.enums.scope.VERTICAL');
      expect(screen.enumLabel(screen.scopeKeys, 'NEW_LEVEL')).toBe('NEW_LEVEL'); // an unknown code is shown as it is
      expect(screen.enumLabel(screen.scopeKeys, null)).toBe('');
      expect(screen.bp(1800)).toBe('18%');
    });

    it('pages, changes the page size and filters from the first page', async () => {
      const { screen } = await create();
      screen.goToPage(3);
      expect(service.listFeeSchedules).toHaveBeenLastCalledWith(expect.anything(), 2, 20);
      screen.changePageSize(50);
      expect(screen.page()).toBe(1);
      expect(service.listFeeSchedules).toHaveBeenLastCalledWith(expect.anything(), 0, 50);
      screen.filter.patchValue({ scopeLevel: 'VERTICAL', vertical: 'ride' });
      screen.goToPage(2);
      screen.applyFilter();
      expect(screen.page()).toBe(1);
      expect(service.listFeeSchedules).toHaveBeenLastCalledWith(expect.objectContaining({ scopeLevel: 'VERTICAL', vertical: 'ride' }), 0, 50);
      screen.resetFilter();
      expect(screen.filter.getRawValue().scopeLevel).toBe('');
    });

    it('shows the load failure instead of rows', async () => {
      service.listFeeSchedules.mockReturnValue(throwError(() => ({ status: 503, message: '', errorCode: 'DOWNSTREAM_UNAVAILABLE' })));
      const { screen } = await create();
      expect(screen.rows()).toEqual([]);
      expect(screen.total()).toBe(0);
      expect(screen.loadError()).not.toBe('');
    });

    it('treats an empty answer as no rows', async () => {
      service.listFeeSchedules.mockReturnValue(of(null));
      const { screen } = await create();
      expect(screen.rows()).toEqual([]);
      expect(screen.total()).toBe(0);
    });

    it('shows an empty state with a hint, and the add button only to those who may add', async () => {
      service.listFeeSchedules.mockReturnValue(of(pageOf([], 0)));
      const withAdd = await create();
      const empty = withAdd.el.querySelector('.fa-empty') as HTMLElement;
      expect(empty.textContent).toContain('adminFranchise.feeSchedule.empty');
      expect(empty.textContent).toContain('adminFranchise.common.emptyHint');
      expect(empty.querySelectorAll('button')).toHaveLength(1);
      expect(withAdd.el.querySelector('.fa-table')).toBeNull();
      TestBed.resetTestingModule();
      const readOnly = await create([]);
      expect(readOnly.el.querySelector('.fa-empty button')).toBeNull();
    });
  });

  describe('privileges', () => {
    it('shows add, edit, close and new-version only to those who hold the privilege and only where the phase allows', async () => {
      const { el } = await create();
      expect(buttonsLabelled(el, 'adminFranchise.feeSchedule.add')).toHaveLength(1);
      expect(buttonsLabelled(el, 'adminShared.buttons.edit')).toHaveLength(1); // only the row that has not started
      expect(buttonsLabelled(el, 'adminFranchise.close.action')).toHaveLength(1); // only the row in force
      expect(buttonsLabelled(el, 'adminFranchise.newVersion')).toHaveLength(2); // in force and ended
    });

    it('hides every change action from a view-only user', async () => {
      const { el } = await create([]);
      expect(el.querySelectorAll('tbody tr')).toHaveLength(3);
      expect(buttonsLabelled(el, 'adminFranchise.feeSchedule.add')).toHaveLength(0);
      expect(buttonsLabelled(el, 'adminShared.buttons.edit')).toHaveLength(0);
      expect(buttonsLabelled(el, 'adminFranchise.close.action')).toHaveLength(0);
      expect(buttonsLabelled(el, 'adminFranchise.newVersion')).toHaveLength(0);
    });

    it('lets a user who may create but not update add and version rows only', async () => {
      const { el } = await create(['FRANCHISE_FEE_SCHEDULE_CREATE']);
      expect(buttonsLabelled(el, 'adminFranchise.feeSchedule.add')).toHaveLength(1);
      expect(buttonsLabelled(el, 'adminFranchise.newVersion')).toHaveLength(2);
      expect(buttonsLabelled(el, 'adminShared.buttons.edit')).toHaveLength(0);
      expect(buttonsLabelled(el, 'adminFranchise.close.action')).toHaveLength(0);
    });
  });

  describe('create', () => {
    it('does not send an invalid form and shows what is missing', async () => {
      const { screen, fixture } = await create();
      screen.openCreate();
      screen.submit();
      fixture.detectChanges();
      expect(service.createFeeSchedule).not.toHaveBeenCalled();
      expect(screen.formOpen()).toBe(true);
      expect(screen.form.invalid).toBe(true);
    });

    it('sends the contract request, then reloads and closes the form', async () => {
      const { screen, fixture } = await create();
      screen.openCreate();
      fixture.detectChanges();
      fillValid(screen);
      screen.submit();
      expect(service.createFeeSchedule).toHaveBeenCalledWith({
        scopeLevel: 'CITY_VERTICAL', cityCode: 'BLR', vertical: 'RIDE', effectiveFrom: '2026-11-01', maxAgents: 25,
        terms: { feeType: 'FIXED', fixedAmount: { code: 'INR', value: 100000.5 }, gstTreatment: 'INCLUSIVE' },
      });
      expect(notifier.success).toHaveBeenCalled();
      expect(screen.formOpen()).toBe(false);
      expect(service.listFeeSchedules).toHaveBeenCalledTimes(2);
    });

    it('sends the rule currency typed on the form, and the fee amounts in it', async () => {
      const { screen } = await create();
      screen.openCreate();
      fillValid(screen);
      screen.form.patchValue({ currency: 'usd' });
      screen.submit();
      const request = service.createFeeSchedule.mock.calls[0][0];
      expect(request.terms.fixedAmount).toEqual({ code: 'USD', value: 100000.5 });
      expect(request.currency).toBe('USD');
    });

    it('ignores a second submit while saving', async () => {
      const { screen } = await create();
      screen.openCreate();
      fillValid(screen);
      screen.saving.set(true);
      screen.submit();
      expect(service.createFeeSchedule).not.toHaveBeenCalled();
    });

    it('shows a conflict from the server as sent and keeps the form open', async () => {
      service.createFeeSchedule.mockReturnValue(throwError(() => ({
        status: 409, errorCode: 'CONFLICT', message: 'Another rule of the same scope is already in force during part of this period' })));
      const { screen, fixture } = await create();
      screen.openCreate();
      fillValid(screen);
      screen.submit();
      fixture.detectChanges();
      expect(screen.formError()).toBe('Another rule of the same scope is already in force during part of this period');
      expect(screen.formOpen()).toBe(true);
      expect(notifier.error).toHaveBeenCalled();
    });

    it('binds server field errors to the form controls', async () => {
      service.createFeeSchedule.mockReturnValue(throwError(() => ({
        status: 400, errorCode: 'VALIDATION_ERROR', message: 'Validation failed',
        fieldErrors: [{ field: 'terms.fixedAmount', message: 'must be above 0' }, { field: 'cityCode', message: 'unknown' }, { field: 'nothing.here', message: 'x' }],
      })));
      const { screen } = await create();
      screen.openCreate();
      fillValid(screen);
      screen.submit();
      expect(screen.terms.controls.fixedAmount.errors).toEqual({ server: 'must be above 0' });
      expect(screen.scope.controls.cityCode.errors).toEqual({ server: 'unknown' });
      expect(notifier.error).not.toHaveBeenCalled(); // shown next to the fields and in the form note
      expect(screen.formError()).toContain('terms.fixedAmount');
    });

    it('toasts an error that belongs to no field', async () => {
      service.createFeeSchedule.mockReturnValue(throwError(() => ({ status: 404, message: 'Franchise not found', errorCode: 'NOT_FOUND' })));
      const { screen } = await create();
      screen.openCreate();
      fillValid(screen);
      screen.submit();
      expect(notifier.error).toHaveBeenCalledWith('Franchise not found');
    });

    it('starts from a blank form each time and cancels without saving', async () => {
      const { screen } = await create();
      screen.openCreate();
      fillValid(screen);
      screen.cancelForm();
      expect(screen.formOpen()).toBe(false);
      screen.openCreate();
      expect(screen.mode()).toBe('create');
      expect(screen.scope.controls.scopeLevel.value).toBe('PLATFORM');
      expect(screen.terms.controls.fixedAmount.value).toBe('');
      expect(screen.form.controls.currency.value).toBe('INR');
      screen.saving.set(true);
      screen.cancelForm();
      expect(screen.formOpen()).toBe(true); // not while saving
    });
  });

  describe('edit, new version and close', () => {
    it('edits a row that has not started: its scope stays, the lock version is sent back', async () => {
      const { screen } = await create();
      screen.openEdit({ ...upcoming, version: 7, terms: { ...upcoming.terms, feeType: 'PERCENTAGE', fixedAmount: null, percentageBp: 500, percentageBase: 'GROSS_SUBSCRIPTION' } });
      expect(screen.mode()).toBe('edit');
      expect(screen.scope.disabled).toBe(true);
      expect(screen.terms.controls.percentageBp.value).toBe(500);
      expect(screen.form.controls.currency.value).toBe('INR');
      screen.period.patchValue({ effectiveFrom: '2026-12-15' });
      screen.submit();
      expect(service.updateFeeSchedule).toHaveBeenCalledWith('up', expect.objectContaining({
        scopeLevel: 'VERTICAL', vertical: 'RIDE', effectiveFrom: '2026-12-15', version: 7,
        terms: expect.objectContaining({ feeType: 'PERCENTAGE', percentageBp: 500, percentageBase: 'GROSS_SUBSCRIPTION' }),
      }));
      expect(service.createFeeSchedule).not.toHaveBeenCalled();
    });

    it('prefills a new version from the old row, starting the day after it ends', async () => {
      const { screen } = await create();
      screen.openNewVersion(ended);
      expect(screen.mode()).toBe('version');
      expect(screen.scope.enabled).toBe(true);
      expect(screen.period.getRawValue()).toEqual({ effectiveFrom: '2026-01-01', effectiveTo: '' });
      screen.openNewVersion({ ...inForce, effectiveTo: '2026-11-30' });
      expect(screen.period.getRawValue().effectiveFrom).toBe('2026-12-01');
      screen.openNewVersion(inForce);
      expect(screen.period.getRawValue().effectiveFrom).toBe('');
      screen.period.patchValue({ effectiveFrom: '2026-11-01' });
      screen.submit();
      expect(service.createFeeSchedule).toHaveBeenCalledWith(expect.not.objectContaining({ version: expect.anything() }));
    });

    it('closes a rule in force by sending the same values with only the end day changed', async () => {
      const { screen } = await create();
      screen.openClose(inForce);
      expect(screen.closing()).toBe(inForce);
      expect(screen.formOpen()).toBe(false);
      expect(screen.closeDay.value).toBe('2026-10-31'); // today by default
      screen.closeDay.setValue('2026-11-30');
      screen.confirmClose();
      expect(service.updateFeeSchedule).toHaveBeenCalledWith('now', {
        scopeLevel: 'VERTICAL', vertical: 'RIDE', effectiveFrom: '2026-01-01', effectiveTo: '2026-11-30', version: 4, maxAgents: 20,
        terms: { feeType: 'FIXED', fixedAmount: { code: 'INR', value: 100000 }, gstTreatment: 'INCLUSIVE', gstRateBp: 1800 },
      });
      expect(screen.closing()).toBeNull();
      expect(notifier.success).toHaveBeenCalled();
    });

    it('keeps an end day already set as the suggestion and refuses an empty one', async () => {
      const { screen } = await create();
      screen.openClose({ ...inForce, effectiveTo: '2026-12-31' });
      expect(screen.closeDay.value).toBe('2026-12-31');
      screen.closeDay.setValue('');
      screen.confirmClose();
      expect(service.updateFeeSchedule).not.toHaveBeenCalled();
      expect(screen.closeDay.invalid).toBe(true);
      screen.cancelClose();
      screen.confirmClose();
      expect(service.updateFeeSchedule).not.toHaveBeenCalled();
    });

    it('reloads the list when someone else changed the row (stale lock version)', async () => {
      service.updateFeeSchedule.mockReturnValue(throwError(() => ({
        status: 409, errorCode: 'CONFLICT', message: 'The fee schedule was changed by someone else; reload it and try again' })));
      const { screen } = await create();
      screen.openClose(inForce);
      screen.confirmClose();
      expect(notifier.error).toHaveBeenCalledWith('adminFranchise.common.staleReload');
      expect(screen.closing()).toBeNull();
      expect(service.listFeeSchedules).toHaveBeenCalledTimes(2);
    });

    it('shows a refusal to close a rule that has ended as sent', async () => {
      service.updateFeeSchedule.mockReturnValue(throwError(() => ({
        status: 409, errorCode: 'CONFLICT', message: 'This rule has ended and cannot be changed; add a new one' })));
      const { screen } = await create();
      screen.openClose(ended);
      screen.confirmClose();
      expect(notifier.error).toHaveBeenCalledWith('This rule has ended and cannot be changed; add a new one');
      expect(screen.closing()).not.toBeNull();
    });

    it('does not close twice at once', async () => {
      const { screen } = await create();
      screen.openClose(inForce);
      screen.saving.set(true);
      screen.confirmClose();
      expect(service.updateFeeSchedule).not.toHaveBeenCalled();
    });
  });

  describe('form on its own page', () => {
    afterEach(() => history.replaceState(null, ''));

    it('opens add, change and new version as pages of their own from the list, handing the row over', async () => {
      const { screen, navigate, parent } = await createPage(null);
      screen.goToCreate();
      expect(navigate).toHaveBeenLastCalledWith(['fee-schedule', 'new'], { relativeTo: parent });
      screen.goToEdit(upcoming);
      expect(navigate).toHaveBeenLastCalledWith(['fee-schedule', 'up', 'edit'], { relativeTo: parent, state: { [RULE_FORM_ROW_STATE]: upcoming } });
      screen.goToNewVersion(ended);
      expect(navigate).toHaveBeenLastCalledWith(['fee-schedule', 'old', 'new-version'], { relativeTo: parent, state: { [RULE_FORM_ROW_STATE]: ended } });
      expect(screen.formOpen()).toBe(false); // the list never opens the form in place
    });

    it('shows only the form with the page header on the add page, and does not read the list', async () => {
      const { screen, el } = await createPage('create');
      expect(screen.isFormPage).toBe(true);
      expect(screen.formOpen()).toBe(true);
      expect(screen.mode()).toBe('create');
      expect(service.listFeeSchedules).not.toHaveBeenCalled();
      expect(el.querySelector('app-franchise-form-header')).not.toBeNull();
      expect(el.querySelector('form')).not.toBeNull();
      expect(el.querySelector('app-franchise-scope-filter')).toBeNull();
      expect(el.querySelector('table')).toBeNull();
    });

    it('fills the change page from the handed-over row, with the scope fixed', async () => {
      const { screen } = await createPage('edit', 'up', { ...upcoming, version: 7 });
      expect(screen.mode()).toBe('edit');
      expect(screen.editing()?.id).toBe('up');
      expect(screen.scope.disabled).toBe(true);
      expect(screen.period.getRawValue().effectiveFrom).toBe('2026-12-01');
    });

    it('starts the new version page the day after the old row ends', async () => {
      const { screen } = await createPage('version', 'now', { ...inForce, effectiveTo: '2026-11-30' });
      expect(screen.mode()).toBe('version');
      expect(screen.period.getRawValue()).toEqual({ effectiveFrom: '2026-12-01', effectiveTo: '' });
    });

    it('goes back to the list when the page has no row and the user may not read one', async () => {
      const { screen, navigate, parent } = await createPage('edit', 'up');
      expect(navigate).toHaveBeenCalledWith(['fee-schedule'], { relativeTo: parent });
      expect(screen.formOpen()).toBe(false);
      expect(service.getFeeSchedule).not.toHaveBeenCalled();
    });

    it('reads the row by its id when the page is reloaded and the user may read it', async () => {
      service.getFeeSchedule.mockReturnValue(of({ ...upcoming, version: 9 }));
      const { screen, navigate } = await createPage('edit', 'up', undefined, [...ALL, 'FRANCHISE_FEE_SCHEDULE_READ']);

      expect(service.getFeeSchedule).toHaveBeenCalledWith('up');
      expect(screen.mode()).toBe('edit');
      expect(screen.editing()?.version).toBe(9);
      expect(screen.formOpen()).toBe(true);
      expect(navigate).not.toHaveBeenCalled();
    });

    it('goes back to the list with the reason when the reloaded row cannot be read', async () => {
      service.getFeeSchedule.mockReturnValue(throwError(() => ({ status: 404, message: 'Fee schedule not found: up' })));
      const { navigate, parent } = await createPage('version', 'up', undefined, [...ALL, 'FRANCHISE_FEE_SCHEDULE_READ']);

      expect(notifier.error).toHaveBeenCalled();
      expect(navigate).toHaveBeenCalledWith(['fee-schedule'], { relativeTo: parent });
    });

    it('never opens a rule in force for changing, even from a link', async () => {
      service.getFeeSchedule.mockReturnValue(of(inForce));
      const reloaded = await createPage('edit', 'now', undefined, [...ALL, 'FRANCHISE_FEE_SCHEDULE_READ']);
      expect(reloaded.screen.formOpen()).toBe(false);
      expect(reloaded.navigate).toHaveBeenCalledWith(['fee-schedule'], { relativeTo: reloaded.parent });

      TestBed.resetTestingModule();
      const handed = await createPage('edit', 'now', inForce);
      expect(handed.screen.formOpen()).toBe(false);
      expect(handed.navigate).toHaveBeenCalledWith(['fee-schedule'], { relativeTo: handed.parent });
    });

    it('goes back to the list when the handed-over row is not the one in the link', async () => {
      const { navigate, parent } = await createPage('version', 'up', ended);
      expect(navigate).toHaveBeenCalledWith(['fee-schedule'], { relativeTo: parent });
    });

    it('returns to the list after saving, without reloading a list it does not show', async () => {
      const { screen, navigate, parent } = await createPage('create');
      fillValid(screen);
      screen.submit();
      expect(service.createFeeSchedule).toHaveBeenCalled();
      expect(notifier.success).toHaveBeenCalled();
      expect(navigate).toHaveBeenCalledWith(['fee-schedule'], { relativeTo: parent });
      expect(service.listFeeSchedules).not.toHaveBeenCalled();
    });

    it('stays on the page with the error when the save fails, and returns to the list on cancel', async () => {
      service.createFeeSchedule.mockReturnValue(throwError(() => ({ status: 409, errorCode: 'CONFLICT', message: 'Overlaps another rule' })));
      const { screen, navigate, parent } = await createPage('create');
      fillValid(screen);
      screen.submit();
      expect(screen.formError()).toBe('Overlaps another rule');
      expect(navigate).not.toHaveBeenCalled();
      screen.cancelForm();
      expect(navigate).toHaveBeenCalledWith(['fee-schedule'], { relativeTo: parent });
    });

    it('returns to the list when someone else changed the row meanwhile', async () => {
      service.updateFeeSchedule.mockReturnValue(throwError(() => ({
        status: 409, errorCode: 'CONFLICT', message: 'The fee schedule was changed by someone else; reload it and try again' })));
      const { screen, navigate, parent } = await createPage('edit', 'up', upcoming);
      screen.submit();
      expect(notifier.error).toHaveBeenCalledWith('adminFranchise.common.staleReload');
      expect(navigate).toHaveBeenCalledWith(['fee-schedule'], { relativeTo: parent });
      expect(service.listFeeSchedules).not.toHaveBeenCalled();
    });
  });

  describe('named plans', () => {
    const goldScope = scope('PLAN', { vertical: 'RIDE', planCode: 'GOLD_FEE' });
    const goldOld = feeRow({ id: 'g1', scope: goldScope, planName: 'Gold fee', effectiveFrom: '2025-01-01', effectiveTo: '2025-12-31' });
    const goldNow = feeRow({ id: 'g2', scope: goldScope, planName: 'Gold fee', effectiveFrom: '2026-01-01', scheduleVersion: 2 });
    const silver = feeRow({ id: 's1', scope: scope('PLAN', { vertical: 'RIDE', planCode: 'SILVER_FEE' }), planName: null });

    beforeEach(() => {
      service.listFeeSchedules.mockImplementation((filter: RuleListFilter) =>
        of(filter.scopeLevel === 'PLAN' ? pageOf([goldNow, goldOld, silver]) : pageOf([upcoming, goldNow], 2)));
    });

    function choosePlanLevel(screen: FeeScheduleScreen): void {
      screen.scope.patchValue({ scopeLevel: 'PLAN', vertical: 'ride' });
      screen.period.patchValue({ effectiveFrom: '2026-11-01' });
      screen.terms.patchValue({ feeType: 'FIXED', fixedAmount: '5000', gstTreatment: 'NOT_APPLICABLE' });
    }

    it('offers the named-plan level in the form and in the list filter, right after the franchise', async () => {
      const { screen, fixture } = await create();
      expect(screen.scopeLevels).toContain('PLAN');
      expect(screen.scopeLevels.indexOf('PLAN')).toBe(screen.scopeLevels.indexOf('FRANCHISE') + 1);
      const filter = fixture.debugElement.query(By.directive(FranchiseScopeFilter)).componentInstance as FranchiseScopeFilter;
      expect(filter.levels).toContain('PLAN');
      screen.openCreate();
      fixture.detectChanges();
      const fields = fixture.debugElement.query(By.directive(FranchiseScopeFields)).componentInstance as FranchiseScopeFields;
      expect(fields.levels).toContain('PLAN');
    });

    it('shows a named plan row by its name, or its code when it has none', async () => {
      const { screen, el } = await create();
      expect(screen.enumLabel(screen.scopeKeys, 'PLAN')).toBe('adminFranchise.enums.scope.PLAN');
      expect(screen.scopeText(goldNow)).toBe('Gold fee · RIDE');
      expect(screen.scopeText(silver)).toBe('SILVER_FEE · RIDE');
      const scopeCells = texts(el, 'tbody tr td:nth-child(1)');
      expect(scopeCells[1]).toContain('adminFranchise.enums.scope.PLAN');
      expect(scopeCells[1]).toContain('Gold fee');
    });

    it('filters the list by the named-plan level', async () => {
      const { screen } = await create();
      screen.filter.patchValue({ scopeLevel: 'PLAN' });
      screen.applyFilter();
      expect(service.listFeeSchedules).toHaveBeenLastCalledWith(expect.objectContaining({ scopeLevel: 'PLAN' }), 0, 20);
    });

    it('reads the existing plans of the chosen application for the plan picker, one choice per plan', async () => {
      const { screen, fixture, el } = await create();
      screen.openCreate();
      screen.scope.patchValue({ scopeLevel: 'PLAN', vertical: 'ride' });
      expect(service.listFeeSchedules).toHaveBeenLastCalledWith({ scopeLevel: 'PLAN', vertical: 'RIDE' }, 0, 100);
      expect(screen.planOptions()).toEqual([{ code: 'GOLD_FEE', name: 'Gold fee' }, { code: 'SILVER_FEE', name: 'SILVER_FEE' }]);
      expect(screen.planItems()).toEqual([{ value: 'GOLD_FEE', label: 'Gold fee (GOLD_FEE)' }, { value: 'SILVER_FEE', label: 'SILVER_FEE' }]);
      expect(screen.planOptionsLoading()).toBe(false);
      fixture.detectChanges();
      expect(el.querySelector('#fa-scope-franchise')).toBeNull();
      expect(el.querySelector('#fa-scope-city')).toBeNull();
      expect(el.querySelector('#fa-scope-plan-name')).not.toBeNull();
      expect(el.querySelector('[data-testid="named-plan-hint"]')?.textContent).toContain('adminFranchise.plan.hint');

      const calls = service.listFeeSchedules.mock.calls.length;
      screen.scope.patchValue({ scopeLevel: 'VERTICAL' });
      expect(screen.planOptions()).toEqual([]);
      expect(service.listFeeSchedules).toHaveBeenCalledTimes(calls); // another level reads no plans
    });

    it('reads no plans before an application is chosen, nor while the form is closed', async () => {
      const { screen } = await create();
      const planReads = () => service.listFeeSchedules.mock.calls.filter(([filter]) => (filter as RuleListFilter).scopeLevel === 'PLAN').length;
      screen.openClose(goldNow);
      screen.closeDay.setValue('2026-11-30');
      screen.confirmClose(); // closing fills the form from the row without opening it
      expect(planReads()).toBe(0);
      screen.openCreate();
      screen.scope.patchValue({ scopeLevel: 'PLAN' });
      expect(planReads()).toBe(0);
      expect(screen.planOptions()).toEqual([]);
    });

    it('leaves the picker empty when the plans cannot be read, so a new plan can still be named', async () => {
      service.listFeeSchedules.mockImplementation((filter: RuleListFilter) =>
        filter.scopeLevel === 'PLAN' ? throwError(() => ({ status: 503, errorCode: 'DOWNSTREAM_UNAVAILABLE' })) : of(pageOf([upcoming])));
      const { screen } = await create();
      screen.openCreate();
      screen.scope.patchValue({ scopeLevel: 'PLAN', vertical: 'RIDE' });
      expect(screen.planOptions()).toEqual([]);
      expect(screen.planOptionsLoading()).toBe(false);
      expect(screen.loadError()).toBe(''); // the list is not affected
    });

    it('needs a plan name for a new plan and sends it with the application only', async () => {
      const { screen, fixture, el } = await create();
      screen.openCreate();
      choosePlanLevel(screen);
      screen.scope.patchValue({ franchiseId: 'f1', cityCode: 'blr' }); // left over from another level
      screen.submit();
      fixture.detectChanges();
      expect(service.createFeeSchedule).not.toHaveBeenCalled();
      expect(screen.scope.errors).toEqual({ planRequired: true });
      expect(el.textContent).toContain('adminFranchise.plan.required');

      screen.scope.patchValue({ planName: ' Gold fee ' });
      screen.submit();
      const request = service.createFeeSchedule.mock.calls[0][0];
      expect(request).toEqual(expect.objectContaining({ scopeLevel: 'PLAN', vertical: 'RIDE', planName: 'Gold fee', effectiveFrom: '2026-11-01' }));
      for (const absent of ['franchiseId', 'cityCode', 'placeType', 'countryCode', 'planCode']) {
        expect(request, absent).not.toHaveProperty(absent);
      }
    });

    it('adds a new version of an existing plan by its code, without renaming it', async () => {
      const { screen, fixture, el } = await create();
      screen.openNewVersion(goldOld);
      expect(screen.scope.getRawValue()).toMatchObject({ scopeLevel: 'PLAN', vertical: 'RIDE', planCode: 'GOLD_FEE', planName: '' });
      expect(screen.planOptions().map((plan) => plan.code)).toContain('GOLD_FEE');
      fixture.detectChanges();
      expect(el.textContent).toContain('adminFranchise.plan.rename');
      screen.submit();
      const request = service.createFeeSchedule.mock.calls[0][0];
      expect(request).toEqual(expect.objectContaining({ scopeLevel: 'PLAN', vertical: 'RIDE', planCode: 'GOLD_FEE', effectiveFrom: '2026-01-01' }));
      expect(request).not.toHaveProperty('planName');
    });

    it('renames the picked plan when a name is typed', async () => {
      const { screen } = await create();
      screen.openNewVersion(goldOld);
      screen.scope.patchValue({ planName: 'Gold fee 2026' });
      screen.submit();
      expect(service.createFeeSchedule).toHaveBeenCalledWith(expect.objectContaining({ scopeLevel: 'PLAN', planCode: 'GOLD_FEE', planName: 'Gold fee 2026' }));
    });

    it('keeps the plan of the row offered when the read did not return it', async () => {
      service.listFeeSchedules.mockImplementation((filter: RuleListFilter) => of(filter.scopeLevel === 'PLAN' ? pageOf([]) : pageOf([goldOld])));
      const { screen } = await create();
      screen.openNewVersion(goldOld);
      expect(screen.planOptions()).toEqual([{ code: 'GOLD_FEE', name: 'Gold fee' }]);
    });

    it('closes a named plan in force with its code and no new name', async () => {
      const { screen } = await create();
      screen.openClose(goldNow);
      screen.closeDay.setValue('2026-11-30');
      screen.confirmClose();
      const request = service.updateFeeSchedule.mock.calls[0][1];
      expect(request).toEqual(expect.objectContaining({ scopeLevel: 'PLAN', vertical: 'RIDE', planCode: 'GOLD_FEE', effectiveTo: '2026-11-30' }));
      expect(request).not.toHaveProperty('planName');
    });
  });

  it('renders percentage fees with their base and caps', async () => {
    service.listFeeSchedules.mockReturnValue(of(pageOf([feeRow({
      terms: { feeType: 'PERCENTAGE', fixedAmount: null, percentageBp: 250, percentageBase: 'FRANCHISE_FEE', minAmount: { code: 'INR', value: 10 }, maxAmount: { code: 'INR', value: 500 }, gstTreatment: 'NOT_APPLICABLE', gstRateBp: null },
      maxMembers: 100,
    })])));
    const { el } = await create();
    const cell = texts(el, 'tbody tr td:nth-child(2)')[0];
    expect(cell).toContain('2.5%');
    expect(cell).toContain('adminFranchise.enums.base.FRANCHISE_FEE');
  });

  it('is a PrivilegeStub-driven screen: granting later shows the add button', async () => {
    const { access, fixture, el } = await create([]);
    expect(buttonsLabelled(el, 'adminFranchise.feeSchedule.add')).toHaveLength(0);
    (access as PrivilegeStub).grant(ALL);
    fixture.detectChanges();
    expect(buttonsLabelled(el, 'adminFranchise.feeSchedule.add')).toHaveLength(1);
  });
});
