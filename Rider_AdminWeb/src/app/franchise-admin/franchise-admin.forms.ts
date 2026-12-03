import { AbstractControl, FormArray, FormControl, FormGroup, NonNullableFormBuilder, ValidationErrors, ValidatorFn, Validators } from '@angular/forms';
import { RouAmountLike, rouAmountCode } from 'rou-shared-lib';
import {
  COMMISSION_EVENT_TYPE_LEVELS, COUNTRY_CODE_PATTERN, CURRENCY_PATTERN, EVENT_TYPE_LEVEL, EVENT_TYPE_PATTERN, DAY_PATTERN, FRANCHISE_ID_PATTERN, CODE_PATTERN, MAX_BASIS_POINTS, MAX_PLAN_LINES, MAX_PLAN_NAME, MONEY_PATTERN,
  PAYOUT_FEE_BASE, PLAN_CODE_PATTERN, REFERRER_PARTY,
} from './franchise-admin.constants';
import { compact, moneyToAmount, moneyToText, toMinorUnits } from './franchise-admin.helpers';
import {
  CommissionLine, CommissionLineRequest, FeeTerms, FeeTermsRequest, FeeType, GstTreatment, LineParty, PercentageBase, PeriodRequest, RuleScope,
  PlaceType, ScopeLevel, ScopeRequest, ValueType,
} from './franchise-admin.models';

/** Reactive-form pieces shared by the rule screens; the validators mirror the contract, the server stays the authority. */

export type ScopeGroup = FormGroup<{
  scopeLevel: FormControl<ScopeLevel>;
  franchiseId: FormControl<string>;
  cityCode: FormControl<string>;
  vertical: FormControl<string>;
  placeType: FormControl<PlaceType | ''>;
  countryCode: FormControl<string>;
  /** The event type a commission plan is for: required on EVENT_TYPE_VERTICAL, optional on the levels of COMMISSION_EVENT_TYPE_LEVELS. */
  eventType: FormControl<string>;
  /** PLAN level: the existing named plan picked, or blank for a new plan. */
  planCode: FormControl<string>;
  /** PLAN level: the name of a new plan, or the new name of the picked one (blank keeps its name). */
  planName: FormControl<string>;
}>;

export type PeriodGroup = FormGroup<{ effectiveFrom: FormControl<string>; effectiveTo: FormControl<string> }>;

export type FeeTermsGroup = FormGroup<{
  feeType: FormControl<FeeType>;
  fixedAmount: FormControl<string>;
  percentageBp: FormControl<number | null>;
  percentageBase: FormControl<PercentageBase | ''>;
  minAmount: FormControl<string>;
  maxAmount: FormControl<string>;
  gstTreatment: FormControl<GstTreatment>;
  gstRateBp: FormControl<number | null>;
}>;

export type LineGroup = FormGroup<{
  party: FormControl<LineParty>;
  valueType: FormControl<ValueType>;
  basisPoints: FormControl<number | null>;
  fixedAmount: FormControl<string>;
  minAmount: FormControl<string>;
  maxAmount: FormControl<string>;
  active: FormControl<boolean>;
}>;

/** An optional money text: blank or up to two decimals. */
export const optionalMoney: ValidatorFn[] = [Validators.pattern(MONEY_PATTERN)];

/** An optional whole number of basis points between {@code min} and {@code max}. */
export function basisPointsValidators(min: number, max = MAX_BASIS_POINTS): ValidatorFn[] {
  return [Validators.min(min), Validators.max(max), integerValidator];
}

/** A filled number must be a whole number. */
export function integerValidator(control: AbstractControl): ValidationErrors | null {
  const value = control.value;
  return value === null || value === undefined || value === '' || Number.isInteger(Number(value)) ? null : { integer: true };
}

/** Validator for the money text of a control: when filled it must be above zero. */
export function positiveMoney(control: AbstractControl): ValidationErrors | null {
  const minor = toMinorUnits(control.value);
  return minor === null || minor > 0 ? null : { positive: true };
}

