import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { buttonsLabelled, configureScreen, pageOf, scope, texts } from '../../../testing/franchise-admin.testing';
import { CommissionPlanRow, RuleListFilter } from '../franchise-admin.models';
import { CommissionPlansScreen } from './commission-plans';
import { AppDialogService } from '../../shared/services/app-dialog-service';

const ALL = ['COMMISSION_PLAN_READ', 'COMMISSION_PLAN_CREATE', 'COMMISSION_PLAN_UPDATE'];
const service = { listCommissionPlans: vi.fn(), getCommissionPlan: vi.fn(), createCommissionPlan: vi.fn(), updateCommissionPlan: vi.fn(), listEventTypes: vi.fn(), applyDefaultCommissionPlans: vi.fn(),
  ruleSummary: vi.fn() };
const dialog = { confirm: vi.fn() };
const RIDE_EVENT = { code: 'RIDE_COMPLETED', applicationCode: 'BESTRIDE_RIDER_APP', description: 'A finished ride', locationBased: true, active: true, shared: true, version: 1 };
const notifier = { success: vi.fn(), error: vi.fn() };

const plan = (over: Partial<CommissionPlanRow> = {}): CommissionPlanRow => ({
  id: 'plan-1',
  scope: scope('VERTICAL', { vertical: 'RIDE' }),
  planVersion: 2,
  effectiveFrom: '2026-01-01',
  effectiveTo: null,
  gstRateBp: 1800,
  gstTreatment: 'INCLUSIVE',
  roundingMode: 'HALF_UP',
  remainderParty: 'OWNER',
  cashbackCondition: 'ALWAYS',
  unearnedCashbackParty: 'PLATFORM',
  agentMinBp: 1000,
  agentMaxBp: 2000,
  lines: [
    { party: 'MEMBER_CASHBACK', valueType: 'PERCENTAGE', basisPoints: 5000, fixedAmount: null, minAmount: null, maxAmount: null, active: true },
    { party: 'PLATFORM', valueType: 'PERCENTAGE', basisPoints: 1000, fixedAmount: null, minAmount: null, maxAmount: null, active: true },
    { party: 'OWNER', valueType: 'PERCENTAGE', basisPoints: 4000, fixedAmount: null, minAmount: null, maxAmount: null, active: true },
  ],
  version: 3,
  ...over,
});

async function create(privileges = ALL) {
  await configureScreen(CommissionPlansScreen, service, privileges, notifier, [{ provide: AppDialogService, useValue: dialog }]);
  const fixture = TestBed.createComponent(CommissionPlansScreen);
  const screen = fixture.componentInstance;
  screen.today.set('2026-10-31');
  fixture.detectChanges();
  return { fixture, screen, el: fixture.nativeElement as HTMLElement };
}

