import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { configureScreen, feeRow, scope } from '../../../testing/franchise-admin.testing';
import { RuleResolution } from '../franchise-admin.models';
import { ConfigCitiesService } from '../../config-settings/cities/cities.service';
import { RuleResolverScreen } from './rule-resolver';

const service = { resolve: vi.fn() };
const notifier = { success: vi.fn(), error: vi.fn() };
const cities = { list: vi.fn() };

async function create() {
  await configureScreen(RuleResolverScreen, service, ['FRANCHISE_RULE_RESOLVE_READ'], notifier, [{ provide: ConfigCitiesService, useValue: cities }]);
  const fixture = TestBed.createComponent(RuleResolverScreen);
  fixture.detectChanges();
  return { fixture, screen: fixture.componentInstance, el: fixture.nativeElement as HTMLElement };
}

const found = (resolution: Partial<RuleResolution>): RuleResolution => ({
  kind: 'FEE_SCHEDULE', date: '2026-10-31', scope: scope('VERTICAL', { vertical: 'RIDE' }), rule: feeRow(), ...resolution,
});

describe('RuleResolverScreen', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    cities.list.mockReturnValue(of([{ code: 'BLR', name: 'Bengaluru', active: true }]));
  });

  it('offers the active cities by name and code', async () => {
    const { screen } = await create();
    expect(cities.list).toHaveBeenCalledWith(true);
    expect(screen.cities().map((c) => c.code)).toEqual(['BLR']);
  });

  it('shows no city list when the cities cannot be read, so the control stays a text box', async () => {
    cities.list.mockReturnValue(throwError(() => new Error('no access')));
    const { screen } = await create();
    expect(screen.cities()).toEqual([]);
  });

  it('uses the franchise picker and the city list instead of free-text boxes', async () => {
    const { el } = await create();
    expect(el.querySelector('app-franchise-picker')).not.toBeNull();
    expect(el.querySelector('input[formcontrolname="franchiseId"]')).toBeNull();
    expect(el.querySelector('input[formcontrolname="cityCode"]')).toBeNull();
  });

  it('asks for the kind, the scope parts typed and the day', async () => {
    service.resolve.mockReturnValue(of(found({})));
    const { screen } = await create();
    screen.form.patchValue({ kind: 'COMMISSION_PLAN', franchiseId: ' f1 ', cityCode: 'blr', vertical: 'ride', date: '2026-10-01' });
    screen.resolve();
    expect(service.resolve).toHaveBeenCalledWith({ kind: 'COMMISSION_PLAN', franchiseId: 'f1', cityCode: 'BLR', vertical: 'RIDE', date: '2026-10-01' });
  });

  it('simulates a place type only for a commission plan and only when one is chosen', async () => {
    service.resolve.mockReturnValue(of(found({})));
    const { screen } = await create();
    screen.form.patchValue({ kind: 'COMMISSION_PLAN', placeType: 'CITY', countryCode: ' in ', date: '' });
    screen.resolve();
    expect(service.resolve).toHaveBeenLastCalledWith({ kind: 'COMMISSION_PLAN', placeType: 'CITY', countryCode: 'IN' });
    screen.form.patchValue({ countryCode: '' });
    screen.resolve();
    expect(service.resolve).toHaveBeenLastCalledWith({ kind: 'COMMISSION_PLAN', placeType: 'CITY' });
    screen.form.patchValue({ kind: 'FEE_SCHEDULE' });
    screen.resolve();
    expect(service.resolve).toHaveBeenLastCalledWith({ kind: 'FEE_SCHEDULE' });
    screen.form.patchValue({ kind: 'COMMISSION_PLAN', placeType: '', countryCode: 'IN' });
    screen.resolve();
    expect(service.resolve).toHaveBeenLastCalledWith({ kind: 'COMMISSION_PLAN' });
    screen.form.patchValue({ placeType: 'CITY', countryCode: 'IND' });
    service.resolve.mockClear();
    screen.resolve();
    expect(service.resolve).not.toHaveBeenCalled();
  });

  describe('place-type tier', () => {
    const planRow = (id: string, over = {}) => ({
      id, scope: scope('VERTICAL', { vertical: 'RIDE' }), planVersion: 1, effectiveFrom: '2026-01-01', effectiveTo: null, version: 0, gstRateBp: null,
      gstTreatment: 'NOT_APPLICABLE' as const, roundingMode: 'HALF_UP' as const, remainderParty: 'OWNER' as const, cashbackCondition: 'ALWAYS' as const,
      unearnedCashbackParty: 'PLATFORM' as const, agentMinBp: null, agentMaxBp: null, lines: [], ...over,
    });
    const tierScope = scope('PLACE_TYPE_VERTICAL', { vertical: 'RIDE', placeType: 'CITY', countryCode: 'IN' });

    it('shows nothing about the tier for a rule that has none', async () => {
      service.resolve.mockReturnValue(of(found({})));
      const { screen, fixture, el } = await create();
      screen.resolve();
      fixture.detectChanges();
      expect(el.querySelector('[data-testid="tier-info"]')).toBeNull();
    });

    it('in shadow mode shows the applied plan and, apart, the plan the place type would pick', async () => {
      service.resolve.mockReturnValue(of(found({
        kind: 'COMMISSION_PLAN', rule: planRow('plan-vertical'), tierMode: 'SHADOW', tierScope, tierRule: planRow('plan-city', { scope: tierScope }),
      })));
      const { screen, fixture, el } = await create();
      screen.resolve();
      fixture.detectChanges();
      const tier = el.querySelector('[data-testid="tier-info"]')?.textContent ?? '';
      expect(screen.tierMatched()).toBe(true);
      expect(screen.appliedByTier()).toBe(false);
      expect(tier).toContain('adminFranchise.resolver.tierShadow');
      expect(tier).not.toContain('adminFranchise.resolver.tierApplied');
      expect(screen.tierScopeText()).toBe('adminFranchise.enums.placeType.CITY · IN · RIDE');
      expect(screen.plan()?.id).toBe('plan-vertical');
    });

    it('with the tier on says the plan applied was matched by place type', async () => {
      service.resolve.mockReturnValue(of(found({
        kind: 'COMMISSION_PLAN', scope: tierScope, rule: planRow('plan-city', { scope: tierScope }), tierMode: 'ON', tierScope,
        tierRule: planRow('plan-city', { scope: tierScope }),
      })));
      const { screen, fixture, el } = await create();
      screen.resolve();
      fixture.detectChanges();
      const tier = el.querySelector('[data-testid="tier-info"]')?.textContent ?? '';
      expect(screen.appliedByTier()).toBe(true);
      expect(tier).toContain('adminFranchise.resolver.tierApplied');
      expect(screen.scopeText()).toBe('adminFranchise.enums.placeType.CITY · IN · RIDE');
    });

    it('says when no plan is set for the place type and when the lookup found nothing', async () => {
      service.resolve.mockReturnValue(of(found({
        kind: 'COMMISSION_PLAN', rule: planRow('plan-vertical'), tierMode: 'SHADOW', tierScope: scope('VERTICAL', { vertical: 'RIDE' }),
        tierRule: planRow('plan-vertical'),
      })));
      const first = await create();
      first.screen.resolve();
      first.fixture.detectChanges();
      expect(first.screen.tierMatched()).toBe(false);
      expect(first.el.querySelector('[data-testid="tier-info"]')?.textContent).toContain('adminFranchise.resolver.tierNotMatched');
      TestBed.resetTestingModule();
      service.resolve.mockReturnValue(of(found({ kind: 'COMMISSION_PLAN', rule: planRow('plan-vertical'), tierMode: 'SHADOW', tierScope: null, tierRule: null })));
      const second = await create();
      second.screen.resolve();
      second.fixture.detectChanges();
      expect(second.el.querySelector('[data-testid="tier-info"]')?.textContent).toContain('adminFranchise.resolver.tierNone');
    });
  });

  it('leaves out what is blank and does not ask with a bad day or code', async () => {
    service.resolve.mockReturnValue(of(found({})));
    const { screen } = await create();
    screen.form.patchValue({ date: '' });
    screen.resolve();
    expect(service.resolve).toHaveBeenCalledWith({ kind: 'FEE_SCHEDULE' });
    service.resolve.mockClear();
    screen.form.patchValue({ cityCode: 'bad code!', date: '31-10-2026' });
    screen.resolve();
    expect(service.resolve).not.toHaveBeenCalled();
  });

  it('shows the scope the rule was found in next to the rule', async () => {
    service.resolve.mockReturnValue(of(found({ scope: scope('PLATFORM') })));
    const { screen, fixture, el } = await create();
    screen.resolve();
    fixture.detectChanges();
    expect(screen.result()?.scope.level).toBe('PLATFORM');
    expect(screen.fee()?.id).toBe('fee-1');
    expect(screen.plan()).toBeNull();
    expect(screen.referral()).toBeNull();
    expect(screen.payoutRule()).toBeNull();
    expect(el.textContent).toContain('adminFranchise.resolver.foundIn');
    expect(el.textContent).toContain('100,000.00');
    expect(screen.scopeText()).toBe('');
    expect(screen.enumLabel(screen.scopeKeys, 'PLATFORM')).toBe('adminFranchise.enums.scope.PLATFORM');
    expect(screen.enumLabel(screen.scopeKeys, 'ELSEWHERE')).toBe('ELSEWHERE');
    expect(screen.bp(250)).toBe('2.5%');
  });

  it('shows a rule found in the franchise\'s named plan with the plan level, its name and its code', async () => {
    service.resolve.mockReturnValue(of(found({
      scope: scope('PLAN', { vertical: 'RIDE', planCode: 'GOLD_FEE' }),
      rule: feeRow({ scope: scope('PLAN', { vertical: 'RIDE', planCode: 'GOLD_FEE' }), planName: 'Gold fee' }),
    })));
    const { screen, fixture, el } = await create();
    screen.form.patchValue({ franchiseId: 'f1' });
    screen.resolve();
    fixture.detectChanges();
    expect(screen.appliedByPlan()).toBe(true);
    expect(screen.scopeText()).toBe('Gold fee (GOLD_FEE) · RIDE');
    expect(screen.enumLabel(screen.scopeKeys, 'PLAN')).toBe('adminFranchise.enums.scope.PLAN');
    expect(el.textContent).toContain('adminFranchise.enums.scope.PLAN');
    expect(el.querySelector('[data-testid="plan-applied"]')?.textContent).toContain('adminFranchise.resolver.planApplied');
  });

  it('shows only the code of a named plan that has no name, and no plan note for other levels', async () => {
    service.resolve.mockReturnValue(of(found({ scope: scope('PLAN', { vertical: 'RIDE', planCode: 'GOLD_FEE' }), rule: feeRow({ planName: null }) })));
    const { screen, fixture, el } = await create();
    screen.resolve();
    expect(screen.scopeText()).toBe('GOLD_FEE · RIDE');

    service.resolve.mockReturnValue(of(found({ scope: scope('VERTICAL', { vertical: 'RIDE', planCode: '' }) })));
    screen.resolve();
    fixture.detectChanges();
    expect(screen.appliedByPlan()).toBe(false);
    expect(screen.scopeText()).toBe('RIDE');
    expect(el.querySelector('[data-testid="plan-applied"]')).toBeNull();
  });

  it('shows each kind of rule it can find', async () => {
    const { screen, fixture, el } = await create();
    const base = { id: 'r', scope: scope('PLATFORM'), effectiveFrom: '2026-01-01', effectiveTo: null, version: null };
    service.resolve.mockReturnValue(of(found({
      kind: 'COMMISSION_PLAN',
      rule: { ...base, planVersion: 2, gstRateBp: 1800, gstTreatment: 'INCLUSIVE', roundingMode: 'HALF_UP', remainderParty: 'OWNER', cashbackCondition: 'ACTIVE_DAY',
        unearnedCashbackParty: 'PLATFORM', agentMinBp: null, agentMaxBp: null, lines: [
          { party: 'OWNER', valueType: 'PERCENTAGE', basisPoints: 10000, fixedAmount: null, minAmount: null, maxAmount: null, active: true },
          { party: 'AGENT', valueType: 'FIXED', basisPoints: null, fixedAmount: { code: 'INR', value: 12 }, minAmount: null, maxAmount: null, active: false },
        ] },
    })));
    screen.resolve();
    fixture.detectChanges();
    expect(screen.plan()?.planVersion).toBe(2);
    expect(el.textContent).toContain('100%');
    expect(el.textContent).toContain('12.00');

    service.resolve.mockReturnValue(of(found({
      kind: 'REFERRAL_PLAN',
      rule: { ...base, rate: { valueType: 'FIXED', basisPoints: null, fixedAmount: { code: 'INR', value: 30 }, minAmount: null, maxAmount: null }, levels: 1, maxReferralsPerMember: null, ruleVersion: 1 },
    })));
    screen.resolve();
    fixture.detectChanges();
    expect(screen.referral()?.ruleVersion).toBe(1);
    expect(el.textContent).toContain('30.00');

    service.resolve.mockReturnValue(of(found({
      kind: 'PAYOUT_RULE',
      rule: { ...base, minimumAmount: { code: 'INR', value: 100 }, fee: { feeType: 'FIXED', fixedAmount: { code: 'INR', value: 5 }, percentageBp: null, percentageBase: null, minAmount: null, maxAmount: null, gstTreatment: 'NOT_APPLICABLE', gstRateBp: null },
        ruleVersion: 3 },
    })));
    screen.resolve();
    fixture.detectChanges();
    expect(screen.payoutRule()?.ruleVersion).toBe(3);
    expect(el.textContent).toContain('5.00');
  });

  it('shows the server text when no rule is in force and clears an older result', async () => {
    const { screen } = await create();
    service.resolve.mockReturnValue(of(found({})));
    screen.resolve();
    expect(screen.result()).not.toBeNull();
    service.resolve.mockReturnValue(throwError(() => ({
      status: 404, errorCode: 'NOT_FOUND', message: 'No FEE_SCHEDULE is in force on 2026-10-31 for this franchise, city and vertical' })));
    screen.resolve();
    expect(screen.result()).toBeNull();
    expect(screen.message()).toBe('No FEE_SCHEDULE is in force on 2026-10-31 for this franchise, city and vertical');
    expect(screen.searched()).toBe(true);
    expect(screen.loading()).toBe(false);
  });

  it('does not ask twice at once', async () => {
    service.resolve.mockReturnValue(of(found({})));
    const { screen } = await create();
    screen.loading.set(true);
    screen.resolve();
    expect(service.resolve).not.toHaveBeenCalled();
  });
});