/** A scope needs exactly the parts its level names (see the scope table of the contract). */
export function scopeValidator(group: AbstractControl): ValidationErrors | null {
  const value = (group as ScopeGroup).getRawValue();
  const errors: ValidationErrors = {};
  const needsFranchise = value.scopeLevel === 'FRANCHISE';
  const needsCity = value.scopeLevel === 'CITY_VERTICAL';
  const needsPlaceType = value.scopeLevel === 'PLACE_TYPE_VERTICAL';
  const needsEventType = value.scopeLevel === 'EVENT_TYPE_VERTICAL';
  // a named plan belongs to one application, and is either an existing plan (its code) or a new one (its name)
  const needsPlan = value.scopeLevel === 'PLAN';
  // an event type always belongs to a vertical, also on a franchise scope (where the vertical is otherwise optional)
  const namesEventType = !!(value.eventType ?? '').trim() && COMMISSION_EVENT_TYPE_LEVELS.includes(value.scopeLevel);
  const needsVertical = value.scopeLevel === 'CITY_VERTICAL' || value.scopeLevel === 'VERTICAL' || needsPlaceType || needsEventType || needsPlan
    || namesEventType;
  if (needsFranchise && !value.franchiseId.trim()) { errors['franchiseRequired'] = true; }
  if (needsCity && !value.cityCode.trim()) { errors['cityRequired'] = true; }
  if (needsPlaceType && !value.placeType) { errors['placeTypeRequired'] = true; }
  if (needsEventType && !(value.eventType ?? '').trim()) { errors['eventTypeRequired'] = true; }
  if (needsPlan && !(value.planCode ?? '').trim() && !(value.planName ?? '').trim()) { errors['planRequired'] = true; }
  if (needsVertical && !value.vertical.trim()) { errors['verticalRequired'] = true; }
  return Object.keys(errors).length ? errors : null;
}

/** The end day may not be before the start day. */
export function periodValidator(group: AbstractControl): ValidationErrors | null {
  const { effectiveFrom, effectiveTo } = (group as PeriodGroup).getRawValue();
  return effectiveFrom && effectiveTo && effectiveTo < effectiveFrom ? { dateOrder: true } : null;
}

export function buildScopeGroup(fb: NonNullableFormBuilder, level: ScopeLevel = 'PLATFORM'): ScopeGroup {
  return fb.group({
    scopeLevel: fb.control<ScopeLevel>(level, Validators.required),
    franchiseId: fb.control('', [Validators.pattern(FRANCHISE_ID_PATTERN)]),
    cityCode: fb.control('', [Validators.pattern(CODE_PATTERN)]),
    vertical: fb.control('', [Validators.pattern(CODE_PATTERN)]),
    placeType: fb.control<PlaceType | ''>(''),
    countryCode: fb.control('', [Validators.pattern(COUNTRY_CODE_PATTERN)]),
    eventType: fb.control('', [Validators.pattern(EVENT_TYPE_PATTERN)]),
    planCode: fb.control('', [Validators.pattern(PLAN_CODE_PATTERN)]),
    planName: fb.control('', [Validators.maxLength(MAX_PLAN_NAME)]),
  }, { validators: scopeValidator });
}

export function buildPeriodGroup(fb: NonNullableFormBuilder): PeriodGroup {
  return fb.group({
    effectiveFrom: fb.control('', [Validators.required, Validators.pattern(DAY_PATTERN)]),
    effectiveTo: fb.control('', [Validators.pattern(DAY_PATTERN)]),
  }, { validators: periodValidator });
}

