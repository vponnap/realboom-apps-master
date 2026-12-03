import { Plan } from './store.models';
import { planBenefitLines, planLength, pricePerMonth } from './store.helpers';

const plan: Plan = {
  id: 'gold', name: 'Gold', durationDays: 180, price: { code: 'INR', value: 3000 }, active: true, tier: 'GOLD', tagline: null, benefits: [],
  contactViews: 50, unlimitedInterests: true, premiumSearchFilters: true, profileHighlight: false, relationshipManager: false,
  recommended: true, listPrice: null, discountPercent: null,
};

describe('planBenefitLines', () => {
  it('describes a capped plan and marks what it does not include', () => {
    const lines = planBenefitLines(plan);

    expect(lines[0]).toMatchObject({ key: 'customerApp.store.benefit.contactsLimited', params: { count: 50 }, included: true });
    expect(lines.find((l) => l.key === 'customerApp.store.benefit.highlight')?.included).toBe(false);
    expect(lines.find((l) => l.key === 'customerApp.store.benefit.interestsUnlimited')?.included).toBe(true);
  });

  it('adds the lines Ops wrote after the standard ones', () => {
    const lines = planBenefitLines({ ...plan, benefits: ['Priority support'] });

    expect(lines[lines.length - 1]).toMatchObject({ key: null, text: 'Priority support', included: true });
  });
});

describe('planLength', () => {
  it('uses months for whole months and days otherwise', () => {
    expect(planLength(90)).toEqual({ key: 'customerApp.store.durationMonths', params: { count: 3 } });
    expect(planLength(30)).toEqual({ key: 'customerApp.store.durationMonth', params: { count: 1 } });
    expect(planLength(45)).toEqual({ key: 'customerApp.store.duration', params: { days: 45 } });
  });
});

describe('pricePerMonth', () => {
  it('divides the price over the months of a longer plan', () => {
    expect(pricePerMonth({ price: { code: 'INR', value: 3000 }, durationDays: 180 })).toEqual({ code: 'INR', value: 500 });
  });

  it('gives nothing for a plan of a month or less', () => {
    expect(pricePerMonth({ price: { code: 'INR', value: 500 }, durationDays: 30 })).toBeNull();
    expect(pricePerMonth({ price: null, durationDays: 180 })).toBeNull();
  });
});
