import {
  ROU_ADDRESS_KINDS, ROU_COUNTRY_CODE_PATTERN, ROU_ENTITY_TYPES, ROU_LEGAL_PROFILE_ERRORS as E, ROU_LEGAL_PROFILE_LIMITS as L,
  ROU_POSTAL_CODE_GENERIC_PATTERN, ROU_POSTAL_CODE_RULES, ROU_REGION_REQUIRED_COUNTRIES, ROU_REGISTRATION_NUMBER_PATTERN,
  ROU_TAX_ID_TYPES,
} from './rou-legal-profile.constants';
import { RouLegalAddress, RouLegalProfile, RouLegalProfileError, RouTaxId, RouTaxIdType } from './rou-legal-profile.model';

/** A profile with nothing filled in, as the services return one that was never saved. */
export function rouEmptyLegalProfile(): RouLegalProfile {
  return {
    entityType: null, legalName: null, tradingName: null, registrationNumber: null, registrationCountry: null,
    taxRegistered: false, taxIds: [], addresses: [], version: null,
  };
}

/** A tax id as stored: upper case, without spaces. */
export function rouNormalizeTaxValue(value: string | null | undefined): string {
  return (value ?? '').replace(/\s+/g, '').toUpperCase();
}

/** The checked type for a code, or undefined for one the platform does not know. */
export function rouTaxIdType(code: string | null | undefined): RouTaxIdType | undefined {
  return ROU_TAX_ID_TYPES.find((type) => type.code === (code ?? '').toUpperCase());
}

/** The tax id types to offer for a country first (its own, then the general one, then the others). */
export function rouTaxIdTypesFor(country: string | null | undefined): RouTaxIdType[] {
  const code = (country ?? '').toUpperCase();
  return [...ROU_TAX_ID_TYPES].sort((a, b) => rank(a, code) - rank(b, code));
}

function rank(type: RouTaxIdType, country: string): number {
  if (country && type.country === country) return 0;
  return type.country === null ? 1 : 2;
}

/** True when the country does not use postal codes (the field is hidden and must stay empty). */
export function rouHasNoPostalCodes(country: string | null | undefined): boolean {
  return !!ROU_POSTAL_CODE_RULES[(country ?? '').toUpperCase()]?.none;
}

/** The profile as the services store it: trimmed, empty text as null, codes and tax ids upper case. */
export function rouNormalizeLegalProfile(profile: RouLegalProfile): RouLegalProfile {
  return {
    entityType: code(profile.entityType),
    legalName: text(profile.legalName),
    tradingName: text(profile.tradingName),
    registrationNumber: text(profile.registrationNumber),
    registrationCountry: code(profile.registrationCountry),
    taxRegistered: !!profile.taxRegistered,
    taxIds: (profile.taxIds ?? []).map((t) => ({ type: (code(t.type) ?? ''), value: rouNormalizeTaxValue(t.value) })),
    addresses: (profile.addresses ?? []).map(normalizeAddress),
    version: profile.version ?? null,
  };
}

function normalizeAddress(address: RouLegalAddress): RouLegalAddress {
  const postal = text(address.postalCode);
  return {
    kind: address.kind,
    line1: text(address.line1) ?? '',
    line2: text(address.line2),
    city: text(address.city) ?? '',
    region: text(address.region),
    postalCode: postal ? postal.toUpperCase() : null,
    country: code(address.country) ?? '',
  };
}

function text(value: string | null | undefined): string | null {
  const trimmed = (value ?? '').trim();
  return trimmed ? trimmed : null;
}

function code(value: string | null | undefined): string | null {
  const trimmed = text(value);
  return trimmed ? trimmed.toUpperCase() : null;
}

/** Everything wrong with a profile, by the rules both services apply; empty when it can be saved. */
export function rouLegalProfileErrors(raw: RouLegalProfile): RouLegalProfileError[] {
  const profile = rouNormalizeLegalProfile(raw);
  const errors: RouLegalProfileError[] = [];
  const add = (field: string, key: string) => errors.push({ field, key });

  if (profile.entityType && !ROU_ENTITY_TYPES.includes(profile.entityType)) add('entityType', E.invalidEntityType);
  if ((profile.legalName?.length ?? 0) > L.name) add('legalName', E.tooLong);
  if ((profile.tradingName?.length ?? 0) > L.name) add('tradingName', E.tooLong);
  if (profile.registrationNumber) {
    if (profile.registrationNumber.length > L.registrationNumber) add('registrationNumber', E.tooLong);
    else if (!ROU_REGISTRATION_NUMBER_PATTERN.test(profile.registrationNumber)) add('registrationNumber', E.invalidRegistrationNumber);
  }
  if (profile.registrationCountry && !ROU_COUNTRY_CODE_PATTERN.test(profile.registrationCountry)) add('registrationCountry', E.invalidCountry);

  taxIdErrors(profile.taxIds, add);
  profile.addresses.forEach((address, index) => addressErrors(address, index, profile.addresses, add));
  return errors;
}

function taxIdErrors(taxIds: RouTaxId[], add: (field: string, key: string) => void): void {
  if (taxIds.length > L.taxIds) add('taxIds', E.tooManyTaxIds);
  const seen = new Set<string>();
  taxIds.forEach((taxId, index) => {
    const type = rouTaxIdType(taxId.type);
    if (!type) {
      add(`taxIds.${index}.type`, E.invalidTaxType);
      return;
    }
    if (seen.has(type.code)) add(`taxIds.${index}.type`, E.duplicateTaxType);
    seen.add(type.code);
    if (!type.pattern.test(taxId.value)) add(`taxIds.${index}.value`, E.invalidTaxId);
  });
}

function addressErrors(address: RouLegalAddress, index: number, all: RouLegalAddress[], add: (field: string, key: string) => void): void {
  const at = `addresses.${address.kind}`;
  if (!ROU_ADDRESS_KINDS.includes(address.kind)) {
    add(`addresses.${index}.kind`, E.invalidAddressKind);
    return;
  }
  if (all.findIndex((other) => other.kind === address.kind) !== index) add(`${at}.kind`, E.duplicateAddressKind);
  if (!address.line1) add(`${at}.line1`, E.addressRequired);
  else if (address.line1.length > L.addressLine) add(`${at}.line1`, E.tooLong);
  if ((address.line2?.length ?? 0) > L.addressLine) add(`${at}.line2`, E.tooLong);
  if (!address.city) add(`${at}.city`, E.addressRequired);
  else if (address.city.length > L.city) add(`${at}.city`, E.tooLong);
  if (!address.country) add(`${at}.country`, E.addressRequired);
  else if (!ROU_COUNTRY_CODE_PATTERN.test(address.country)) add(`${at}.country`, E.invalidCountry);
  if (!address.region && ROU_REGION_REQUIRED_COUNTRIES.includes(address.country)) add(`${at}.region`, E.addressRequired);
  else if ((address.region?.length ?? 0) > L.region) add(`${at}.region`, E.tooLong);
  if (!postalCodeValid(address.country, address.postalCode)) add(`${at}.postalCode`, E.invalidPostalCode);
}

function postalCodeValid(country: string, postalCode: string | null | undefined): boolean {
  const value = postalCode ?? '';
  if (value.length > L.postalCode) return false;
  const rule = ROU_POSTAL_CODE_RULES[country];
  if (rule?.none) return !value;
  if (!value) return !rule?.required;
  return (rule?.pattern ?? ROU_POSTAL_CODE_GENERIC_PATTERN).test(value);
}
