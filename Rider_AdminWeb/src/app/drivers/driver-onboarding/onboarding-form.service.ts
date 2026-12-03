import { Injectable, inject } from '@angular/core';
import { AbstractControl, FormControl, FormGroup, ValidationErrors, ValidatorFn, Validators } from '@angular/forms';
import {
  ONBOARDING_EMAIL_PATTERN,
  ONBOARDING_ERROR_KEYS,
  ONBOARDING_NO_ANSWER,
} from './onboarding-schema.constants';
import { ROU_PHONE_DEFAULT_COUNTRY, ROU_PHONE_FALLBACK_COUNTRY, rouPhoneValidator, rouReadSetting } from 'rou-shared-lib';
import { OnboardingAnswer, OnboardingSchemaField, OnboardingSchemaStep } from './onboarding-schema.models';
import { optionLabel } from './driver-onboarding.helpers';

/** A translated-error description: the i18n key and its parameters, or the form author's own message. */
export interface OnboardingFieldError {
  key?: string;
  params?: Record<string, number>;
  message?: string;
}

/**
 * Turns a published onboarding form into an Angular form and back: one control per field (keyed by the field key),
 * validators that mirror the service's own checks, and the answers payload. Pure logic, no HTTP.
 */
@Injectable({ providedIn: 'root' })
export class OnboardingFormService {
  /** Country a phone number without a country code is read in (the app default). */
  private readonly defaultPhoneCountrySetting = inject(ROU_PHONE_DEFAULT_COUNTRY, { optional: true });
  /** The app's default phone country now (it may follow the current organization). */
  private get defaultPhoneCountry(): string {
    return rouReadSetting(this.defaultPhoneCountrySetting, ROU_PHONE_FALLBACK_COUNTRY);
  }

  buildForm(steps: OnboardingSchemaStep[]): FormGroup {
    const controls: Record<string, FormControl> = {};
    for (const step of steps) {
      for (const field of step.fields) {
        controls[field.key] = new FormControl<OnboardingAnswer>(field.type === 'CHECKBOX' ? false : null, this.validatorsFor(field));
      }
    }
    return new FormGroup(controls);
  }

  /** Marks one step's controls as touched and reports whether every one of them is valid. */
  validateStep(form: FormGroup, step: OnboardingSchemaStep): boolean {
    let valid = true;
    for (const field of step.fields) {
      const control = form.get(field.key);
      if (!control) continue;
      control.markAsTouched();
      if (control.invalid) valid = false;
    }
    return valid;
  }

  /** The first problem with a control, shown under its field; null while it is valid or untouched. */
  errorFor(field: OnboardingSchemaField, control: AbstractControl | null): OnboardingFieldError | null {
    if (!control || !control.touched || !control.errors) return null;
    const errors = control.errors;
    if (errors['required']) return { key: ONBOARDING_ERROR_KEYS.required };
    if (errors['phone']) return { key: ONBOARDING_ERROR_KEYS.phone };
    if (errors['email']) return { key: ONBOARDING_ERROR_KEYS.email };
    if (errors['pattern']) return field.patternErrorMessage ? { message: field.patternErrorMessage } : { key: ONBOARDING_ERROR_KEYS.pattern };
    if (errors['min']) return { key: ONBOARDING_ERROR_KEYS.min, params: { min: errors['min'].min } };
    if (errors['max']) return { key: ONBOARDING_ERROR_KEYS.max, params: { max: errors['max'].max } };
    if (errors['minlength']) return { key: ONBOARDING_ERROR_KEYS.minlength, params: { min: errors['minlength'].requiredLength } };
    if (errors['maxlength']) return { key: ONBOARDING_ERROR_KEYS.maxlength, params: { max: errors['maxlength'].requiredLength } };
    return { key: ONBOARDING_ERROR_KEYS.pattern };
  }

  /** Answers to save: every answered field, numbers as numbers, nothing for an empty field. */
  toAnswers(form: FormGroup, steps: OnboardingSchemaStep[]): Record<string, OnboardingAnswer> {
    const answers: Record<string, OnboardingAnswer> = {};
    for (const step of steps) {
      for (const field of step.fields) {
        const value = form.get(field.key)?.value as OnboardingAnswer | undefined;
        if (value === null || value === undefined || value === '') continue;
        if (field.type === 'CHECKBOX' && value === false && !field.required) continue;
        answers[field.key] = (field.type === 'NUMBER' || field.type === 'CURRENCY') ? Number(value) : value;
      }
    }
    return answers;
  }

  /** How an answer reads on the review step. DOCUMENT answers are ids, so the page passes the uploaded file name. */
  displayValue(field: OnboardingSchemaField, value: OnboardingAnswer | undefined, documentName?: string): string {
    if (field.type === 'DOCUMENT') return value ? (documentName || String(value)) : ONBOARDING_NO_ANSWER;
    if (field.type === 'CHECKBOX') return value === true ? '✓' : ONBOARDING_NO_ANSWER;
    if (value === null || value === undefined || value === '') return ONBOARDING_NO_ANSWER;
    return field.type === 'SELECT' ? optionLabel(field, String(value)) : String(value);
  }

  private validatorsFor(field: OnboardingSchemaField): ValidatorFn[] {
    const validators: ValidatorFn[] = [];
    if (field.required) validators.push(field.type === 'CHECKBOX' ? Validators.requiredTrue : Validators.required);
    if (field.type === 'NUMBER' || field.type === 'CURRENCY') {
      if (field.minValue != null) validators.push(Validators.min(field.minValue));
      if (field.maxValue != null) validators.push(Validators.max(field.maxValue));
    }
    if (field.type === 'TEXT' || field.type === 'PHONE' || field.type === 'EMAIL') {
      if (field.minLength != null) validators.push(Validators.minLength(field.minLength));
      if (field.maxLength != null) validators.push(Validators.maxLength(field.maxLength));
    }
    if (field.pattern) {
      validators.push(Validators.pattern(field.pattern));
    } else if (field.type === 'PHONE') {
      validators.push(rouPhoneValidator(this.defaultPhoneCountry));
    } else if (field.type === 'EMAIL') {
      validators.push(builtIn(ONBOARDING_EMAIL_PATTERN, 'email'));
    }
    return validators;
  }
}

/** Validator for a built-in pattern; an empty value is left to `required`. */
function builtIn(pattern: RegExp, errorKey: string): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const value = control.value as string | null;
    return !value || pattern.test(value) ? null : { [errorKey]: true };
  };
}
