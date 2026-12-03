import { AbstractControl, FormControl, FormGroup, ValidationErrors, ValidatorFn, Validators } from '@angular/forms';
import { getCountries, getCountryCallingCode } from 'libphonenumber-js';
import {
  DATE_OF_BIRTH_FIELD_KEY,
  DEFAULT_MINIMUM_AGE_YEARS,
  E164_PATTERN,
  HEIGHT_RANGE_CM,
  MAXIMUM_AGE_YEARS,
  PHONE_FIELD_TYPE,
  REJECTION_KEYS,
  REJECTION_RULES,
} from './register.constants';
import { RegisterAnswers, RegisterField, RegisterSchema } from './register.models';

/** Field types the form can show. A DOCUMENT field cannot be answered before the account exists, so it is left out. */
const SUPPORTED_TYPES: ReadonlySet<RegisterField['type']> = new Set(['TEXT', 'NUMBER', 'DATE', 'SELECT', 'CHECKBOX', 'PHONE', 'EMAIL', 'CURRENCY']);

/** Every answerable field of the schema, in order (steps are flattened: a sign-up is one short form). */
export function fieldsOf(schema: RegisterSchema | null | undefined): RegisterField[] {
  return (schema?.steps ?? []).flatMap((step) => step.fields ?? []).filter((field) => SUPPORTED_TYPES.has(field.type));
}

/**
 * A mobile number as the onboarding service wants it (`+` and digits). Spaces, dashes, dots and brackets are dropped; a number that
 * starts `+` or `00` keeps its own country code, one without is a national number and gets `defaultCountryCode` (a leading `0`
 * trunk digit is dropped first). Returns null when the result is not a plausible number.
 */
export function toE164(raw: unknown, defaultCountryCode: string): string | null {
  const text = String(raw ?? '').trim();
  if (!text) return null;
  const kept = text.replace(/[^\d+]/g, '');
  let international: string;
  if (kept.startsWith('+')) {
    international = `+${kept.replace(/\D/g, '')}`;
  } else if (kept.startsWith('00')) {
    international = `+${kept.slice(2)}`;
  } else {
    international = `+${defaultCountryCode.replace(/\D/g, '')}${kept.replace(/^0+/, '')}`;
  }
  return E164_PATTERN.test(international) ? international : null;
}

/** Fails (`phone`) when the value cannot be turned into an international number; an empty value is left to `required`. */
export function phoneValidator(defaultCountryCode: string): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const value = control.value;
    if (value === null || value === undefined || String(value).trim() === '') return null;
    return toE164(value, defaultCountryCode) ? null : { phone: true };
  };
}

/** `yyyy-MM-dd` of a date in the local calendar (what a date input shows and sends). */
export function isoDate(date: Date): string {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
}

/**
 * The latest and earliest date the date-of-birth input offers: the youngest accepted age ago (so the calendar opens there, not on
 * today) and the oldest age we take.
 */
export function birthDateBounds(minimumAgeYears: number = DEFAULT_MINIMUM_AGE_YEARS, today: Date = new Date()): { max: string; min: string } {
  const youngest = new Date(today.getFullYear() - Math.max(0, minimumAgeYears), today.getMonth(), today.getDate());
  const oldest = new Date(today.getFullYear() - MAXIMUM_AGE_YEARS, today.getMonth(), today.getDate());
  return { max: isoDate(youngest > today ? today : youngest), min: isoDate(oldest) };
}

/**
 * A date of birth must be in the past (`future`) and at least the minimum age ago (`minAge`). An empty or unreadable value is left to
 * `required` and to the browser's own date input. The server applies the same rules and has the last word.
 */
export function birthDateValidator(minimumAgeYears: number = DEFAULT_MINIMUM_AGE_YEARS, today: Date = new Date()): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const value = control.value;
    if (value === null || value === undefined || String(value).trim() === '') return null;
    const born = String(value).trim();
    if (!/^\d{4}-\d{2}-\d{2}$/.test(born)) return null;
    // A date after the youngest accepted birth date (which includes every future date) is the minimum-age message.
    if (minimumAgeYears > 0) {
      const youngest = isoDate(new Date(today.getFullYear() - minimumAgeYears, today.getMonth(), today.getDate()));
      if (born > youngest) return { minAge: minimumAgeYears };
    }
    if (born >= isoDate(today)) return { future: true };
    return null;
  };
}

/** The calling code of a country's phone numbers without the plus, or '' for an unknown country. */
function callingCodeDigits(iso: string): string {
  try {
    return getCountryCallingCode(iso as Parameters<typeof getCountryCallingCode>[0]);
  } catch {
    return '';
  }
}

/**
 * The country the phone picker starts on, from the deployment's calling code ("+91"). The app's own default country wins when it
 * has that calling code (so "+1" gives the US, not another "+1" country); otherwise the first country with it; with no match, the app's.
 */
export function countryForCallingCode(callingCode: string | null | undefined, preferredIso: string): string {
  const digits = String(callingCode ?? '').replace(/\D/g, '');
  const preferred = preferredIso.toUpperCase();
  if (!digits || callingCodeDigits(preferred) === digits) return preferred;
  return getCountries().find((iso) => callingCodeDigits(iso) === digits) ?? preferred;
}

