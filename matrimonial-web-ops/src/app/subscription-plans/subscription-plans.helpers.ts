import { SubscriptionPlan } from '../shared/models/models';
import { PLAN_DAYS_PER_MONTH, SUBSCRIPTION_PLANS_I18N } from './subscription-plans.constants';

/** One line of "what is included", ready for the template: an i18n key with its values, or a plain line Ops typed. */
export interface PlanBenefitLine {
  icon: string;
  /** Translation key, or null when {@link text} is used. */
  key: string | null;
  params?: Record<string, unknown>;
  /** A benefit line typed by Ops. */
  text?: string;
  /** False draws the line muted: something this plan does not include. */
  included: boolean;
}

/**
 * The benefit lines a plan card shows: what each entitlement means in words, then Ops' own extra lines.
 * Pure, so the card and the live preview in the editor read the same plan the same way.
 */
export function planBenefitLines(plan: Pick<SubscriptionPlan,
  'contactViews' | 'unlimitedInterests' | 'premiumSearchFilters' | 'profileHighlight' | 'relationshipManager' | 'benefits'>): PlanBenefitLine[] {
  const k = (name: string) => `${SUBSCRIPTION_PLANS_I18N}.benefit.${name}`;
  const lines: PlanBenefitLine[] = [];
  if (plan.contactViews < 0) {
    lines.push({ icon: 'bi-telephone', key: k('contactsUnlimited'), included: true });
  } else if (plan.contactViews > 0) {
    lines.push({ icon: 'bi-telephone', key: k('contactsLimited'), params: { count: plan.contactViews }, included: true });
  } else {
    lines.push({ icon: 'bi-telephone', key: k('contactsNone'), included: false });
  }
  lines.push(
    plan.unlimitedInterests
      ? { icon: 'bi-heart', key: k('interestsUnlimited'), included: true }
      : { icon: 'bi-heart', key: k('interestsLimited'), included: false },
  );
  lines.push({ icon: 'bi-funnel', key: k('searchFilters'), included: plan.premiumSearchFilters });
  lines.push({ icon: 'bi-stars', key: k('highlight'), included: plan.profileHighlight });
  lines.push({ icon: 'bi-person-heart', key: k('manager'), included: plan.relationshipManager });
  for (const text of plan.benefits ?? []) {
    lines.push({ icon: 'bi-check2-circle', key: null, text, included: true });
  }
  return lines;
}

/** The plan's length as the translation key and values to show ("3 months", or the plain days when it is not a whole number of months). */
export function planDuration(durationDays: number): { key: string; params: Record<string, unknown> } {
  const months = durationDays / PLAN_DAYS_PER_MONTH;
  if (Number.isInteger(months) && months >= 1) {
    return { key: `${SUBSCRIPTION_PLANS_I18N}.${months === 1 ? 'durationMonth' : 'durationMonths'}`, params: { count: months } };
  }
  return { key: `${SUBSCRIPTION_PLANS_I18N}.durationDays`, params: { count: durationDays } };
}

/** Lines typed one per row into the editor, trimmed and without blanks. */
export function parseBenefitLines(text: string): string[] {
  return text.split(/\r?\n/).map((line) => line.trim()).filter((line) => line.length > 0);
}
