import { RouAmount, RouAmountLike, rouAmount, rouAmountCode, rouAmountValue, rouMoneyText } from 'rou-shared-lib';
import { MONEY_LOCALE, PLAN_DAYS_PER_MONTH, STORE_I18N } from './store.constants';
import { Plan } from './store.models';

/**
 * "₹1,999.00" for an amount: its own currency's symbol and decimal places in the store's locale. Takes the { code, value }
 * object, or a legacy bare number / numeric text with `fallbackCurrency` (no symbol when there is none); '' when there is no value.
 */
export function formatMoney(amount: RouAmountLike, fallbackCurrency?: string | null): string {
  return rouMoneyText(rouAmountValue(amount), rouAmountCode(amount, fallbackCurrency), MONEY_LOCALE);
}

/** Whole days left until an ISO instant (0 once it has passed). */
export function daysLeft(expiresAt: string | null | undefined, now: Date): number {
  const end = expiresAt ? Date.parse(expiresAt) : NaN;
  if (!Number.isFinite(end)) return 0;
  return Math.max(0, Math.ceil((end - now.getTime()) / 86_400_000));
}

/** One line of what a plan includes: a translation key with its values, or a line Ops wrote. */
export interface PlanBenefitLine {
  icon: string;
  key: string | null;
  params?: Record<string, unknown>;
  text?: string;
  /** False draws the line muted: something this plan does not include. */
  included: boolean;
}

/** What a plan includes in words: each entitlement first, then Ops' own lines. */
export function planBenefitLines(plan: Plan): PlanBenefitLine[] {
  const k = (name: string) => `${STORE_I18N}.benefit.${name}`;
  const lines: PlanBenefitLine[] = [];
  if (plan.contactViews < 0) {
    lines.push({ icon: 'bi-telephone', key: k('contactsUnlimited'), included: true });
  } else if (plan.contactViews > 0) {
    lines.push({ icon: 'bi-telephone', key: k('contactsLimited'), params: { count: plan.contactViews }, included: true });
  } else {
    lines.push({ icon: 'bi-telephone', key: k('contactsNone'), included: false });
  }
  lines.push({ icon: 'bi-heart', key: k(plan.unlimitedInterests ? 'interestsUnlimited' : 'interestsLimited'), included: plan.unlimitedInterests });
  lines.push({ icon: 'bi-funnel', key: k('searchFilters'), included: plan.premiumSearchFilters });
  lines.push({ icon: 'bi-stars', key: k('highlight'), included: plan.profileHighlight });
  lines.push({ icon: 'bi-person-heart', key: k('manager'), included: plan.relationshipManager });
  for (const text of plan.benefits ?? []) {
    lines.push({ icon: 'bi-check2-circle', key: null, text, included: true });
  }
  return lines;
}

/** The plan's length as a translation key and values: months when it is a whole number of them, otherwise days. */
export function planLength(durationDays: number): { key: string; params: Record<string, unknown> } {
  const months = durationDays / PLAN_DAYS_PER_MONTH;
  if (Number.isInteger(months) && months >= 1) {
    return { key: `${STORE_I18N}.${months === 1 ? 'durationMonth' : 'durationMonths'}`, params: { count: months } };
  }
  return { key: `${STORE_I18N}.duration`, params: { days: durationDays } };
}

/** What the plan costs per month, in the plan's currency, for comparing plans of different lengths; null for a plan of a month or less. */
export function pricePerMonth(plan: Pick<Plan, 'price' | 'durationDays'>): RouAmount | null {
  const months = plan.durationDays / PLAN_DAYS_PER_MONTH;
  const price = rouAmountValue(plan.price);
  return months > 1 && price !== null ? rouAmount(price / months, rouAmountCode(plan.price)) : null;
}
