import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/money/money.dart';

void main() {
  group('Money.fromJson', () {
    test('reads the {code, value} object', () {
      expect(Money.fromJson({'code': 'usd', 'value': 12.5}), const Money('USD', 12.5));
      expect(Money.fromJson({'code': 'INR', 'value': '150.00'}), const Money('INR', 150));
    });

    test('reads a legacy number or numeric string in the default currency', () {
      expect(Money.fromJson(150), const Money('INR', 150));
      expect(Money.fromJson(' 99.90 '), const Money('INR', 99.9));
      expect(Money.fromJson(5, defaultCode: 'AED'), const Money('AED', 5));
    });

    test('reads the object JSON-encoded in a string (push data)', () {
      expect(Money.fromJson('{"code":"INR","value":250.0}'), const Money('INR', 250));
      expect(Money.fromJson('{not json'), isNull);
    });

    test('missing or unreadable amounts stay null', () {
      expect(Money.fromJson(null), isNull);
      expect(Money.fromJson(''), isNull);
      expect(Money.fromJson('abc'), isNull);
      expect(Money.fromJson({'code': 'INR'}), isNull);
      expect(Money.fromJson({'code': 'INR', 'value': null}), isNull);
      expect(Money.fromJson(true), isNull);
    });

    test('an object without a code takes the default currency', () {
      expect(Money.fromJson({'value': 10}), const Money('INR', 10));
    });

    test('fromJsonOrZero gives zero instead of null', () {
      expect(Money.fromJsonOrZero(null), const Money('INR', 0));
      expect(Money.fromJsonOrZero(null).isZero, isTrue);
    });
  });

  group('toJson / of', () {
    test('writes the object rounded half-up to the currency decimals', () {
      expect(Money.of(150.005).toJson(), {'code': 'INR', 'value': 150.01});
      expect(Money.of(1500.4, 'jpy').toJson(), {'code': 'JPY', 'value': 1500});
      expect(Money.of(1.2345, 'KWD').toJson(), {'code': 'KWD', 'value': 1.235});
      expect(Money.of(-2.345).value, -2.35);
    });

    test('jsonOf keeps a missing amount null', () {
      expect(Money.jsonOf(null), isNull);
      expect(Money.jsonOf(10), {'code': 'INR', 'value': 10});
    });

    test('round trip', () {
      const m = Money('INR', 249.5);
      expect(Money.fromJson(m.toJson()), m);
    });
  });

  group('format', () {
    test('uses the currency symbol and decimal places', () {
      expect(const Money('INR', 1250).format(), '₹1,250.00');
      expect(const Money('INR', 1250).format(decimalDigits: 0), '₹1,250');
      expect(Money.decimalsFor('JPY'), 0);
      expect(Money.decimalsFor('OMR'), 3);
      expect(Money.decimalsFor('XYZ'), 2);
    });
  });

  test('arithmetic and flags', () {
    const a = Money('INR', 100);
    const b = Money('INR', 40);
    expect((a + b).value, 140);
    expect((b - a).isNegative, isTrue);
    expect(a.isPositive, isTrue);
    expect(a.doubleValue, 100.0);
  });

  test('plainText and codeText use the currency decimals', () {
    expect(const Money('INR', 1250).plainText, '1250.00');
    expect(const Money('JPY', 1250).codeText, 'JPY 1250');
    expect(const Money('KWD', 1.5).codeText, 'KWD 1.500');
  });
}