describe('CommissionPlansScreen', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    service.listCommissionPlans.mockReturnValue(of(pageOf([plan(), plan({ id: 'plan-2', effectiveFrom: '2026-12-01' })])));
    service.getCommissionPlan.mockReturnValue(of(plan()));
    service.createCommissionPlan.mockReturnValue(of(plan()));
    service.updateCommissionPlan.mockReturnValue(of(plan()));
    service.listEventTypes.mockReturnValue(of([RIDE_EVENT]));
    service.ruleSummary.mockReturnValue(of({ total: 2, inForce: 1, upcoming: 1, ended: 0 }));
  });

  it('reads the event type catalog for the event-type picker only with EVENT_TYPE_LIST', async () => {
    const withCatalog = await create([...ALL, 'EVENT_TYPE_LIST']);
    expect(service.listEventTypes).toHaveBeenCalledTimes(1);
    expect(withCatalog.screen.eventTypes()).toEqual([RIDE_EVENT]);
    TestBed.resetTestingModule();
    vi.clearAllMocks();
    const without = await create();
    expect(service.listEventTypes).not.toHaveBeenCalled();
    expect(without.screen.eventTypes()).toEqual([]);
  });

  it('keeps the form working with a typed code when the catalog cannot be read', async () => {
    service.listEventTypes.mockReturnValue(throwError(() => new Error('403')));
    const { screen } = await create([...ALL, 'EVENT_TYPE_LIST']);
    expect(screen.eventTypes()).toEqual([]);
    expect(notifier.error).not.toHaveBeenCalled();
  });

  it('lists plans with their version and number of lines', async () => {
    const { el, screen } = await create();
    expect(texts(el, 'tbody tr td:nth-child(2)')).toEqual(['2', '2']);
    expect(texts(el, 'tbody tr td:nth-child(4)')).toEqual(['3', '3']);
    expect(screen.rows()).toHaveLength(2);
  });

  it('wraps detail, edit, close and new version in their privileges', async () => {
    const full = await create();
    expect(buttonsLabelled(full.el, 'adminShared.buttons.view')).toHaveLength(2);
    expect(buttonsLabelled(full.el, 'adminShared.buttons.edit')).toHaveLength(1);
    expect(buttonsLabelled(full.el, 'adminFranchise.close.action')).toHaveLength(1);
    expect(buttonsLabelled(full.el, 'adminFranchise.newVersion')).toHaveLength(1);
    TestBed.resetTestingModule();
    const viewOnly = await create(['COMMISSION_PLAN_READ']);
    expect(buttonsLabelled(viewOnly.el, 'adminShared.buttons.view')).toHaveLength(2);
    expect(buttonsLabelled(viewOnly.el, 'adminFranchise.newVersion')).toHaveLength(0);
    expect(buttonsLabelled(viewOnly.el, 'adminFranchise.commissionPlans.add')).toHaveLength(0);
    TestBed.resetTestingModule();
    const listOnly = await create([]);
    expect(buttonsLabelled(listOnly.el, 'adminShared.buttons.view')).toHaveLength(0);
  });

  it('reads the detail of a plan from the server and shows its lines', async () => {
    const { screen, fixture, el } = await create();
    screen.viewDetail(screen.rows()[0]);
    fixture.detectChanges();
    expect(service.getCommissionPlan).toHaveBeenCalledWith('plan-1');
    expect(screen.detail()?.lines).toHaveLength(3);
    expect(el.querySelectorAll('#fa-plan-detail-title')).toHaveLength(1);
    expect(texts(el, 'section[aria-labelledby="fa-plan-detail-title"] tbody tr td:nth-child(2)')).toEqual(['50%', '10%', '40%']);
    screen.closeDetail();
    expect(screen.detail()).toBeNull();
  });

  it('shows a fixed line amount in the detail and drops the detail when it cannot be read', async () => {
    const fixed = plan({ lines: [{ party: 'PLATFORM', valueType: 'FIXED', basisPoints: null, fixedAmount: { code: 'INR', value: 25 }, minAmount: null, maxAmount: null, active: false }, plan().lines[2]] });
    service.getCommissionPlan.mockReturnValue(of(fixed));
    const { screen, fixture, el } = await create();
    screen.viewDetail(screen.rows()[0]);
    fixture.detectChanges();
    expect(texts(el, 'section[aria-labelledby="fa-plan-detail-title"] tbody tr td:nth-child(2)')[0]).toContain('25.00');
    service.getCommissionPlan.mockReturnValue(throwError(() => ({ status: 404, message: 'Plan not found', errorCode: 'NOT_FOUND' })));
    screen.viewDetail(screen.rows()[0]);
    expect(screen.detail()).toBeNull();
    expect(notifier.error).toHaveBeenCalledWith('Plan not found');
  });

  describe('lines editor', () => {
    it('shows the sum of the active percentage lines as a helper', async () => {
      const { screen, fixture, el } = await create();
      screen.openNewVersion(plan());
      fixture.detectChanges();
      expect(screen.lineSum()).toBe(10000);
      expect(el.querySelector('[data-testid="line-sum"]')?.classList.contains('fa-lines-total--off')).toBe(false);
      screen.lines.at(0).patchValue({ basisPoints: 4000 });
      fixture.detectChanges();
      expect(screen.lineSum()).toBe(9000);
      expect(el.querySelector('[data-testid="line-sum"]')?.classList.contains('fa-lines-total--off')).toBe(true);
      screen.lines.at(0).patchValue({ active: false });
      expect(screen.lineSum()).toBe(5000);
    });

    it('turns basis points into a plain percentage so 5 is not mistaken for 5%', async () => {
      const { screen } = await create();

      expect(screen.percent(5)).toBe('0.05%');
      expect(screen.percent(500)).toBe('5%');
      expect(screen.percent(10000)).toBe('100%');
      expect(screen.percent(125)).toBe('1.25%');
      expect(screen.percent('250')).toBe('2.5%');
      expect(screen.percent(0)).toBe('0%');
      expect(screen.percent('')).toBe('');
      expect(screen.percent(null)).toBe('');
      expect(screen.percent(undefined)).toBe('');
      expect(screen.percent(1.5)).toBe('');
    });

    it('echoes each share and the agent bounds as a percentage and explains basis points once', async () => {
      const { screen, fixture, el } = await create();
      screen.openCreate();
      screen.lines.at(0).patchValue({ valueType: 'PERCENTAGE', basisPoints: 5 });
      screen.form.patchValue({ agentMinBp: 500, agentMaxBp: 1500 });
      fixture.detectChanges();

      expect(el.querySelector('[data-testid="line-percent"]')).not.toBeNull();
      expect(el.querySelector('[data-testid="agent-min-percent"]')).not.toBeNull();
      expect(el.querySelector('[data-testid="agent-max-percent"]')).not.toBeNull();
      expect(el.querySelector('[data-testid="bp-help"]')).not.toBeNull();

      screen.lines.at(0).patchValue({ basisPoints: null });
      screen.form.patchValue({ agentMinBp: null, agentMaxBp: null });
      fixture.detectChanges();

      expect(el.querySelector('[data-testid="line-percent"]')).toBeNull();
      expect(el.querySelector('[data-testid="agent-min-percent"]')).toBeNull();
      expect(el.querySelector('[data-testid="agent-max-percent"]')).toBeNull();
      expect(el.querySelector('[data-testid="bp-help"]')).not.toBeNull();
    });

    it('adds lines with the next unused party up to 20 and removes down to 1', async () => {
      const { screen } = await create();
      screen.openCreate();
      expect(screen.lineGroups()).toHaveLength(1);
      screen.addLine();
      expect(screen.lines.at(1).controls.party.value).toBe('PLATFORM');
      screen.removeLine(0);
      screen.removeLine(0); // the last line stays
      expect(screen.lines.length).toBe(1);
      for (let i = 0; i < 30; i++) { screen.addLine(); }
      expect(screen.lines.length).toBe(20);
      expect(screen.isFixedLine(screen.lines.at(0))).toBe(false);
      screen.lines.at(0).patchValue({ valueType: 'FIXED' });
      expect(screen.isFixedLine(screen.lines.at(0))).toBe(true);
    });
  });

  describe('save', () => {
    it('does not send duplicate parties, a missing share or a referrer that is not zero', async () => {
      const { screen } = await create();
      screen.openCreate();
      screen.period.patchValue({ effectiveFrom: '2026-11-01' });
      screen.lines.at(0).patchValue({ party: 'OWNER', basisPoints: 5000 });
      screen.addLine();
      screen.lines.at(1).patchValue({ party: 'OWNER', basisPoints: 5000 });
      screen.submit();
      expect(screen.lines.errors).toEqual({ duplicateParty: true });
      expect(service.createCommissionPlan).not.toHaveBeenCalled();
      screen.lines.at(1).patchValue({ party: 'REFERRER', basisPoints: 100 });
      expect(screen.lines.at(1).errors).toEqual({ referrerZero: true });
      screen.lines.at(1).patchValue({ party: 'PLATFORM', basisPoints: null });
      screen.submit();
      expect(service.createCommissionPlan).not.toHaveBeenCalled();
    });

    it('refuses agent bounds the wrong way round', async () => {
      const { screen } = await create();
      screen.openCreate();
      screen.period.patchValue({ effectiveFrom: '2026-11-01' });
      screen.lines.at(0).patchValue({ basisPoints: 10000 });
      screen.form.patchValue({ agentMinBp: 2000, agentMaxBp: 1000 });
      screen.submit();
      expect(screen.form.errors).toEqual({ agentBounds: true });
      expect(service.createCommissionPlan).not.toHaveBeenCalled();
    });

    it('creates a plan with the contract request', async () => {
      const { screen } = await create();
      screen.openCreate();
      screen.scope.patchValue({ scopeLevel: 'VERTICAL', vertical: 'ride' });
      screen.period.patchValue({ effectiveFrom: '2026-11-01' });
      screen.form.patchValue({ gstTreatment: 'INCLUSIVE', gstRateBp: 1800, remainderParty: 'OWNER', agentMinBp: 1000, agentMaxBp: 2000 });
      expect(screen.gstApplies).toBe(true);
      screen.lines.at(0).patchValue({ party: 'OWNER', basisPoints: 9000 });
      screen.addLine();
      screen.lines.at(1).patchValue({ party: 'PLATFORM', valueType: 'FIXED', fixedAmount: '25.5' });
      screen.addLine();
      screen.lines.at(2).patchValue({ party: 'AGENT', basisPoints: 1000, minAmount: '1', maxAmount: '5', active: false });
      screen.submit();
      expect(service.createCommissionPlan).toHaveBeenCalledWith({
        scopeLevel: 'VERTICAL', vertical: 'RIDE', effectiveFrom: '2026-11-01', gstTreatment: 'INCLUSIVE', gstRateBp: 1800, roundingMode: 'HALF_UP',
        remainderParty: 'OWNER', cashbackCondition: 'ALWAYS', unearnedCashbackParty: 'PLATFORM', agentMinBp: 1000, agentMaxBp: 2000,
        lines: [
          { party: 'OWNER', valueType: 'PERCENTAGE', active: true, basisPoints: 9000 },
          { party: 'PLATFORM', valueType: 'FIXED', active: true, fixedAmount: { code: 'INR', value: 25.5 } },
          { party: 'AGENT', valueType: 'PERCENTAGE', active: false, basisPoints: 1000, minAmount: { code: 'INR', value: 1 }, maxAmount: { code: 'INR', value: 5 } },
        ],
      });
    });

    it('creates a plan for a place type and country with the contract request', async () => {
      const { screen, fixture, el } = await create();
      screen.openCreate();
      screen.scope.patchValue({ scopeLevel: 'PLACE_TYPE_VERTICAL', vertical: 'ride', placeType: 'TOWN', countryCode: 'in' });
      screen.period.patchValue({ effectiveFrom: '2026-11-01' });
      screen.lines.at(0).patchValue({ party: 'OWNER', basisPoints: 10000 });
      fixture.detectChanges();
      expect(el.querySelector('#fa-scope-place-type')).not.toBeNull();
      expect(el.querySelector('#fa-scope-country')).not.toBeNull();
      screen.submit();
      expect(service.createCommissionPlan).toHaveBeenCalledWith(expect.objectContaining({
        scopeLevel: 'PLACE_TYPE_VERTICAL', placeType: 'TOWN', countryCode: 'IN', vertical: 'RIDE', effectiveFrom: '2026-11-01',
      }));
    });

    it('does not send a place-type plan without its type', async () => {
      const { screen } = await create();
      screen.openCreate();
      screen.scope.patchValue({ scopeLevel: 'PLACE_TYPE_VERTICAL', vertical: 'RIDE' });
      screen.period.patchValue({ effectiveFrom: '2026-11-01' });
      screen.lines.at(0).patchValue({ basisPoints: 10000 });
      screen.submit();
      expect(screen.scope.errors).toEqual({ placeTypeRequired: true });
      expect(service.createCommissionPlan).not.toHaveBeenCalled();
    });

    it('offers the place-type level, shows the type of a plan and keeps it when a new version is started', async () => {
      const byType = plan({
        id: 'plan-t', scope: scope('PLACE_TYPE_VERTICAL', { vertical: 'RIDE', placeType: 'DISTRICT', countryCode: 'IN' }),
      });
      service.listCommissionPlans.mockReturnValue(of(pageOf([byType])));
      const { screen, fixture, el } = await create();
      expect(screen.scopeLevels).toContain('PLACE_TYPE_VERTICAL');
      expect(texts(el, 'tbody tr td:nth-child(1)')[0]).toContain('adminFranchise.enums.placeType.DISTRICT');
      expect(screen.scopeText(byType)).toBe('adminFranchise.enums.placeType.DISTRICT · IN · RIDE');
      screen.openNewVersion(byType);
      fixture.detectChanges();
      expect(screen.scope.getRawValue()).toMatchObject({ scopeLevel: 'PLACE_TYPE_VERTICAL', placeType: 'DISTRICT', countryCode: 'IN', vertical: 'RIDE' });
    });

    it('sends no GST rate when GST does not apply', async () => {
      const { screen } = await create();
      screen.openCreate();
      screen.period.patchValue({ effectiveFrom: '2026-11-01' });
      screen.lines.at(0).patchValue({ basisPoints: 10000 });
      screen.form.patchValue({ gstTreatment: 'NOT_APPLICABLE', gstRateBp: 1800 });
      expect(screen.gstApplies).toBe(false);
      screen.submit();
      expect(service.createCommissionPlan).toHaveBeenCalledWith(expect.not.objectContaining({ gstRateBp: expect.anything() }));
    });

    it('edits a plan that has not started with its lock version and its lines', async () => {
      const { screen } = await create();
      screen.openEdit(plan({ id: 'plan-2', effectiveFrom: '2026-12-01', version: 5 }));
      expect(screen.lines.length).toBe(3);
      expect(screen.form.controls.agentMaxBp.value).toBe(2000);
      screen.submit();
      expect(service.updateCommissionPlan).toHaveBeenCalledWith('plan-2', expect.objectContaining({ version: 5, effectiveFrom: '2026-12-01' }));
    });

    it('shows a plan without lines as one blank line to fill', async () => {
      const { screen } = await create();
      screen.openEdit(plan({ lines: [], effectiveFrom: '2026-12-01' }));
      expect(screen.lines.length).toBe(1);
    });

    it('closes a plan in force with the same lines and only the end day changed', async () => {
      const { screen } = await create();
      screen.openClose(plan());
      screen.closeDay.setValue('2026-11-30');
      screen.confirmClose();
      expect(service.updateCommissionPlan).toHaveBeenCalledWith('plan-1', expect.objectContaining({
        effectiveFrom: '2026-01-01', effectiveTo: '2026-11-30', version: 3,
        lines: [
          expect.objectContaining({ party: 'MEMBER_CASHBACK', basisPoints: 5000 }),
          expect.objectContaining({ party: 'PLATFORM', basisPoints: 1000 }),
          expect.objectContaining({ party: 'OWNER', basisPoints: 4000 }),
        ],
      }));
    });

    it('shows the server\'s sum-rule refusal as sent', async () => {
      service.createCommissionPlan.mockReturnValue(throwError(() => ({
        status: 400, errorCode: 'INVALID', message: 'The percentage lines of a plan must add up to 10000 basis points, they add up to 9000' })));
      const { screen } = await create();
      screen.openCreate();
      screen.period.patchValue({ effectiveFrom: '2026-11-01' });
      screen.lines.at(0).patchValue({ basisPoints: 9000 });
      screen.submit();
      expect(screen.formError()).toContain('add up to 10000');
    });

    it('resets to a blank plan when opened for a new one', async () => {
      const { screen } = await create();
      screen.openNewVersion(plan());
      screen.openCreate();
      expect(screen.lines.length).toBe(1);
      expect(screen.form.controls.agentMinBp.value).toBeNull();
      expect(screen.form.controls.roundingMode.value).toBe('HALF_UP');
    });
  });

  describe('named plans', () => {
    const gold = plan({ id: 'plan-g', scope: scope('PLAN', { vertical: 'RIDE', planCode: 'GOLD_COMMISSION' }), planName: 'Gold commission' });

    beforeEach(() => {
      service.listCommissionPlans.mockImplementation((filter: RuleListFilter) =>
        of(filter.scopeLevel === 'PLAN' ? pageOf([gold]) : pageOf([plan(), gold])));
    });

    it('offers the named-plan level next to the place-type level and shows a plan by its name', async () => {
      const { screen, el } = await create();
      expect(screen.scopeLevels).toContain('PLAN');
      expect(screen.scopeLevels).toContain('PLACE_TYPE_VERTICAL');
      expect(screen.scopeText(gold)).toBe('Gold commission · RIDE');
      expect(texts(el, 'tbody tr td:nth-child(1)')[1]).toContain('adminFranchise.enums.scope.PLAN');
    });

    it('creates a new named plan with its name and application only', async () => {
      const { screen } = await create();
      screen.openCreate();
      screen.scope.patchValue({ scopeLevel: 'PLAN', vertical: 'ride', planName: 'Silver commission', placeType: 'TOWN', countryCode: 'IN' });
      expect(service.listCommissionPlans).toHaveBeenLastCalledWith({ scopeLevel: 'PLAN', vertical: 'RIDE' }, 0, 100);
      expect(screen.planOptions()).toEqual([{ code: 'GOLD_COMMISSION', name: 'Gold commission' }]);
      screen.period.patchValue({ effectiveFrom: '2026-11-01' });
      screen.lines.at(0).patchValue({ party: 'OWNER', basisPoints: 10000 });
      screen.submit();
      const request = service.createCommissionPlan.mock.calls[0][0];
      expect(request).toEqual(expect.objectContaining({ scopeLevel: 'PLAN', vertical: 'RIDE', planName: 'Silver commission' }));
      for (const absent of ['franchiseId', 'cityCode', 'placeType', 'countryCode', 'planCode']) {
        expect(request, absent).not.toHaveProperty(absent);
      }
    });

    it('does not send a named plan without a plan or an application', async () => {
      const { screen } = await create();
      screen.openCreate();
      screen.scope.patchValue({ scopeLevel: 'PLAN' });
      screen.period.patchValue({ effectiveFrom: '2026-11-01' });
      screen.lines.at(0).patchValue({ party: 'OWNER', basisPoints: 10000 });
      screen.submit();
      expect(screen.scope.errors).toEqual({ planRequired: true, verticalRequired: true });
      expect(service.createCommissionPlan).not.toHaveBeenCalled();
    });

    it('starts a new version of a named plan with its code', async () => {
      const { screen } = await create();
      screen.openNewVersion({ ...gold, effectiveTo: '2026-11-30' });
      screen.submit();
      const request = service.createCommissionPlan.mock.calls[0][0];
      expect(request).toEqual(expect.objectContaining({ scopeLevel: 'PLAN', vertical: 'RIDE', planCode: 'GOLD_COMMISSION', effectiveFrom: '2026-12-01' }));
      expect(request).not.toHaveProperty('planName');
    });
  });

  describe('event type at every scope', () => {
    it('sends the event type of a franchise plan with its vertical', async () => {
      const { screen } = await create();
      screen.openCreate();
      screen.scope.patchValue({ scopeLevel: 'FRANCHISE', franchiseId: 'f-1', vertical: 'bestride_rider_app', eventType: ' driver_subscription ' });
      screen.period.patchValue({ effectiveFrom: '2026-11-01' });
      screen.lines.at(0).patchValue({ party: 'OWNER', basisPoints: 10000 });
      screen.submit();
      expect(service.createCommissionPlan.mock.calls[0][0]).toEqual(expect.objectContaining({
        scopeLevel: 'FRANCHISE', franchiseId: 'f-1', vertical: 'BESTRIDE_RIDER_APP', eventType: 'DRIVER_SUBSCRIPTION',
      }));
    });

    it('needs a vertical for a franchise plan of one event type', async () => {
      const { screen } = await create();
      screen.openCreate();
      screen.scope.patchValue({ scopeLevel: 'FRANCHISE', franchiseId: 'f-1', vertical: '', eventType: 'RIDE_COMPLETED' });
      screen.period.patchValue({ effectiveFrom: '2026-11-01' });
      screen.lines.at(0).patchValue({ party: 'OWNER', basisPoints: 10000 });
      screen.submit();
      expect(screen.scope.errors).toEqual({ verticalRequired: true });
      expect(service.createCommissionPlan).not.toHaveBeenCalled();
    });

    it('shows the event type as optional on a city scope and required on the event-type scope', async () => {
      const { screen, fixture, el } = await create([...ALL, 'EVENT_TYPE_LIST']);
      screen.openCreate();
      screen.scope.patchValue({ scopeLevel: 'CITY_VERTICAL', cityCode: 'VJW', vertical: 'BESTRIDE_RIDER_APP' });
      fixture.detectChanges();
      expect(el.querySelector('[data-testid="event-type-optional-hint"]')).not.toBeNull();
      screen.scope.patchValue({ scopeLevel: 'EVENT_TYPE_VERTICAL' });
      fixture.detectChanges();
      expect(el.querySelector('[data-testid="event-type-optional-hint"]')).toBeNull();
      screen.scope.patchValue({ scopeLevel: 'VERTICAL' });
      fixture.detectChanges();
      expect(el.querySelector('#fa-scope-event-type')).toBeNull();
    });
  });

  describe('apply default plans', () => {
    const results = [
      { scope: scope('EVENT_TYPE_VERTICAL', { vertical: 'BESTRIDE_RIDER_APP', eventType: 'DRIVER_SUBSCRIPTION' }), outcome: 'CREATED', planId: 'p-1' },
      { scope: scope('FRANCHISE', { franchiseId: 'f-1', vertical: 'BESTRIDE_RIDER_APP', eventType: 'RIDE_COMPLETED' }), outcome: 'EXISTING', planId: null },
      { scope: scope('FRANCHISE', { franchiseId: 'f-1', vertical: 'BESTRIDE_RIDER_APP', eventType: 'DRIVER_SUBSCRIPTION' }), outcome: 'CREATED', planId: 'p-2' },
    ];

    it('is offered only with COMMISSION_PLAN_DEFAULTS_CREATE', async () => {
      const without = await create();
      expect(without.el.querySelector('[data-testid="apply-default-plans"]')).toBeNull();
      TestBed.resetTestingModule();
      const withIt = await create([...ALL, 'COMMISSION_PLAN_DEFAULTS_CREATE']);
      expect(withIt.el.querySelector('[data-testid="apply-default-plans"]')).not.toBeNull();
    });

    it('applies the defaults after the confirmation, reports what was created and reloads the list', async () => {
      dialog.confirm.mockReturnValue(of(true));
      service.applyDefaultCommissionPlans.mockReturnValue(of(results));
      const { screen } = await create([...ALL, 'COMMISSION_PLAN_DEFAULTS_CREATE']);
      service.listCommissionPlans.mockClear();

      screen.applyDefaults();

      expect(dialog.confirm).toHaveBeenCalledWith(expect.objectContaining({ title: 'adminFranchise.commissionPlans.applyDefaultsTitle' }));
      expect(service.applyDefaultCommissionPlans).toHaveBeenCalledTimes(1);
      expect(notifier.success).toHaveBeenCalledWith('adminFranchise.commissionPlans.applyDefaultsDone');
      expect(service.listCommissionPlans).toHaveBeenCalled();
      expect(screen.applyingDefaults()).toBe(false);
    });

    it('does nothing when the confirmation is declined', async () => {
      dialog.confirm.mockReturnValue(of(false));
      const { screen } = await create([...ALL, 'COMMISSION_PLAN_DEFAULTS_CREATE']);
      screen.applyDefaults();
      expect(service.applyDefaultCommissionPlans).not.toHaveBeenCalled();
    });

    it('shows an error when the defaults cannot be applied', async () => {
      dialog.confirm.mockReturnValue(of(true));
      service.applyDefaultCommissionPlans.mockReturnValue(throwError(() => ({ status: 500 })));
      const { screen } = await create([...ALL, 'COMMISSION_PLAN_DEFAULTS_CREATE']);
      screen.applyDefaults();
      expect(notifier.error).toHaveBeenCalled();
      expect(screen.applyingDefaults()).toBe(false);
    });

    it('does not start a second run while one is going', async () => {
      const { screen } = await create([...ALL, 'COMMISSION_PLAN_DEFAULTS_CREATE']);
      screen.applyingDefaults.set(true);
      screen.applyDefaults();
      expect(dialog.confirm).not.toHaveBeenCalled();
    });
  });
});
