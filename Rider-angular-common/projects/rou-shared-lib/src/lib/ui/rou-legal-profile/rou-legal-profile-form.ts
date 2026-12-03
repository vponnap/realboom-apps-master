import { ChangeDetectorRef, Component, Input, forwardRef, inject } from '@angular/core';
import { ControlValueAccessor, NG_VALIDATORS, NG_VALUE_ACCESSOR, ValidationErrors, Validator } from '@angular/forms';
import { ROU_ENTITY_TYPES, ROU_GENERAL_TAX_ID, ROU_LEGAL_PROFILE_LIMITS } from './rou-legal-profile.constants';
import {
  RouLegalAddress, RouLegalAddressKind, RouLegalProfile, RouLegalProfileError, RouLegalProfileOption, RouTaxIdType,
} from './rou-legal-profile.model';
import { rouEmptyLegalProfile, rouHasNoPostalCodes, rouLegalProfileErrors, rouTaxIdType, rouTaxIdTypesFor } from './rou-legal-profile.rules';
import { ROU_LEGAL_PROFILE_DEFAULT_TEXTS, ROU_LEGAL_PROFILE_TEXTS, RouLegalProfileTexts } from './rou-legal-profile.texts';

/**
 * Edits the legal entity behind an organization or a franchise (RouLegalProfile): entity, tax ids and the registered and
 * operating addresses, each checked by its country with the same rules as the services. A ControlValueAccessor and
 * Validator: the control is invalid while any rule fails. Errors show once a field was left, or all at once with
 * `showAllErrors` (after a save attempt). `countries` is the app's list of countries by name.
 */
@Component({
  selector: 'rou-legal-profile-form',
  standalone: false,
  templateUrl: './rou-legal-profile-form.html',
  styleUrl: './rou-legal-profile-form.scss',
  providers: [
    { provide: NG_VALUE_ACCESSOR, useExisting: forwardRef(() => RouLegalProfileForm), multi: true },
    { provide: NG_VALIDATORS, useExisting: forwardRef(() => RouLegalProfileForm), multi: true },
  ],
})
export class RouLegalProfileForm implements ControlValueAccessor, Validator {
  readonly texts: RouLegalProfileTexts = inject(ROU_LEGAL_PROFILE_TEXTS, { optional: true }) ?? ROU_LEGAL_PROFILE_DEFAULT_TEXTS;
  private readonly cdr = inject(ChangeDetectorRef);

  @Input() countries: RouLegalProfileOption[] = [];
  @Input() disabled = false;
  @Input() showAllErrors = false;
  /** The country new addresses start in (the organization's), until the person picks one. */
  @Input() defaultCountry = '';

  readonly entityTypes = ROU_ENTITY_TYPES;
  readonly limits = ROU_LEGAL_PROFILE_LIMITS;

  profile: RouLegalProfile = rouEmptyLegalProfile();
  errors: RouLegalProfileError[] = [];
  taxTypes: RouTaxIdType[] = rouTaxIdTypesFor(null);
  private readonly touchedFields = new Set<string>();

  private onChange: (value: RouLegalProfile) => void = () => {};
  private onTouched: () => void = () => {};

  writeValue(value: RouLegalProfile | null): void {
    const profile = { ...rouEmptyLegalProfile(), ...(value ?? {}) };
    this.profile = {
      ...profile,
      taxIds: (profile.taxIds ?? []).map((t) => ({ ...t })),
      addresses: (profile.addresses ?? []).map((a) => ({ ...a })),
    };
    this.touchedFields.clear();
    this.refresh();
    this.cdr.markForCheck();
  }

  registerOnChange(fn: (value: RouLegalProfile) => void): void {
    this.onChange = fn;
  }

  registerOnTouched(fn: () => void): void {
    this.onTouched = fn;
  }

  setDisabledState(isDisabled: boolean): void {
    this.disabled = isDisabled;
    this.cdr.markForCheck();
  }

  validate(): ValidationErrors | null {
    return this.errors.length ? { legalProfile: this.errors } : null;
  }

