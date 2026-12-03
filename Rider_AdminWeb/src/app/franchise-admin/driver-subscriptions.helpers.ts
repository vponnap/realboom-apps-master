import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';
import { DriverSubscriptionPlan, DriverSubscriptionPlanCreate, DriverSubscriptionPlanUpdate, SubscriptionPeriod } from './driver-subscriptions.models';

/** The values of the plan form, as the screen holds them (amounts as typed text). */
export interface PlanFormValue {
  franchiseId: string;
  name: string;
  period: SubscriptionPeriod;
  price: string;
  currency: string;
  cashbackPercent: number;
  active: boolean;
  effectiveFrom: string;
  effectiveTo: string;
}

/** A blank text as undefined, anything else trimmed. */
function optional(text: string | null | undefined): string | undefined {
  const value = (text ?? '').trim();
  return value ? value : undefined;
}

/** The body of a new plan: blank franchise (the whole organization), blank dates (the server's defaults) are left out. */
export function planCreateRequest(form: PlanFormValue): DriverSubscriptionPlanCreate {
  const request: DriverSubscriptionPlanCreate = {
    name: form.name.trim(),
    period: form.period,
    price: { code: form.currency.trim().toUpperCase(), value: Number(form.price) },
    cashbackPercent: Number(form.cashbackPercent),
    active: form.active,
  };
  const franchiseId = optional(form.franchiseId);
  const effectiveFrom = optional(form.effectiveFrom);
  const effectiveTo = optional(form.effectiveTo);
  if (franchiseId) request.franchiseId = franchiseId;
  if (effectiveFrom) request.effectiveFrom = effectiveFrom;
  if (effectiveTo) request.effectiveTo = effectiveTo;
  return request;
}

/** The body of a change to {@code plan}: its period and franchise stay; its version is sent back for the lock. */
export function planUpdateRequest(plan: DriverSubscriptionPlan, form: PlanFormValue): DriverSubscriptionPlanUpdate {
  return {
    name: form.name.trim(),
    price: { code: form.currency.trim().toUpperCase(), value: Number(form.price) },
    cashbackPercent: Number(form.cashbackPercent),
    active: form.active,
    effectiveFrom: optional(form.effectiveFrom) ?? plan.effectiveFrom,
    effectiveTo: optional(form.effectiveTo) ?? null,
    version: plan.version,
  };
}

/** The form values that show {@code plan} for a change. */
export function planFormValue(plan: DriverSubscriptionPlan, defaultCurrency: string): PlanFormValue {
  return {
    franchiseId: plan.franchiseId ?? '',
    name: plan.name,
    period: plan.period,
    price: plan.price?.value === null || plan.price?.value === undefined ? '' : String(plan.price.value),
    currency: plan.price?.code || defaultCurrency,
    cashbackPercent: plan.cashbackPercent,
    active: plan.active,
    effectiveFrom: plan.effectiveFrom ?? '',
    effectiveTo: plan.effectiveTo ?? '',
  };
}

/** Refuses a price of zero (the pattern already refuses anything that is not a positive-looking amount). */
export const positiveAmountValidator: ValidatorFn = (control: AbstractControl): ValidationErrors | null => {
  const text = String(control.value ?? '').trim();
  return text && !(Number(text) > 0) ? { positive: true } : null;
};

/** On the form: the end day, when given, is not before the start day (yyyy-MM-dd texts compare in calendar order). */
export const periodOrderValidator: ValidatorFn = (group: AbstractControl): ValidationErrors | null => {
  const from = String(group.get('effectiveFrom')?.value ?? '').trim();
  const to = String(group.get('effectiveTo')?.value ?? '').trim();
  return from && to && to < from ? { periodOrder: true } : null;
};
