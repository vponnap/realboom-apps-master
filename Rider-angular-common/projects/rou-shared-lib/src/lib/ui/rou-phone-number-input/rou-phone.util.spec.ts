import { FormControl } from '@angular/forms';
import {
  rouIsValidPhone,
  rouNormalizePhone,
  rouParsePhone,
  rouPhoneCallingCode,
  rouPhoneCountries,
  rouPhoneFlag,
  rouPhoneValidator,
  rouToInternational,
} from './rou-phone.util';
import { ROU_INDIAN_MOBILE_PATTERN, ROU_PHONE_FALLBACK_COUNTRY } from './rou-phone-number-input.constants';

describe('rou-phone.util', () => {
  it('builds the flag emoji from an ISO code in any case', () => {
    expect(rouPhoneFlag('in')).toBe('\u{1F1EE}\u{1F1F3}');
    expect(rouPhoneFlag('US')).toBe('\u{1F1FA}\u{1F1F8}');
  });

  it('gives the calling code of a country, or empty for an unknown one', () => {
    expect(rouPhoneCallingCode('in')).toBe('91');
    expect(rouPhoneCallingCode('GB')).toBe('44');
    expect(rouPhoneCallingCode('ZZ')).toBe('');
    expect(rouPhoneCallingCode('')).toBe('');
  });

  describe('rouPhoneCountries', () => {
    it('lists every country sorted by its name in the locale', () => {
      const list = rouPhoneCountries('en');
      expect(list.length).toBeGreaterThan(200);
      const names = list.map((c) => c.name);
      expect([...names].sort((a, b) => a.localeCompare(b, 'en'))).toEqual(names);
      expect(list.find((c) => c.iso === 'IN')).toEqual({ iso: 'IN', name: 'India', callingCode: '91', flag: rouPhoneFlag('IN') });
    });

    it('limits the list to the allowed countries (any case); an empty list means all', () => {
      expect(rouPhoneCountries('en', ['us', 'IN']).map((c) => c.iso)).toEqual(['IN', 'US']);
      expect(rouPhoneCountries('en', []).length).toBe(rouPhoneCountries('en', null).length);
    });

    it('falls back to the ISO code as the name when the locale is unusable', () => {
      const list = rouPhoneCountries('!!', ['IN', 'GB']);
      expect(list.map((c) => c.name)).toEqual(['GB', 'IN']);
    });
  });

  describe('rouParsePhone', () => {
    it('returns the default country and no digits for an empty value', () => {
      expect(rouParsePhone(null)).toEqual({ country: ROU_PHONE_FALLBACK_COUNTRY, national: '' });
      expect(rouParsePhone('   ', 'us')).toEqual({ country: 'US', national: '' });
      expect(rouParsePhone(undefined)).toEqual({ country: 'IN', national: '' });
    });

    it('reads international numbers', () => {
      expect(rouParsePhone('+919876543210')).toEqual({ country: 'IN', national: '9876543210' });
      expect(rouParsePhone('+44 20 7946 0958', 'IN')).toEqual({ country: 'GB', national: '2079460958' });
    });

    it('reads a number without a country code in the default country (legacy bare mobile)', () => {
      expect(rouParsePhone('9876543210', 'in')).toEqual({ country: 'IN', national: '9876543210' });
    });

    it('resolves a number whose country is ambiguous from its calling code, preferring the default', () => {
      expect(rouParsePhone('+1 999 555 0123', 'CA')).toEqual({ country: 'CA', national: '9995550123' });
      const other = rouParsePhone('+1 999 555 0123', 'IN');
      expect(rouPhoneCallingCode(other.country)).toBe('1');
      expect(other.national).toBe('9995550123');
    });

    it('keeps the default country for a non-geographic calling code', () => {
      expect(rouParsePhone('+80012345678', 'IN')).toEqual({ country: 'IN', national: '12345678' });
    });

    it('splits an incomplete international number at its calling code', () => {
      expect(rouParsePhone('+441', 'IN')).toEqual({ country: 'GB', national: '1' });
      expect(rouParsePhone('+441', 'JE')).toEqual({ country: 'JE', national: '1' });
      expect(rouParsePhone('+71', 'RU')).toEqual({ country: 'RU', national: '1' });
    });

    it('falls back to the default country and the digits when nothing can be read', () => {
      expect(rouParsePhone('+999', 'IN')).toEqual({ country: 'IN', national: '999' });
      expect(rouParsePhone('+', 'IN')).toEqual({ country: 'IN', national: '' });
      expect(rouParsePhone('abc', 'IN')).toEqual({ country: 'IN', national: '' });
    });
  });

  it('builds the international form, capped at the E.164 length', () => {
    expect(rouToInternational('IN', '98 765-43210')).toBe('+919876543210');
    expect(rouToInternational('IN', '')).toBe('');
    expect(rouToInternational('IN', null as unknown as string)).toBe('');
    expect(rouToInternational('ZZ', '123')).toBe('');
    expect(rouToInternational('IN', '1234567890123456789')).toBe('+911234567890123');
  });

  it('validates numbers of any country', () => {
    expect(rouIsValidPhone('+919876543210')).toBe(true);
    expect(rouIsValidPhone('9876543210', 'in')).toBe(true);
    expect(rouIsValidPhone('+442079460958')).toBe(true);
    expect(rouIsValidPhone('12345')).toBe(false);
    expect(rouIsValidPhone('')).toBe(false);
    expect(rouIsValidPhone(null)).toBe(false);
  });

  it('normalizes a valid number to E.164 and rejects an invalid one', () => {
    expect(rouNormalizePhone('98765 43210')).toBe('+919876543210');
    expect(rouNormalizePhone('020 7946 0958', 'gb')).toBe('+442079460958');
    expect(rouNormalizePhone('12345')).toBeNull();
    expect(rouNormalizePhone(null)).toBeNull();
  });

  it('validates a plain form control, treating empty as valid', () => {
    const validate = rouPhoneValidator();
    expect(validate(new FormControl(''))).toBeNull();
    expect(validate(new FormControl(null))).toBeNull();
    expect(validate(new FormControl('9876543210'))).toBeNull();
    expect(validate(new FormControl('12345'))).toEqual({ phone: true });
    expect(rouPhoneValidator('GB')(new FormControl('020 7946 0958'))).toBeNull();
  });

  it('keeps the deprecated Indian mobile pattern working', () => {
    expect(ROU_INDIAN_MOBILE_PATTERN.test('9876543210')).toBe(true);
    expect(ROU_INDIAN_MOBILE_PATTERN.test('5876543210')).toBe(false);
  });
});
