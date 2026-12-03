import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/phone/phone_numbers.dart';

void main() {
  group('toE164', () {
    test('Indian bare, +91 and 91-prefixed forms normalise to the same value', () {
      expect(PhoneNumbers.toE164('9876543210'), '+919876543210');
      expect(PhoneNumbers.toE164('+919876543210'), '+919876543210');
      expect(PhoneNumbers.toE164('919876543210'), '+919876543210');
      expect(PhoneNumbers.toE164('+91 98765 43210'), '+919876543210');
      expect(PhoneNumbers.toE164('09876543210'), '+919876543210');
    });

    test('US, UK and UAE numbers', () {
      expect(PhoneNumbers.toE164('+1 650-253-0000'), '+16502530000');
      expect(PhoneNumbers.toE164('+44 7400 123456'), '+447400123456');
      expect(PhoneNumbers.toE164('+971 50 123 4567'), '+971501234567');
    });

    test('invalid or short numbers return null', () {
      expect(PhoneNumbers.toE164('12345'), isNull);
      expect(PhoneNumbers.toE164('123456789'), isNull);
      expect(PhoneNumbers.toE164('+91 98765'), isNull);
      expect(PhoneNumbers.toE164('+1 123'), isNull);
      expect(PhoneNumbers.toE164(''), isNull);
      expect(PhoneNumbers.toE164(null), isNull);
      expect(PhoneNumbers.toE164('abc'), isNull);
    });
  });

  group('per-country national validation', () {
    final india = PhoneNumbers.countryByIso('IN')!;
    final us = PhoneNumbers.countryByIso('US')!;
    final uk = PhoneNumbers.countryByIso('GB')!;
    final uae = PhoneNumbers.countryByIso('AE')!;

    test('valid', () {
      expect(PhoneNumbers.nationalToE164(india, '9876543210'), '+919876543210');
      expect(PhoneNumbers.nationalToE164(us, '6502530000'), '+16502530000');
      expect(PhoneNumbers.nationalToE164(uk, '07400123456'), '+447400123456');
      expect(PhoneNumbers.nationalToE164(uae, '501234567'), '+971501234567');
    });

    test('invalid for the chosen country', () {
      expect(PhoneNumbers.isValidNational(india, '98765'), isFalse);
      expect(PhoneNumbers.isValidNational(india, '98765432100'), isFalse);
      expect(PhoneNumbers.isValidNational(us, '123'), isFalse);
      expect(PhoneNumbers.isValidNational(uk, '1234'), isFalse);
      expect(PhoneNumbers.isValidNational(uae, ''), isFalse);
    });
  });

  group('shared dial codes validate on the full number', () {
    test('+44 7911 123456 is valid under GB selection and resolves to GG', () {
      final gb = PhoneNumbers.countryByIso('GB')!;
      expect(PhoneNumbers.nationalToE164(gb, '7911123456'), '+447911123456');
      expect(PhoneNumbers.resolveCountry(gb, '7911123456').isoCode, 'GG');
    });

    test('Canadian number is valid under US selection and resolves to CA', () {
      final us = PhoneNumbers.countryByIso('US')!;
      expect(PhoneNumbers.nationalToE164(us, '4165550123'), '+14165550123');
      expect(PhoneNumbers.resolveCountry(us, '4165550123').isoCode, 'CA');
    });

    test('short number stays invalid and keeps the selection', () {
      final us = PhoneNumbers.countryByIso('US')!;
      expect(PhoneNumbers.isValidNational(us, '416555'), isFalse);
      expect(PhoneNumbers.resolveCountry(us, '416555'), us);
    });
  });

  group('split / prefill', () {
    test('bare Indian number', () {
      final s = PhoneNumbers.split('9876543210')!;
      expect(s.country.isoCode, 'IN');
      expect(s.national, '9876543210');
    });

    test('E.164 numbers of other countries', () {
      final us = PhoneNumbers.split('+16502530000')!;
      expect(us.country.dialCode, '+1');
      expect(us.national, '6502530000');
      final uk = PhoneNumbers.split('+447400123456')!;
      expect(uk.country.isoCode, 'GB');
      expect(uk.national, '7400123456');
    });

    test('unparseable E.164 still splits by dial code', () {
      final s = PhoneNumbers.split('+9712')!;
      expect(s.country.dialCode, '+971');
      expect(s.national, '2');
    });

    test('{countryCode, number} shape', () {
      final s = PhoneNumbers.splitValue({'countryCode': '+91', 'number': '9876543210'})!;
      expect(s.country.isoCode, 'IN');
      expect(s.national, '9876543210');
      final n = PhoneNumbers.splitValue({'countryCode': 44, 'number': '7400123456'})!;
      expect(n.country.isoCode, 'GB');
    });

    test('empty gives null', () {
      expect(PhoneNumbers.split(''), isNull);
      expect(PhoneNumbers.splitValue(null), isNull);
    });
  });

  group('country list', () {
    test('has every country sorted by name, India default, flags', () {
      final list = PhoneNumbers.countries;
      expect(list.length, greaterThan(200));
      final names = list.map((c) => c.name).toList();
      expect([...names]..sort(), names);
      expect(PhoneNumbers.defaultCountry.isoCode, 'IN');
      expect(PhoneNumbers.defaultCountry.dialCode, '+91');
      expect(PhoneNumbers.defaultCountry.flagEmoji, '\u{1F1EE}\u{1F1F3}');
    });
  });
}