  setField(field: 'entityType' | 'legalName' | 'tradingName' | 'registrationNumber' | 'registrationCountry', value: string): void {
    this.profile = { ...this.profile, [field]: value || null };
    this.changed();
  }

  setTaxRegistered(value: boolean): void {
    this.profile = { ...this.profile, taxRegistered: value };
    this.changed();
  }

  addTaxId(): void {
    const used = new Set(this.profile.taxIds.map((t) => t.type));
    const next = this.taxTypes.find((t) => !used.has(t.code))?.code ?? ROU_GENERAL_TAX_ID;
    this.profile = { ...this.profile, taxIds: [...this.profile.taxIds, { type: next, value: '' }] };
    this.changed();
  }

  setTaxId(index: number, field: 'type' | 'value', value: string): void {
    const taxIds = this.profile.taxIds.map((t, i) => (i === index ? { ...t, [field]: value } : t));
    this.profile = { ...this.profile, taxIds };
    this.changed();
  }

  removeTaxId(index: number): void {
    this.profile = { ...this.profile, taxIds: this.profile.taxIds.filter((_, i) => i !== index) };
    this.changed();
  }

  /** The example number for a tax id type, shown under its field. */
  taxExample(type: string): string {
    const example = rouTaxIdType(type)?.example;
    return example ? this.texts.taxExample(example) : '';
  }

  address(kind: RouLegalAddressKind): RouLegalAddress | undefined {
    return this.profile.addresses.find((a) => a.kind === kind);
  }

  /** The registered address always shows (it is saved once something is typed in it); the operating one only on request. */
  addressView(kind: RouLegalAddressKind): RouLegalAddress {
    return this.address(kind) ?? this.blankAddress(kind);
  }

  get hasOperatingAddress(): boolean {
    return !!this.address('OPERATING');
  }

  setOperatingDifferent(different: boolean): void {
    const others = this.profile.addresses.filter((a) => a.kind !== 'OPERATING');
    this.profile = { ...this.profile, addresses: different ? [...others, this.blankAddress('OPERATING')] : others };
    this.changed();
  }

  setAddress(kind: RouLegalAddressKind, field: keyof Omit<RouLegalAddress, 'kind'>, value: string): void {
    const current = this.addressView(kind);
    let next: RouLegalAddress = { ...current, [field]: value };
    if (field === 'country' && rouHasNoPostalCodes(value)) next = { ...next, postalCode: null };
    const others = this.profile.addresses.filter((a) => a.kind !== kind);
    const keep = kind === 'OPERATING' || !this.isBlank(next);
    const addresses = keep ? [...others, next] : others;
    addresses.sort((a, b) => (a.kind === 'REGISTERED' ? -1 : b.kind === 'REGISTERED' ? 1 : 0));
    this.profile = { ...this.profile, addresses };
    this.changed();
  }

  noPostalCodes(kind: RouLegalAddressKind): boolean {
    return rouHasNoPostalCodes(this.addressView(kind).country);
  }

  touch(field: string): void {
    this.touchedFields.add(field);
    this.onTouched();
  }

  /** The message for a field, once it was left (or after a save attempt). */
  fieldError(field: string): string {
    if (!this.showAllErrors && !this.touchedFields.has(field)) return '';
    const error = this.errors.find((e) => e.field === field);
    return error ? this.texts.error(error.key) : '';
  }

  trackIndex(index: number): number {
    return index;
  }

  private blankAddress(kind: RouLegalAddressKind): RouLegalAddress {
    const country = this.address('REGISTERED')?.country || this.profile.registrationCountry || this.defaultCountry || '';
    return { kind, line1: '', line2: null, city: '', region: null, postalCode: null, country };
  }

  private isBlank(address: RouLegalAddress): boolean {
    return ![address.line1, address.line2, address.city, address.region, address.postalCode].some((v) => (v ?? '').trim());
  }

  private changed(): void {
    this.refresh();
    this.onChange(this.profile);
    this.cdr.markForCheck();
  }

  private refresh(): void {
    this.errors = rouLegalProfileErrors(this.profile);
    this.taxTypes = rouTaxIdTypesFor(this.profile.registrationCountry);
  }
}
