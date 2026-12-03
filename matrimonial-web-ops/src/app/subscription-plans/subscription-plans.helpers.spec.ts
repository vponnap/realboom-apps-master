import { SubscriptionPlan } from '../shared/models/models';
import { parseBenefitLines, planBenefitLines, planDuration } from './subscription-plans.helpers';

type Entitlements = Pick<SubscriptionPlan,
  'contactViews' | 'unlimitedInterests' | 'premiumSearchFilters' | 'profileHighlight' | 'relationshipManager' | 'benefits'>;

const everything: Entitlements = {
  contactViews: -1, unlimitedInterests: true, premiumSearchFilters: true, profileHighlight: true, relationshipManager: true, benefits: [],
};

describe('planBenefitLines', () => {
  it('lists every included entitlement in words', () => {
    const lines = planBenefitLines(everything);

    expect(lines.map((l) => l.key)).toEqual([
      'matrimonyOps.subscriptionPlans.benefit.contactsUnlimited',
      'matrimonyOps.subscriptionPlans.benefit.interestsUnlimited',
      'matrimonyOps.subscriptionPlans.benefit.searchFilters',
      'matrimonyOps.subscriptionPlans.benefit.highlight',
      'matrimonyOps.subscriptionPlans.benefit.manager',
    ]);
    expect(lines.every((l) => l.included)).toBe(true);
  });

  it('shows a cap with its number and draws what is missing as not included', () => {
    const lines = planBenefitLines({ ...everything, contactViews: 25, unlimitedInterests: false, profileHighlight: false });

    expect(lines[0]).toMatchObject({ key: 'matrimonyOps.subscriptionPlans.benefit.contactsLimited', params: { count: 25 }, included: true });
    expect(lines[1]).toMatchObject({ key: 'matrimonyOps.subscriptionPlans.benefit.interestsLimited', included: false });
    expect(lines[3].included).toBe(false);
  });

  it('marks a plan with no included contact views as not including them', () => {
    expect(planBenefitLines({ ...everything, contactViews: 0 })[0]).toMatchObject({
      key: 'matrimonyOps.subscriptionPlans.benefit.contactsNone', included: false,
    });
  });

  it('appends the benefit lines Ops typed as plain text', () => {
    const lines = planBenefitLines({ ...everything, benefits: ['Priority support'] });

    expect(lines[lines.length - 1]).toEqual({ icon: 'bi-check2-circle', key: null, text: 'Priority support', included: true });
  });
});

describe('planDuration', () => {
  it('shows whole months as months', () => {
    expect(planDuration(30)).toEqual({ key: 'matrimonyOps.subscriptionPlans.durationMonth', params: { count: 1 } });
    expect(planDuration(180)).toEqual({ key: 'matrimonyOps.subscriptionPlans.durationMonths', params: { count: 6 } });
  });

  it('falls back to days when the length is not a whole number of months', () => {
    expect(planDuration(45)).toEqual({ key: 'matrimonyOps.subscriptionPlans.durationDays', params: { count: 45 } });
    expect(planDuration(7)).toEqual({ key: 'matrimonyOps.subscriptionPlans.durationDays', params: { count: 7 } });
  });
});

describe('parseBenefitLines', () => {
  it('trims lines and drops blank ones', () => {
    expect(parseBenefitLines('  One \n\n Two\r\n   \nThree')).toEqual(['One', 'Two', 'Three']);
  });
});