/** The group-level check of fee terms; {@code payoutFee} is a payout rule's fee, whose percentage base must be the payout amount. */
export function feeTermsValidator(payoutFee: boolean): ValidatorFn {
  return (group: AbstractControl): ValidationErrors | null => {
    const v = (group as FeeTermsGroup).getRawValue();
    const errors: ValidationErrors = {};
    if (v.feeType === 'FIXED') {
      const minor = toMinorUnits(v.fixedAmount);
      if (minor === null || minor <= 0) { errors['fixedAmount'] = true; }
    } else {
      if (v.percentageBp === null || !Number.isInteger(v.percentageBp) || v.percentageBp < 1 || v.percentageBp > MAX_BASIS_POINTS) {
        errors['percentageBp'] = true;
      }
      if (!v.percentageBase) { errors['percentageBase'] = true; }
      if (payoutFee && v.percentageBase && v.percentageBase !== PAYOUT_FEE_BASE) { errors['payoutBase'] = true; }
      const min = toMinorUnits(v.minAmount);
      const max = toMinorUnits(v.maxAmount);
      if (min !== null && max !== null && min > max) { errors['minGreaterThanMax'] = true; }
    }
    if (v.gstTreatment !== 'NOT_APPLICABLE' && v.gstRateBp !== null
      && (!Number.isInteger(v.gstRateBp) || v.gstRateBp < 1 || v.gstRateBp > MAX_BASIS_POINTS)) {
      errors['gstRate'] = true;
    }
    return Object.keys(errors).length ? errors : null;
  };
}

export function buildFeeTermsGroup(fb: NonNullableFormBuilder, payoutFee = false): FeeTermsGroup {
  return fb.group({
    feeType: fb.control<FeeType>('FIXED', Validators.required),
    fixedAmount: fb.control('', optionalMoney),
    percentageBp: fb.control<number | null>(null),
    percentageBase: fb.control<PercentageBase | ''>(payoutFee ? PAYOUT_FEE_BASE : ''),
    minAmount: fb.control('', optionalMoney),
    maxAmount: fb.control('', optionalMoney),
    gstTreatment: fb.control<GstTreatment>('NOT_APPLICABLE', Validators.required),
    gstRateBp: fb.control<number | null>(null),
  }, { validators: feeTermsValidator(payoutFee) });
}

export function feeTermsToForm(terms: FeeTerms): ReturnType<FeeTermsGroup['getRawValue']> {
  return {
    feeType: terms.feeType,
    fixedAmount: moneyToText(terms.fixedAmount),
    percentageBp: terms.percentageBp,
    percentageBase: terms.percentageBase ?? '',
    minAmount: moneyToText(terms.minAmount),
    maxAmount: moneyToText(terms.maxAmount),
    gstTreatment: terms.gstTreatment,
    gstRateBp: terms.gstRateBp,
  };
}

export function scopeToForm(scope: RuleScope): ReturnType<ScopeGroup['getRawValue']> {
  return {
    scopeLevel: scope.level, franchiseId: scope.franchiseId ?? '', cityCode: scope.cityCode ?? '', vertical: scope.vertical ?? '',
    placeType: scope.placeType ?? '', countryCode: scope.countryCode ?? '', eventType: scope.eventType ?? '',
    // the plan is picked by its code; the name stays blank so saving a new version does not rename the plan
    planCode: scope.planCode ?? '', planName: '',
  };
}

/** The scope part of a request: only the parts the level names, codes upper-case. */
export function toScopeRequest(value: ReturnType<ScopeGroup['getRawValue']>): ScopeRequest {
  const request: ScopeRequest = { scopeLevel: value.scopeLevel };
  const franchiseId = value.franchiseId.trim();
  const cityCode = value.cityCode.trim().toUpperCase();
  const vertical = value.vertical.trim().toUpperCase();
  if (value.scopeLevel === 'FRANCHISE') {
    if (franchiseId) { request.franchiseId = franchiseId; }
    if (vertical) { request.vertical = vertical; }
  } else if (value.scopeLevel === 'CITY_VERTICAL') {
    request.cityCode = cityCode;
    request.vertical = vertical;
  } else if (value.scopeLevel === 'PLACE_TYPE_VERTICAL') {
    if (value.placeType) { request.placeType = value.placeType; }
    const countryCode = value.countryCode.trim().toUpperCase();
    if (countryCode) { request.countryCode = countryCode; }
    request.vertical = vertical;
  } else if (value.scopeLevel === 'EVENT_TYPE_VERTICAL') {
    request.eventType = (value.eventType ?? '').trim().toUpperCase();
    request.vertical = vertical;
  } else if (value.scopeLevel === 'PLAN') {
    // no franchise, city, place type or country: a named plan is of one application only
    request.vertical = vertical;
    const planCode = (value.planCode ?? '').trim().toUpperCase();
    const planName = (value.planName ?? '').trim();
    if (planCode) { request.planCode = planCode; }
    if (planName) { request.planName = planName; }
  } else if (value.scopeLevel === 'VERTICAL') {
    request.vertical = vertical;
  }
  // a franchise, named plan, city or place-type commission plan may be for one event type only
  const eventType = (value.eventType ?? '').trim().toUpperCase();
  if (eventType && value.scopeLevel !== EVENT_TYPE_LEVEL && COMMISSION_EVENT_TYPE_LEVELS.includes(value.scopeLevel)) {
    request.eventType = eventType;
  }
  return request;
}

