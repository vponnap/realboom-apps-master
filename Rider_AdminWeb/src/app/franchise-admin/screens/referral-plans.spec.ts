import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { buttonsLabelled, configureScreen, pageOf, scope, texts } from '../../../testing/franchise-admin.testing';
import { ReferralPlanRow, RuleListFilter } from '../franchise-admin.models';
import { ReferralPlansScreen } from './referral-plans';

const service = { listReferralPlans: vi.fn(), createReferralPlan: vi.fn(), updateReferralPlan: vi.fn() };
const notifier = { success: vi.fn(), error: vi.fn() };

const plan = (over: Partial<ReferralPlanRow> = {}): ReferralPlanRow => ({
  id: 'ref-1',
  scope: scope('PLATFORM'),
  rate: { valueType: 'PERCENTAGE', basisPoints: 500, fixedAmount: null, minAmount: { code: 'INR', value: 1 }, maxAmount: { code: 'INR', value: 50 } },
  levels: 1,
  maxReferralsPerMember: 10,
  ruleVersion: 1,
  effectiveFrom: '2026-01-01',
  effectiveTo: null,
  version: 2,
  ...over,
});

async function create(privileges = ['REFERRAL_PLAN_CREATE', 'REFERRAL_PLAN_UPDATE']) {
  await configureScreen(ReferralPlansScreen, service, privileges, notifier);
  const fixture = TestBed.createComponent(ReferralPlansScreen);
  const screen = fixture.componentInstance;
  screen.today.set('2026-10-31');
  fixture.detectChanges();
  return { fixture, screen, el: fixture.nativeElement as HTMLElement };
}