/** The validators a field's rules ask for. */
export function validatorsFor(field: RegisterField, defaultCountryCode = '+91'): ValidatorFn[] {
  const validators: ValidatorFn[] = [];
  if (field.type === PHONE_FIELD_TYPE) validators.push(phoneValidator(defaultCountryCode));
  if (field.type === 'DATE' && field.key === DATE_OF_BIRTH_FIELD_KEY) validators.push(birthDateValidator());
  if (field.required) validators.push(field.type === 'CHECKBOX' ? Validators.requiredTrue : Validators.required);
  if (field.type === 'EMAIL') validators.push(Validators.email);
  if (field.minLength != null) validators.push(Validators.minLength(field.minLength));
  if (field.maxLength != null) validators.push(Validators.maxLength(field.maxLength));
  if (field.minValue != null) validators.push(Validators.min(field.minValue));
  if (field.maxValue != null) validators.push(Validators.max(field.maxValue));
  if (field.pattern && field.type !== PHONE_FIELD_TYPE) validators.push(safePattern(field.pattern));
  return validators;
}

/** A schema's own regex; one that does not compile is ignored instead of breaking the form. */
function safePattern(pattern: string): ValidatorFn {
  let regex: RegExp;
  try {
    regex = new RegExp(pattern);
  } catch {
    return () => null;
  }
  return (control: AbstractControl): ValidationErrors | null => {
    const value = control.value;
    return value === null || value === undefined || value === '' || regex.test(String(value)) ? null : { pattern: true };
  };
}

/** A form with one control per field, empty to begin with. */
export function buildForm(fields: readonly RegisterField[], defaultCountryCode = '+91'): FormGroup {
  const controls: Record<string, FormControl> = {};
  for (const field of fields) {
    controls[field.key] = new FormControl(field.type === 'CHECKBOX' ? false : '', { nonNullable: true, validators: validatorsFor(field, defaultCountryCode) });
  }
  return new FormGroup(controls);
}

/** The answers to send: blanks are left out, numbers are numbers, a yes/no is a boolean and a date is `yyyy-MM-dd`. */
export function answersFrom(fields: readonly RegisterField[], value: Record<string, unknown>, defaultCountryCode = '+91'): RegisterAnswers {
  const answers: RegisterAnswers = {};
  for (const field of fields) {
    const raw = value[field.key];
    if (field.type === 'CHECKBOX') {
      answers[field.key] = raw === true;
    } else if (raw === null || raw === undefined || String(raw).trim() === '') {
      continue;
    } else if (field.type === 'NUMBER' || field.type === 'CURRENCY') {
      const number = Number(raw);
      if (Number.isFinite(number)) answers[field.key] = number;
    } else if (field.type === 'DATE') {
      answers[field.key] = toIsoDate(raw);
    } else if (field.type === PHONE_FIELD_TYPE) {
      answers[field.key] = toE164(raw, defaultCountryCode) ?? String(raw).trim();
    } else {
      answers[field.key] = String(raw).trim();
    }
  }
  return answers;
}

function toIsoDate(raw: unknown): string {
  if (raw instanceof Date) {
    const month = String(raw.getMonth() + 1).padStart(2, '0');
    const day = String(raw.getDate()).padStart(2, '0');
    return `${raw.getFullYear()}-${month}-${day}`;
  }
  return String(raw);
}

/** The code a failed call carries (`errorCode` of the onboarding envelope or UAM's `errorCode`), or null. */
export function errorCodeOf(error: unknown): string | null {
  const body = (error as { error?: { errorCode?: unknown } } | null)?.error;
  return typeof body?.errorCode === 'string' ? body.errorCode : null;
}

/** The text a failed call carries, or null. API data: shown as sent. */
export function errorTextOf(error: unknown): string | null {
  const body = (error as { error?: { message?: unknown; detail?: unknown } } | null)?.error;
  const text = body?.message ?? body?.detail;
  return typeof text === 'string' && text.trim() ? text : null;
}

/** One thing the server found wrong with the submitted details: which field (its label) and the rule it broke, as the server worded it. */
export interface RejectionIssue {
  field: string;
  rule: string;
}

/** Splits a rejection reason such as `Mobile Number: must be a valid phone number; Live selfie: is required` into its parts. */
export function parseRejection(reason: string | null | undefined): RejectionIssue[] {
  return String(reason ?? '')
    .split(';')
    .map((part) => part.trim())
    .filter(Boolean)
    .map((part) => {
      const at = part.indexOf(':');
      return at < 0 ? { field: '', rule: part } : { field: part.slice(0, at).trim(), rule: part.slice(at + 1).trim() };
    });
}

/** The translation key and parameters that put one issue into words (an unknown rule is shown as the server sent it). */
export function describeIssue(issue: RejectionIssue, example: string): { key: string; params: Record<string, string | number> } {
  const params: Record<string, string | number> = { field: issue.field, reason: issue.rule, example };
  if (issue.rule === REJECTION_RULES.required) return { key: REJECTION_KEYS.required, params };
  if (issue.rule === REJECTION_RULES.phone) return { key: REJECTION_KEYS.phone, params };
  if (issue.rule === REJECTION_RULES.email) return { key: REJECTION_KEYS.email, params };
  if (issue.rule === REJECTION_RULES.notPast) return { key: REJECTION_KEYS.notPast, params };
  if (issue.rule === REJECTION_RULES.invalidDate) return { key: REJECTION_KEYS.invalidDate, params };
  if (issue.rule === REJECTION_RULES.invalidChoice) return { key: REJECTION_KEYS.invalidChoice, params };
  if (issue.rule === REJECTION_RULES.height) return { key: REJECTION_KEYS.height, params: { ...params, ...HEIGHT_RANGE_CM } };
  if (issue.rule.startsWith(REJECTION_RULES.tooYoungPrefix)) {
    const years = issue.rule.slice(REJECTION_RULES.tooYoungPrefix.length).replace(/\D/g, '') || String(DEFAULT_MINIMUM_AGE_YEARS);
    return { key: REJECTION_KEYS.tooYoung, params: { ...params, years } };
  }
  return { key: REJECTION_KEYS.other, params };
}
