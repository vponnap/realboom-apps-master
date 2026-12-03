import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { RouSharedLibModule } from 'rou-shared-lib';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { PrivilegeStub, providePrivileges } from '../../../testing/privileges';
import { SubscriptionPlan } from '../../shared/models/models';
import { SUBSCRIPTION_PLANS_PRIVILEGES } from '../subscription-plans.constants';
import { PlanCard } from './plan-card';

const PLAN: SubscriptionPlan = {
  id: 'p1',
  name: 'Gold 3 months',
  durationDays: 90,
  price: { code: 'INR', value: 900 },
  active: true,
  tier: 'GOLD',
  tagline: 'Best value',
  benefits: ['Priority support'],
  contactViews: 25,
  unlimitedInterests: true,
  premiumSearchFilters: false,
  profileHighlight: false,
  relationshipManager: false,
  recommended: true,
  sortOrder: 1,
  listPrice: { code: 'INR', value: 1200 },
  discountPercent: 25,
};

describe('PlanCard', () => {
  let fixture: ComponentFixture<PlanCard>;
  let card: PlanCard;
  let privileges: PrivilegeStub;

  function render(plan: Partial<SubscriptionPlan> = {}, extra: Partial<PlanCard> = {}): HTMLElement {
    fixture.componentRef.setInput('plan', { ...PLAN, ...plan });
    for (const [key, value] of Object.entries(extra)) fixture.componentRef.setInput(key, value);
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  const buttonTexts = (el: HTMLElement) => Array.from(el.querySelectorAll('.plan-actions button')).map((b) => b.textContent?.trim());

  beforeEach(() => {
    privileges = new PrivilegeStub('all');
    TestBed.configureTestingModule({
      declarations: [PlanCard],
      imports: [TranslateModule.forRoot(), RouSharedLibModule],
      providers: [providePrivileges(privileges)],
    });
    TestBed.inject(TranslateService).setTranslation('en', {
      matrimonyOps: {
        subscriptionPlans: {
          recommended: 'Recommended',
          inactive: 'Inactive',
          shared: 'Shared',
          unnamed: 'Unnamed',
          edit: 'Edit',
          duplicate: 'Duplicate',
          activate: 'Activate',
          deactivate: 'Deactivate',
          discount: '{{percent}}% off',
          members: '{{count}} members',
          endingSoon: '{{count}} ending',
          tiers: { GOLD: 'Gold', none: 'No tier' },
        },
      },
    });
    TestBed.inject(TranslateService).use('en');
    fixture = TestBed.createComponent(PlanCard);
    card = fixture.componentInstance;
  });

  it('shows name, tier, tagline, the discounted price and the list price', () => {
    const el = render();
    expect(el.querySelector('.plan-card__name')?.textContent).toBe('Gold 3 months');
    expect(el.querySelector('.tier-badge')?.textContent?.trim()).toBe('Gold');
    expect(el.querySelector('.plan-card__tagline')?.textContent).toBe('Best value');
    expect(el.querySelector('.price-now')?.textContent).toBe('₹900.00');
    expect(el.querySelector('.price-was')?.textContent).toBe('₹1,200.00');
    expect(el.querySelector('.discount-chip')?.textContent).toBe('25% off');
    expect(el.querySelector('.plan-ribbon')?.textContent).toBe('Recommended');
    expect(card.lines.length).toBeGreaterThan(0);
    expect(card.duration.key).toBeTruthy();
  });

  it('uses placeholders for an unnamed, untiered, inactive plan without a discount', () => {
    const el = render({ name: '', tier: null, active: false, tagline: null, listPrice: null, recommended: false });
    expect(el.querySelector('.plan-card__name')?.textContent).toBe('Unnamed');
    expect(el.querySelector('.tier-badge')?.textContent?.trim()).toBe('No tier');
    expect(el.querySelector('.status-chip')?.textContent).toBe('Inactive');
    expect(el.querySelector('.price-was')).toBeNull();
    expect(el.querySelector('.plan-ribbon')).toBeNull();
    expect(el.querySelector('.plan-card--off')).not.toBeNull();
  });

  it('hides actions and member figures in the editor preview', () => {
    const el = render({}, { preview: true });
    expect(el.querySelector('.plan-card__foot')).toBeNull();
  });

  it('shows members, ending-soon warning and deactivate for an active plan, and emits on clicks', () => {
    const el = render({}, { members: 4, expiringSoon: 2 });
    expect(el.querySelector('.plan-stats')?.textContent).toContain('4 members');
    expect(el.querySelector('.plan-stats__warn')?.textContent).toContain('2 ending');
    expect(buttonTexts(el)).toEqual(['Edit', 'Duplicate', 'Deactivate']);

    const edit = vi.fn();
    const duplicate = vi.fn();
    const deactivate = vi.fn();
    card.edit.subscribe(edit);
    card.duplicate.subscribe(duplicate);
    card.deactivate.subscribe(deactivate);
    const buttons = el.querySelectorAll<HTMLButtonElement>('.plan-actions button');
    buttons.forEach((b) => b.click());
    expect(edit).toHaveBeenCalledWith(card.plan);
    expect(duplicate).toHaveBeenCalledWith(card.plan);
    expect(deactivate).toHaveBeenCalledWith(card.plan);
  });

  it('offers activate for an inactive plan and disables the action while busy', () => {
    const el = render({ active: false }, { busy: true });
    expect(buttonTexts(el)).toEqual(['Edit', 'Duplicate', 'Activate']);
    const activate = vi.fn();
    card.activate.subscribe(activate);
    const button = () => el.querySelectorAll<HTMLButtonElement>('.plan-actions button')[2];
    expect(button().disabled).toBe(true);
    fixture.componentRef.setInput('busy', false);
    fixture.detectChanges();
    button().click();
    expect(activate).toHaveBeenCalledWith(card.plan);
  });

  it('a shared plan the user cannot edit offers only duplicate, and shows the shared chip', () => {
    const el = render({ editable: false, shared: true });
    const edit = el.querySelector<HTMLButtonElement>('.plan-actions button');
    expect(edit?.hidden).toBe(true);
    expect(buttonTexts(el)).toEqual(['Edit', 'Duplicate']);
    expect(el.querySelector('.status-chip--shared')?.textContent).toBe('Shared');
  });

  it('shows only the actions the user holds a privilege for', () => {
    privileges.granted = new Set([SUBSCRIPTION_PLANS_PRIVILEGES.create]);
    const el = render();
    expect(buttonTexts(el)).toEqual(['Duplicate']);
  });

  it('shows no change actions to a view-only user', () => {
    privileges.granted = new Set();
    expect(buttonTexts(render())).toEqual([]);
  });
});
