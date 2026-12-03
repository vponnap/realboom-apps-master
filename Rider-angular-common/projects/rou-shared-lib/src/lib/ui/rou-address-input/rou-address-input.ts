import { Component, Input, forwardRef, inject } from '@angular/core';
import { ControlValueAccessor, NG_VALIDATORS, NG_VALUE_ACCESSOR, ValidationErrors, Validator } from '@angular/forms';
import { RouAddress } from './rou-address.model';
import { ROU_ADDRESS_DEFAULT_COUNTRY, ROU_INDIAN_PINCODE_PATTERN, rouEmptyAddress } from './rou-address-input.constants';
import { ROU_ADDRESS_INPUT_DEFAULT_TEXTS, ROU_ADDRESS_INPUT_TEXTS, RouAddressInputTexts } from './rou-address-input.texts';

export type RouAddressErrorField = 'lines' | 'city' | 'state' | 'pincode';

/**
 * Structured address form control (ControlValueAccessor + Validator) for an RouAddress value.
 * The library has no translation dependency: pass `label` per usage, or provide
 * ROU_ADDRESS_INPUT_TEXTS once for the app-wide field labels, placeholders and messages.
 */
@Component({
  selector: 'rou-address-input',
  standalone: false,
  templateUrl: './rou-address-input.html',
  styleUrl: './rou-address-input.scss',
  providers: [
    { provide: NG_VALUE_ACCESSOR, useExisting: forwardRef(() => RouAddressInput), multi: true },
    { provide: NG_VALIDATORS, useExisting: forwardRef(() => RouAddressInput), multi: true },
  ],
})
export class RouAddressInput implements ControlValueAccessor, Validator {
  readonly texts: RouAddressInputTexts =
    inject(ROU_ADDRESS_INPUT_TEXTS, { optional: true }) ?? ROU_ADDRESS_INPUT_DEFAULT_TEXTS;

  /** Caller-supplied label; empty falls back to ROU_ADDRESS_INPUT_TEXTS.label(). */
  @Input() label = '';
  @Input() variant: 'default' | 'compact' = 'default';
  @Input() disabled = false;
  @Input() isRequired = false;
  @Input() showLandmark = true;
  /** India-only today; kept as an input rather than hardcoded in case that changes. */
  @Input() country = ROU_ADDRESS_DEFAULT_COUNTRY;

  private _value: RouAddress = rouEmptyAddress();
  @Input()
  set value(value: RouAddress | null | undefined) {
    this._value = { ...rouEmptyAddress(), ...(value ?? {}) };
  }
  get value(): RouAddress {
    return this._value;
  }

  touched = false;

  private onChange: (value: RouAddress) => void = () => {};
  private onTouched: () => void = () => {};

  get displayLabel(): string {
    return this.label || this.texts.label();
  }

  writeValue(value: RouAddress | null): void {
    this._value = { ...rouEmptyAddress(), ...(value ?? {}) };
  }

  registerOnChange(fn: (value: RouAddress) => void): void {
    this.onChange = fn;
  }

  registerOnTouched(fn: () => void): void {
    this.onTouched = fn;
  }

  setDisabledState(isDisabled: boolean): void {
    this.disabled = isDisabled;
  }

  validate(): ValidationErrors | null {
    const errors: ValidationErrors = {};

    if (this.isRequired) {
      if (!this._value.lines?.trim()) errors['linesRequired'] = true;
      if (!this._value.city?.trim()) errors['cityRequired'] = true;
      if (!this._value.state?.trim()) errors['stateRequired'] = true;
      if (!this._value.pincode?.trim()) errors['pincodeRequired'] = true;
    }

    if (this._value.pincode && !ROU_INDIAN_PINCODE_PATTERN.test(this._value.pincode)) {
      errors['pincodePattern'] = true;
    }

    return Object.keys(errors).length ? errors : null;
  }

  updateField(field: keyof RouAddress, rawValue: string): void {
    if (field === 'pincode') {
      this._value = { ...this._value, pincode: rawValue.replace(/\D/g, '').slice(0, 6) };
    } else {
      this._value = { ...this._value, [field]: rawValue };
    }
    this.onChange(this._value);
  }

  onBlur(): void {
    this.touched = true;
    this.onTouched();
  }

  get hasError(): boolean {
    return this.touched && this.validate() !== null;
  }

  fieldError(field: RouAddressErrorField): string {
    if (!this.touched) return '';
    const errors = this.validate();
    if (!errors) return '';
    if (field === 'lines' && errors['linesRequired']) return this.texts.linesRequired();
    if (field === 'city' && errors['cityRequired']) return this.texts.cityRequired();
    if (field === 'state' && errors['stateRequired']) return this.texts.stateRequired();
    if (field === 'pincode' && errors['pincodeRequired']) return this.texts.pincodeRequired();
    if (field === 'pincode' && errors['pincodePattern']) return this.texts.pincodeInvalid();
    return '';
  }
}