export function toPeriodRequest(value: ReturnType<PeriodGroup['getRawValue']>, version?: number | null): PeriodRequest {
  const request: PeriodRequest = { effectiveFrom: value.effectiveFrom };
  if (value.effectiveTo) { request.effectiveTo = value.effectiveTo; }
  if (version !== null && version !== undefined) { request.version = version; }
  return request;
}

/**
 * The fee terms of a request: a FIXED fee carries no percentage parts, a percentage fee no fixed amount; no GST rate without GST.
 * The amounts are `{ code, value }` in {@code currency} (the rule's currency).
 */
export function toFeeTermsRequest(value: ReturnType<FeeTermsGroup['getRawValue']>, currency: string): FeeTermsRequest {
  const gstApplies = value.gstTreatment !== 'NOT_APPLICABLE';
  const base = { feeType: value.feeType, gstTreatment: value.gstTreatment, gstRateBp: gstApplies ? value.gstRateBp : null };
  if (value.feeType === 'FIXED') {
    return compact({ ...base, fixedAmount: moneyToAmount(value.fixedAmount, currency) }) as FeeTermsRequest;
  }
  return compact({
    ...base,
    percentageBp: value.percentageBp,
    percentageBase: value.percentageBase,
    minAmount: moneyToAmount(value.minAmount, currency),
    maxAmount: moneyToAmount(value.maxAmount, currency),
  }) as FeeTermsRequest;
}

export function buildLineGroup(fb: NonNullableFormBuilder, party: LineParty = 'PLATFORM'): LineGroup {
  return fb.group({
    party: fb.control<LineParty>(party, Validators.required),
    valueType: fb.control<ValueType>('PERCENTAGE', Validators.required),
    basisPoints: fb.control<number | null>(null, basisPointsValidators(0)),
    fixedAmount: fb.control('', optionalMoney),
    minAmount: fb.control('', optionalMoney),
    maxAmount: fb.control('', optionalMoney),
    active: fb.control(true),
  }, { validators: lineValidator });
}

/** One plan line: a PERCENTAGE needs its basis points, a FIXED line a positive amount, a referrer line is a percentage of zero. */
export function lineValidator(group: AbstractControl): ValidationErrors | null {
  const v = (group as LineGroup).getRawValue();
  const errors: ValidationErrors = {};
  if (v.valueType === 'PERCENTAGE') {
    if (v.basisPoints === null || !Number.isInteger(v.basisPoints) || v.basisPoints < 0 || v.basisPoints > MAX_BASIS_POINTS) { errors['basisPoints'] = true; }
    const min = toMinorUnits(v.minAmount);
    const max = toMinorUnits(v.maxAmount);
    if (min !== null && max !== null && min > max) { errors['minGreaterThanMax'] = true; }
  } else {
    const minor = toMinorUnits(v.fixedAmount);
    if (minor === null || minor <= 0) { errors['fixedAmount'] = true; }
  }
  if (v.party === REFERRER_PARTY && (v.valueType !== 'PERCENTAGE' || v.basisPoints !== 0)) { errors['referrerZero'] = true; }
  return Object.keys(errors).length ? errors : null;
}

