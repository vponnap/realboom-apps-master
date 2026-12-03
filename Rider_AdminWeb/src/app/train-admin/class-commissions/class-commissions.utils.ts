import { RouAmount, rouAmountOrNull, rouAmountValue, rouToAmount } from 'rou-shared-lib';
import { AC_CAP, AC_CLASSES, NON_AC_CAP, NON_AC_CLASSES, PERCENTAGE_MAX } from './class-commissions.constants';
import { ClassCommission, CommissionFormValue, CommissionType, CreateClassCommission, UpdateClassCommission } from './class-commissions.models';

/** Highest allowed value for a class code, or null when the class is unknown (uncapped). */
export function capFor(classCode: string | null | undefined): number | null {
  const code = (classCode ?? '').trim().toUpperCase();
  if (AC_CLASSES.includes(code)) return AC_CAP;
  if (NON_AC_CLASSES.includes(code)) return NON_AC_CAP;
  return null;
}

/** Effective maximum of the value: the class cap and, for percentages, 100. Null when unbounded. */
export function maxValueFor(classCode: string | null | undefined, type: CommissionType | null | undefined): number | null {
  const caps = [capFor(classCode), type === 'percentage' ? PERCENTAGE_MAX : null].filter((c): c is number => c !== null);
  return caps.length ? Math.min(...caps) : null;
}

/** A flat commission's amount: `commission_amount`, or a legacy bare `commission_value` read in {@code fallbackCode}. */
export function flatAmountOf(row: Pick<ClassCommission, 'commission_value' | 'commission_amount'>, fallbackCode: string): RouAmount | null {
  return rouToAmount(row.commission_amount ?? row.commission_value, fallbackCode);
}

/** The value part of a request for the form's type: the percentage, or the amount `{ code, value }`. */
export function commissionValueParts(form: Pick<CommissionFormValue, 'commission_type' | 'commission_value' | 'commission_amount'>):
  Pick<CreateClassCommission, 'commission_value' | 'commission_amount'> {
  if (form.commission_type === 'percentage') {
    return form.commission_value === null ? {} : { commission_value: Number(form.commission_value) };
  }
  const amount = rouAmountOrNull(rouAmountValue(form.commission_amount), form.commission_amount?.code);
  return amount ? { commission_amount: amount } : {};
}

/**
 * Only the fields of `form` that differ from `original` (the server patches present fields only). When the type changes, the
 * value of the new type is always sent, so the stored value matches the type.
 */
export function diffCommission(original: ClassCommission, form: CommissionFormValue, fallbackCode: string): UpdateClassCommission {
  const patch: UpdateClassCommission = {};
  const typeChanged = form.commission_type !== original.commission_type;
  if (typeChanged) patch.commission_type = form.commission_type;
  const parts = commissionValueParts(form);
  if (form.commission_type === 'percentage') {
    if (parts.commission_value !== undefined && (typeChanged || parts.commission_value !== Number(original.commission_value))) {
      patch.commission_value = parts.commission_value;
    }
  } else if (parts.commission_amount) {
    const before = typeChanged ? null : flatAmountOf(original, fallbackCode);
    if (!before || before.value !== parts.commission_amount.value || before.code !== parts.commission_amount.code) {
      patch.commission_amount = parts.commission_amount;
    }
  }
  if ((form.description ?? '').trim() !== (original.description ?? '').trim()) patch.description = (form.description ?? '').trim();
  return patch;
}