describe('ReferralPlansScreen', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    service.listReferralPlans.mockReturnValue(of(pageOf([
      plan(),
      plan({ id: 'ref-2', rate: { valueType: 'FIXED', basisPoints: null, fixedAmount: { code: 'INR', value: 25 }, minAmount: null, maxAmount: null }, maxReferralsPerMember: null, effectiveFrom: '2026-12-01' }),
    ])));
    service.createReferralPlan.mockReturnValue(of(plan()));
    service.updateReferralPlan.mockReturnValue(of(plan()));
  });

  it('lists the rate as a percentage or an amount', async () => {
    const { el } = await create();
    const rates = texts(el, 'tbody tr td:nth-child(2)');
    expect(rates[0]).toBe('5%');
    expect(rates[1]).toContain('25.00');
  });

  it('shows change actions only with the privilege', async () => {
    const full = await create();
    expect(buttonsLabelled(full.el, 'adminFranchise.referralPlans.add')).toHaveLength(1);
    expect(buttonsLabelled(full.el, 'adminFranchise.close.action')).toHaveLength(1);
    expect(buttonsLabelled(full.el, 'adminShared.buttons.edit')).toHaveLength(1);
    TestBed.resetTestingModule();
    const none = await create([]);
    expect(buttonsLabelled(none.el, 'adminFranchise.referralPlans.add')).toHaveLength(0);
    expect(buttonsLabelled(none.el, 'adminFranchise.close.action')).toHaveLength(0);
    expect(buttonsLabelled(none.el, 'adminFranchise.newVersion')).toHaveLength(0);
  });

  it('needs basis points for a percentage and an amount above zero for a fixed rate', async () => {
    const { screen, fixture } = await create();
    screen.openCreate();
    screen.period.patchValue({ effectiveFrom: '2026-11-01' });
    fixture.detectChanges();
    screen.submit();
    expect(service.createReferralPlan).not.toHaveBeenCalled();
    expect(screen.rate.errors).toEqual({ basisPoints: true });
    screen.rate.patchValue({ valueType: 'FIXED' });
    fixture.detectChanges();
    expect(screen.isFixed).toBe(true);
    expect(screen.rate.errors).toEqual({ fixedAmount: true });
  });

  it('creates a percentage plan and leaves out the fixed amount', async () => {
    const { screen } = await create();
    screen.openCreate();
    screen.scope.patchValue({ scopeLevel: 'VERTICAL', vertical: 'ride' });
    screen.period.patchValue({ effectiveFrom: '2026-11-01' });
    screen.rate.patchValue({ valueType: 'PERCENTAGE', basisPoints: 300, fixedAmount: '99', minAmount: '2', maxAmount: '20' });
    screen.form.patchValue({ maxReferralsPerMember: 5 });
    screen.submit();
    expect(service.createReferralPlan).toHaveBeenCalledWith({
      scopeLevel: 'VERTICAL', vertical: 'RIDE', effectiveFrom: '2026-11-01', valueType: 'PERCENTAGE', basisPoints: 300, minAmount: { code: 'INR', value: 2 }, maxAmount: { code: 'INR', value: 20 },
      maxReferralsPerMember: 5,
    });
  });

  it('creates a fixed plan without basis points or caps', async () => {
    const { screen } = await create();
    screen.openCreate();
    screen.period.patchValue({ effectiveFrom: '2026-11-01' });
    screen.rate.patchValue({ valueType: 'FIXED', basisPoints: 300, fixedAmount: '25', minAmount: '2' });
    screen.submit();
    expect(service.createReferralPlan).toHaveBeenCalledWith({ scopeLevel: 'PLATFORM', effectiveFrom: '2026-11-01', valueType: 'FIXED', fixedAmount: { code: 'INR', value: 25 } });
  });

  it('edits a plan that has not started with its lock version', async () => {
    const { screen } = await create();
    screen.openEdit(plan({ effectiveFrom: '2026-12-01', version: 9 }));
    expect(screen.rate.controls.minAmount.value).toBe('1');
    screen.submit();
    expect(service.updateReferralPlan).toHaveBeenCalledWith('ref-1', expect.objectContaining({ version: 9, valueType: 'PERCENTAGE', basisPoints: 500, maxReferralsPerMember: 10 }));
  });

  it('closes a plan in force by only changing its end day', async () => {
    const { screen } = await create();
    screen.openClose(plan());
    screen.closeDay.setValue('2026-12-31');
    screen.confirmClose();
    expect(service.updateReferralPlan).toHaveBeenCalledWith('ref-1', expect.objectContaining({ effectiveTo: '2026-12-31', effectiveFrom: '2026-01-01', version: 2 }));
  });

  it('starts blank after a row was opened', async () => {
    const { screen } = await create();
    screen.openNewVersion(plan());
    expect(screen.rate.controls.basisPoints.value).toBe(500);
    screen.openCreate();
    expect(screen.rate.controls.basisPoints.value).toBeNull();
    expect(screen.form.controls.maxReferralsPerMember.value).toBeNull();
  });

  describe('named plans', () => {
    const gold = plan({ id: 'ref-g', scope: scope('PLAN', { vertical: 'MATRIMONY', planCode: 'GOLD_REFERRAL' }), planName: 'Gold referral' });

    beforeEach(() => {
      service.listReferralPlans.mockImplementation((filter: RuleListFilter) =>
        of(filter.scopeLevel === 'PLAN' ? pageOf([gold]) : pageOf([plan(), gold])));
    });

    it('offers the named-plan level in the form and the filter and shows a plan by its name', async () => {
      const { screen, el } = await create();
      expect(screen.scopeLevels).toContain('PLAN');
      expect(screen.scopeText(gold)).toBe('Gold referral · MATRIMONY');
      expect(texts(el, 'tbody tr td:nth-child(1)')[1]).toContain('Gold referral');
      screen.filter.patchValue({ scopeLevel: 'PLAN' });
      screen.applyFilter();
      expect(service.listReferralPlans).toHaveBeenLastCalledWith(expect.objectContaining({ scopeLevel: 'PLAN' }), 0, 20);
    });

    it('creates a new named plan from its name, or a new version of a picked one by its code', async () => {
      const { screen } = await create();
      screen.openCreate();
      screen.scope.patchValue({ scopeLevel: 'PLAN', vertical: 'matrimony' });
      expect(screen.planItems()).toEqual([{ value: 'GOLD_REFERRAL', label: 'Gold referral (GOLD_REFERRAL)' }]);
      screen.period.patchValue({ effectiveFrom: '2026-11-01' });
      screen.rate.patchValue({ valueType: 'PERCENTAGE', basisPoints: 200 });
      screen.submit();
      expect(service.createReferralPlan).not.toHaveBeenCalled(); // neither a plan nor a name
      expect(screen.scope.errors).toEqual({ planRequired: true });

      screen.scope.patchValue({ planName: 'Silver referral' });
      screen.submit();
      expect(service.createReferralPlan).toHaveBeenLastCalledWith({
        scopeLevel: 'PLAN', vertical: 'MATRIMONY', planName: 'Silver referral', effectiveFrom: '2026-11-01', valueType: 'PERCENTAGE', basisPoints: 200,
      });

      screen.openCreate();
      screen.scope.patchValue({ scopeLevel: 'PLAN', vertical: 'MATRIMONY', planCode: 'GOLD_REFERRAL' });
      screen.period.patchValue({ effectiveFrom: '2026-12-01' });
      screen.rate.patchValue({ valueType: 'PERCENTAGE', basisPoints: 300 });
      screen.submit();
      expect(service.createReferralPlan).toHaveBeenLastCalledWith({
        scopeLevel: 'PLAN', vertical: 'MATRIMONY', planCode: 'GOLD_REFERRAL', effectiveFrom: '2026-12-01', valueType: 'PERCENTAGE', basisPoints: 300,
      });
    });
  });
});
