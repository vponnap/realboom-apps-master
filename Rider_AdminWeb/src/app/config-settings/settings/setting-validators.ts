import { AbstractControl, ValidationErrors, ValidatorFn, Validators } from '@angular/forms';
import { VALUE_MAX } from './config-settings.constants';
import { SettingDefinition, SettingPayloadValue } from './config-settings.models';

/**
 * Value validators built from a catalog definition. Error keys: `required`, `number`, `integer`, `range`
 * ({min,max}), `enum`, `length` ({min,max}), `json`, `maxlength`. Messages are produced by the screen (translated).
 */

function num(text: string | null | undefined): number | null {
  if (text === null || text === undefined || text === '') return null;
  const n = Number(text);
  return Number.isFinite(n) ? n : null;
}

export function boundsOf(def: SettingDefinition): { min: number | null; max: number | null } {
  return { min: num(def.min), max: num(def.max) };
}

function rangeValidator(def: SettingDefinition): ValidatorFn {
  const { min, max } = boundsOf(def);
  return (control: AbstractControl): ValidationErrors | null => {
    const n = num(String(control.value ?? '').trim());
    if (n === null) return null;
    if ((min !== null && n < min) || (max !== null && n > max)) return { range: { min, max } };
    return null;
  };
}

function lengthValidator(def: SettingDefinition): ValidatorFn {
  const { min, max } = boundsOf(def);
  return (control: AbstractControl): ValidationErrors | null => {
    const len = String(control.value ?? '').length;
    if ((min !== null && len < min) || (max !== null && len > max)) return { length: { min, max } };
    return null;
  };
}

export function jsonValidator(control: AbstractControl): ValidationErrors | null {
  const text = String(control.value ?? '').trim();
  if (!text) return null;
  try {
    JSON.parse(text);
    return null;
  } catch {
    return { json: true };
  }
}

function pattern(re: RegExp, error: string): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const text = String(control.value ?? '').trim();
    return !text || re.test(text) ? null : { [error]: true };
  };
}

function enumValidator(values: readonly string[]): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const text = String(control.value ?? '');
    return !text || values.includes(text) ? null : { enum: true };
  };
}

export function valueValidators(def: SettingDefinition): ValidatorFn[] {
  const base: ValidatorFn[] = [Validators.required, Validators.maxLength(VALUE_MAX)];
  switch (def.valueType) {
    case 'INT':
      return [...base, pattern(/^-?\d+$/, 'integer'), rangeValidator(def)];
    case 'DURATION_SECONDS':
      return [...base, pattern(/^\d+$/, 'integer'), rangeValidator(def)];
    case 'DECIMAL':
      return [...base, pattern(/^-?\d+(\.\d+)?$/, 'number'), rangeValidator(def)];
    case 'BOOLEAN':
      return [...base, enumValidator(['true', 'false'])];
    case 'ENUM':
      return [...base, enumValidator(def.enumValues ?? [])];
    case 'STRING':
      return [...base, lengthValidator(def)];
    case 'JSON':
      return [...base, jsonValidator];
    default:
      return base;
  }
}

/** The text a form control holds for a stored value (JSON is pretty-printed for editing). */
export function toFormText(def: SettingDefinition, stored: string | null | undefined): string {
  if (stored === null || stored === undefined) return '';
  if (def.valueType === 'JSON') {
    try {
      return JSON.stringify(JSON.parse(stored), null, 2);
    } catch {
      return stored;
    }
  }
  return stored;
}

/** Converts the form text into the JSON value sent to the server (numbers/booleans/parsed JSON). */
export function toPayloadValue(def: SettingDefinition, text: string): SettingPayloadValue {
  const trimmed = text.trim();
  switch (def.valueType) {
    case 'INT':
    case 'DURATION_SECONDS':
    case 'DECIMAL': {
      const n = Number(trimmed);
      return Number.isFinite(n) ? n : trimmed;
    }
    case 'BOOLEAN':
      return trimmed.toLowerCase() === 'true';
    case 'JSON':
      return JSON.parse(trimmed) as SettingPayloadValue;
    case 'ENUM':
      return trimmed;
    default:
      return text;
  }
}