/** The lines of a plan: 1 to 20, a party only once. */
export function linesValidator(array: AbstractControl): ValidationErrors | null {
  const controls = (array as FormArray<LineGroup>).controls;
  const errors: ValidationErrors = {};
  if (controls.length < 1 || controls.length > MAX_PLAN_LINES) { errors['lineCount'] = true; }
  const parties = controls.map((c) => c.controls.party.value);
  if (new Set(parties).size !== parties.length) { errors['duplicateParty'] = true; }
  return Object.keys(errors).length ? errors : null;
}

export function lineToForm(line: CommissionLine): ReturnType<LineGroup['getRawValue']> {
  return {
    party: line.party,
    valueType: line.valueType,
    basisPoints: line.basisPoints,
    fixedAmount: moneyToText(line.fixedAmount),
    minAmount: moneyToText(line.minAmount),
    maxAmount: moneyToText(line.maxAmount),
    active: line.active,
  };
}

/** One line of a plan request; its amounts are `{ code, value }` in {@code currency}. */
export function toLineRequest(value: ReturnType<LineGroup['getRawValue']>, currency: string): CommissionLineRequest {
  const base = { party: value.party, valueType: value.valueType, active: value.active };
  if (value.valueType === 'FIXED') {
    return compact({ ...base, fixedAmount: moneyToAmount(value.fixedAmount, currency) }) as CommissionLineRequest;
  }
  return compact({
    ...base, basisPoints: value.basisPoints, minAmount: moneyToAmount(value.minAmount, currency), maxAmount: moneyToAmount(value.maxAmount, currency),
  }) as CommissionLineRequest;
}

/** The currency of a rule read back from its amounts (the first one that names a code), else {@code fallback}. */
export function currencyOfAmounts(amounts: readonly RouAmountLike[], fallback: string): string {
  for (const amount of amounts) {
    const code = rouAmountCode(amount);
    if (code) {
      return code;
    }
  }
  return fallback;
}

/** A currency code is three letters. */
export const currencyValidators: ValidatorFn[] = [Validators.pattern(CURRENCY_PATTERN)];

/** Agent share bounds of a plan: when both are given the lower may not exceed the upper. */
export function agentBoundsValidator(group: AbstractControl): ValidationErrors | null {
  const min = group.get('agentMinBp')?.value as number | null | undefined;
  const max = group.get('agentMaxBp')?.value as number | null | undefined;
  return min !== null && min !== undefined && max !== null && max !== undefined && min > max ? { agentBounds: true } : null;
}

/** A referral rate: a PERCENTAGE needs basis points (0..10000), a FIXED rate an amount above zero; caps only for a percentage. */
export function referralRateValidator(group: AbstractControl): ValidationErrors | null {
  const v = group.getRawValue() as { valueType: ValueType; basisPoints: number | null; fixedAmount: string; minAmount: string; maxAmount: string };
  const errors: ValidationErrors = {};
  if (v.valueType === 'PERCENTAGE') {
    if (v.basisPoints === null || !Number.isInteger(v.basisPoints) || v.basisPoints < 0 || v.basisPoints > MAX_BASIS_POINTS) { errors['basisPoints'] = true; }
    const min = toMinorUnits(v.minAmount);
    const max = toMinorUnits(v.maxAmount);
    if (min !== null && max !== null && min > max) { errors['minGreaterThanMax'] = true; }
  } else {
    const minor = toMinorUnits(v.fixedAmount);
    if (minor === null || minor <= 0) { errors['fixedAmount'] = true; }
  }
  return Object.keys(errors).length ? errors : null;
}

/** A payout rule needs a minimum, a fee, or both. */
export function payoutRuleValidator(group: AbstractControl): ValidationErrors | null {
  const v = group.getRawValue() as { minimumAmount: string; hasFee: boolean };
  return !v.hasFee && toMinorUnits(v.minimumAmount) === null ? { minimumOrFee: true } : null;
}
