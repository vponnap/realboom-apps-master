import { COMMISSION_EVENT_TYPE_LEVELS, COMMISSION_SCOPE_LEVELS, PLACE_TYPES, PLAN_SCOPE_LEVELS, SCOPE_LEVELS } from '../franchise-admin.constants';
import { TestBed } from '@angular/core/testing';
import { NonNullableFormBuilder } from '@angular/forms';
import { configureScreen } from '../../../testing/franchise-admin.testing';
import { buildFeeTermsGroup, buildPeriodGroup, buildScopeGroup } from '../franchise-admin.forms';
import { FranchiseFeeTerms } from './franchise-fee-terms';
import { FranchiseFormHeader } from './franchise-form-header';
import { FranchiseMoneyPipe } from './franchise-money.pipe';
import { FranchiseScopeFields } from './franchise-scope-fields';

describe('franchise form components', () => {
  beforeEach(async () => {
    await configureScreen(FranchiseFeeTerms, {}, [], { success: vi.fn(), error: vi.fn() });
  });

  it('offers every base for a fee, and only the payout amount for a payout fee', () => {
    const fb = TestBed.inject(NonNullableFormBuilder);
    const fixture = TestBed.createComponent(FranchiseFeeTerms);
    fixture.componentRef.setInput('group', buildFeeTermsGroup(fb));
    fixture.detectChanges();
    expect(fixture.componentInstance.bases).toHaveLength(5);
    fixture.componentRef.setInput('payoutFee', true);
    expect(fixture.componentInstance.bases).toEqual(['PAYOUT_AMOUNT']);
  });

  it('shows the fields of the chosen fee type and the GST rate only when GST applies', () => {
    const fb = TestBed.inject(NonNullableFormBuilder);
    const group = buildFeeTermsGroup(fb);
    const fixture = TestBed.createComponent(FranchiseFeeTerms);
    fixture.componentRef.setInput('group', group);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(fixture.componentInstance.isFixed).toBe(true);
    expect(el.querySelector('#fa-fee-fixed')).not.toBeNull();
    expect(el.querySelector('#fa-fee-bp')).toBeNull();
    expect(el.querySelector('#fa-fee-gst-rate')).toBeNull();

    group.patchValue({ feeType: 'PERCENTAGE', gstTreatment: 'EXCLUSIVE' });
    fixture.detectChanges();
    expect(fixture.componentInstance.isFixed).toBe(false);
    expect(fixture.componentInstance.gstApplies).toBe(true);
    expect(el.querySelector('#fa-fee-bp')).not.toBeNull();
    expect(el.querySelector('#fa-fee-fixed')).toBeNull();
    expect(el.querySelector('#fa-fee-gst-rate')).not.toBeNull();
  });

  it('shows the scope parts its level needs', () => {
    const fb = TestBed.inject(NonNullableFormBuilder);
    const scope = buildScopeGroup(fb);
    const fields = TestBed.runInInjectionContext(() => new FranchiseScopeFields());
    fields.scope = scope;
    fields.period = buildPeriodGroup(fb);
    const shown = (level: 'FRANCHISE' | 'PLAN' | 'CITY_VERTICAL' | 'PLACE_TYPE_VERTICAL' | 'VERTICAL' | 'PLATFORM') => {
      scope.patchValue({ scopeLevel: level });
      return [fields.showFranchise, fields.showCity, fields.showVertical];
    };
    expect(shown('PLATFORM')).toEqual([false, false, false]);
    expect(shown('FRANCHISE')).toEqual([true, false, true]);
    expect(shown('CITY_VERTICAL')).toEqual([false, true, true]);
    expect(shown('VERTICAL')).toEqual([false, false, true]);
    expect(shown('PLACE_TYPE_VERTICAL')).toEqual([false, false, true]);
    expect(fields.showPlaceType).toBe(true);
    expect(fields.showPlan).toBe(false);
    scope.patchValue({ scopeLevel: 'VERTICAL' });
    expect(fields.showPlaceType).toBe(false);
    // a named plan: the application and the plan, no franchise, city or place type
    expect(shown('PLAN')).toEqual([false, false, true]);
    expect(fields.showPlan).toBe(true);
    expect(fields.showPlaceType).toBe(false);
  });

  it('names a new plan until an existing one is picked, then the name renames it', () => {
    const fb = TestBed.inject(NonNullableFormBuilder);
    const scope = buildScopeGroup(fb, 'PLAN');
    const fixture = TestBed.createComponent(FranchiseScopeFields);
    fixture.componentRef.setInput('scope', scope);
    fixture.componentRef.setInput('period', buildPeriodGroup(fb));
    fixture.componentRef.setInput('levels', PLAN_SCOPE_LEVELS);
    fixture.componentRef.setInput('planItems', [{ value: 'GOLD_FEE', label: 'Gold fee (GOLD_FEE)' }]);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(fixture.componentInstance.planPicked).toBe(false);
    expect(el.querySelector('#fa-scope-franchise')).toBeNull();
    expect(el.querySelector('#fa-scope-city')).toBeNull();
    expect(el.querySelector('#fa-scope-plan-name')).not.toBeNull();
    expect(el.textContent).toContain('adminFranchise.plan.name');
    expect(el.querySelector('[data-testid="named-plan-hint"]')?.textContent).toContain('adminFranchise.plan.hint');
    scope.markAllAsTouched();
    fixture.detectChanges();
    expect(el.textContent).toContain('adminFranchise.plan.required');
    scope.patchValue({ planCode: 'GOLD_FEE' });
    fixture.detectChanges();
    expect(fixture.componentInstance.planPicked).toBe(true);
    expect(el.textContent).toContain('adminFranchise.plan.rename');
    expect(el.textContent).toContain('adminFranchise.plan.renameHint');
    expect(el.textContent).not.toContain('adminFranchise.plan.required');
  });

  it('offers the named-plan level on fee, commission and referral screens but never on payout rules', () => {
    expect(PLAN_SCOPE_LEVELS).toContain('PLAN');
    expect(COMMISSION_SCOPE_LEVELS).toContain('PLAN');
    expect(SCOPE_LEVELS).not.toContain('PLAN'); // the payout-rule screen uses the default levels
    // looked up right after the franchise
    expect(PLAN_SCOPE_LEVELS.indexOf('PLAN')).toBe(PLAN_SCOPE_LEVELS.indexOf('FRANCHISE') + 1);
    expect(COMMISSION_SCOPE_LEVELS.indexOf('PLAN')).toBe(COMMISSION_SCOPE_LEVELS.indexOf('FRANCHISE') + 1);
  });

  it('offers the place-type level only where the screen passes it', () => {
    const fields = TestBed.runInInjectionContext(() => new FranchiseScopeFields());
    expect(fields.levels).not.toContain('PLACE_TYPE_VERTICAL');
    fields.levels = COMMISSION_SCOPE_LEVELS;
    expect(fields.levels).toContain('PLACE_TYPE_VERTICAL');
    expect(COMMISSION_SCOPE_LEVELS.indexOf('PLACE_TYPE_VERTICAL')).toBe(COMMISSION_SCOPE_LEVELS.indexOf('CITY_VERTICAL') + 1);
    // the event-type level sits between the place-type level and the vertical
    expect(COMMISSION_SCOPE_LEVELS.indexOf('EVENT_TYPE_VERTICAL')).toBe(COMMISSION_SCOPE_LEVELS.indexOf('PLACE_TYPE_VERTICAL') + 1);
    expect(COMMISSION_SCOPE_LEVELS.indexOf('VERTICAL')).toBe(COMMISSION_SCOPE_LEVELS.indexOf('EVENT_TYPE_VERTICAL') + 1);
    expect(fields.placeTypes).toEqual(PLACE_TYPES);
  });

  it('offers the event type at every vertical level of a commission plan, required only on the event-type level', () => {
    const fb = TestBed.inject(NonNullableFormBuilder);
    const fields = TestBed.runInInjectionContext(() => new FranchiseScopeFields());
    fields.scope = buildScopeGroup(fb);
    fields.period = buildPeriodGroup(fb);
    fields.scope.patchValue({ scopeLevel: 'FRANCHISE' });
    expect(fields.showEventType).toBe(false);
    fields.eventTypeLevels = COMMISSION_EVENT_TYPE_LEVELS;
    for (const level of ['FRANCHISE', 'PLAN', 'CITY_VERTICAL', 'PLACE_TYPE_VERTICAL'] as const) {
      fields.scope.patchValue({ scopeLevel: level });
      expect(fields.showEventType, level).toBe(true);
      expect(fields.eventTypeRequired, level).toBe(false);
    }
    fields.scope.patchValue({ scopeLevel: 'EVENT_TYPE_VERTICAL' });
    expect(fields.eventTypeRequired).toBe(true);
    for (const level of ['VERTICAL', 'PLATFORM'] as const) {
      fields.scope.patchValue({ scopeLevel: level });
      expect(fields.showEventType, level).toBe(false);
    }
    expect(fields.eventTypeLabel('DRIVER_SUBSCRIPTION')).toBe('adminFranchise.enums.eventType.DRIVER_SUBSCRIPTION');
    expect(fields.eventTypeLabel('OWN_EVENT')).toBe('OWN_EVENT');
  });

  it('formats money with two decimals and the currency, and shows nothing for no amount', () => {
    const pipe = TestBed.runInInjectionContext(() => new FranchiseMoneyPipe());
    expect(pipe.transform(1500.5, 'USD')).toBe('$1,500.50');
    expect(pipe.transform(null, 'USD')).toBe('');
    expect(pipe.transform({ code: 'USD', value: 20 })).toBe('$20.00');
    expect(pipe.transform({ code: 'USD', value: 20 }, 'INR')).toBe('$20.00');
  });
});

