import 'package:flutter_test/flutter_test.dart';
import 'package:rider_customerapp/core/phone_numbers.dart';

void main() {
  final india = PhoneNumbers.defaultCountry;

  group('countries', () {
    test('default country is India', () {
      expect(india.name, 'India');
      expect(india.code, '+91');
      expect(india.flagEmoji, '\u{1F1EE}\u{1F1F3}');
    });

    test('lists every country sorted by name with dial codes', () {
      final names = PhoneNumbers.countries.map((c) => c.name).toList();
      expect(names.length, greaterThan(200));
      expect([...names]..sort(), names);
      expect(PhoneNumbers.countryByIso('us')!.code, '+1');
      expect(PhoneNumbers.countryByIso('AE')!.code, '+971');
      expect(PhoneNumbers.countryByIso('GB')!.code, '+44');
    });

    test('search by name, code and iso', () {
      expect(PhoneNumbers.search('united').map((c) => c.name),
          containsAll(['United States', 'United Kingdom']));
      expect(PhoneNumbers.search('+971').map((c) => c.name),
          contains('United Arab Emirates'));
      expect(PhoneNumbers.search('IN').map((c) => c.name), contains('India'));
    });
  });

  group('normalize', () {
    test('Indian bare, +91 and 91-prefixed values', () {
      expect(PhoneNumbers.normalize('9876543210'), '+919876543210');
      expect(PhoneNumbers.normalize('+919876543210'), '+919876543210');
      expect(PhoneNumbers.normalize('919876543210'), '+919876543210');
      expect(PhoneNumbers.normalize('+91 98765-43210'), '+919876543210');
      expect(PhoneNumbers.normalize('09876543210'), '+919876543210');
    });

    test('US, UK and UAE', () {
      expect(PhoneNumbers.normalize('+1 202 555 0123'), '+12025550123');
      expect(PhoneNumbers.normalize('+44 7400 123456'), '+447400123456');
      expect(PhoneNumbers.normalize('07400 123456',
              country: PhoneNumbers.countryByIso('GB')),
          '+447400123456');
      expect(PhoneNumbers.normalize('+971 50 123 4567'), '+971501234567');
    });

    test('invalid and short numbers', () {
      expect(PhoneNumbers.normalize(''), isNull);
      expect(PhoneNumbers.normalize(null), isNull);
      expect(PhoneNumbers.normalize('12345'), isNull);
      expect(PhoneNumbers.normalize('98765'), isNull);
      expect(PhoneNumbers.normalize('+91123'), isNull);
      expect(PhoneNumbers.normalize('+'), isNull);
      expect(PhoneNumbers.isValid('abc'), isFalse);
    });

    test('field validation uses the chosen country only', () {
      final us = PhoneNumbers.countryByIso('US')!;
      expect(PhoneNumbers.isValidNational(india, '9876543210'), isTrue);
      expect(PhoneNumbers.isValidNational(india, '98765'), isFalse);
      expect(PhoneNumbers.isValidNational(us, '2025550123'), isTrue);
      expect(PhoneNumbers.isValidNational(us, '202555'), isFalse);
    });

    test('compose gives E.164', () {
      final uae = PhoneNumbers.countryByIso('AE')!;
      expect(PhoneNumbers.compose(india, '9876543210'), '+919876543210');
      expect(PhoneNumbers.compose(uae, '0501234567'), '+971501234567');
      expect(PhoneNumbers.compose(india, '98'), '+9198');
    });
  });

  group('split', () {
    test('old bare Indian value', () {
      final p = PhoneNumbers.split('9876543210')!;
      expect(p.country.name, 'India');
      expect(p.national, '9876543210');
    });

    test('E.164 and 91-prefixed values', () {
      expect(PhoneNumbers.split('+919876543210')!.national, '9876543210');
      expect(PhoneNumbers.split('919876543210')!.country.code, '+91');
      final us = PhoneNumbers.split('+12025550123')!;
      expect(us.country.name, 'United States');
      expect(us.national, '2025550123');
      expect(PhoneNumbers.split('+971501234567')!.country.name,
          'United Arab Emirates');
      expect(PhoneNumbers.split('+447400123456')!.country.name,
          'United Kingdom');
    });

    test('empty and invalid inputs', () {
      expect(PhoneNumbers.split(''), isNull);
      expect(PhoneNumbers.split(null), isNull);
      final bad = PhoneNumbers.split('12345')!;
      expect(bad.country.name, 'India');
      expect(bad.national, '12345');
    });
  });

  test('display formats international numbers', () {
    expect(PhoneNumbers.display('9876543210'), startsWith('+91 '));
    expect(PhoneNumbers.display('garbage'), 'garbage');
  });
}