describe('franchise form page header', () => {
  beforeEach(async () => {
    await configureScreen(FranchiseFormHeader, {}, [], { success: vi.fn(), error: vi.fn() });
  });

  it('shows the title and a breadcrumb back to the list, and goes back from the button and the crumb', () => {
    const fixture = TestBed.createComponent(FranchiseFormHeader);
    fixture.componentRef.setInput('kicker', 'Franchise money rules');
    fixture.componentRef.setInput('listTitle', 'Fee schedule');
    fixture.componentRef.setInput('title', 'New fee schedule');
    fixture.componentRef.setInput('backLabel', 'Back to list');
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    const back = vi.fn();
    fixture.componentInstance.back.subscribe(back);

    expect(el.querySelector('h1')?.textContent?.trim()).toBe('New fee schedule');
    expect(el.querySelector('.fa-page-head__crumbs')?.textContent).toContain('Franchise money rules');
    expect(el.querySelector('.fa-page-head__current')?.textContent?.trim()).toBe('New fee schedule');
    const button = el.querySelector('.fa-page-head__back') as HTMLButtonElement;
    expect(button.getAttribute('aria-label')).toBe('Back to list');
    button.click();
    (el.querySelector('.fa-page-head__crumbs a') as HTMLAnchorElement).click();
    expect(back).toHaveBeenCalledTimes(2);
  });
});
