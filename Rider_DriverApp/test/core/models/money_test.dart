import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/models/money.dart';
import 'package:rider_driverapp/features/dashboard/domain/dashboard_models.dart';
import 'package:rider_driverapp/core/notifications/fcm_payloads.dart';
import 'package:rider_driverapp/features/payment/domain/payment_models.dart';
import 'package:rider_driverapp/features/trips/domain/ride_request.dart';

void main() {
  group('Money.fromJson', () {
    test('reads the object shape', () {
      expect(Money.fromJson({'code': 'usd', 'value': 12.5}), const Money(code: 'USD', value: 12.5));
    });

    test('reads a numeric string value inside the object', () {
      expect(Money.fromJson({'code': 'INR', 'value': '150.00'}), const Money(code: 'INR', value: 150));
    });

    test('reads a legacy bare number or numeric string in the default currency', () {
      expect(Money.fromJson(150), const Money(code: 'INR', value: 150));
      expect(Money.fromJson('99.5'), const Money(code: 'INR', value: 99.5));
    });

    test('a legacy number uses the given default code', () {
      expect(Money.fromJson(10, defaultCode: 'aed'), const Money(code: 'AED', value: 10));
    });

    test('an object without a code uses the default code', () {
      expect(Money.fromJson({'value': 5}), const Money(code: 'INR', value: 5));
    });

    test('reads the JSON text of the object (push data is all strings)', () {
      expect(Money.fromJson('{"code":"INR","value":180}'), const Money(code: 'INR', value: 180));
    });

    test('null, blank, unreadable or value-less input is null', () {
      expect(Money.fromJson(null), isNull);
      expect(Money.fromJson(''), isNull);
      expect(Money.fromJson('abc'), isNull);
      expect(Money.fromJson('{not json'), isNull);
      expect(Money.fromJson({'code': 'INR', 'value': null}), isNull);
    });
  });

  group('Money.toJson', () {
    test('writes the object with the value rounded to the currency decimals', () {
      expect(const Money(code: 'INR', value: 150.456).toJson(), {'code': 'INR', 'value': 150.46});
      expect(const Money(code: 'JPY', value: 150.6).toJson(), {'code': 'JPY', 'value': 151});
      expect(const Money(code: 'KWD', value: 1.23456).toJson(), {'code': 'KWD', 'value': 1.235});
    });
  });

  group('formatting', () {
    test('uses the currency symbol and its decimal places', () {
      expect(const Money(code: 'INR', value: 1250).format(), '₹1,250.00');
      expect(const Money(code: 'JPY', value: 1250).format(), contains('1,250'));
      expect(const Money(code: 'JPY', value: 1250).format(), isNot(contains('.')));
    });

    test('a compact display drops the decimals', () {
      expect(const Money(code: 'INR', value: 250).format(decimalDigits: 0), '₹250');
    });

    test('a missing amount formats as zero', () {
      expect(Money.formatOrZero(null, decimalDigits: 0), '₹0');
    });

    test('decimals per currency', () {
      expect(Money.decimalsFor('INR'), 2);
      expect(Money.decimalsFor('JPY'), 0);
      expect(Money.decimalsFor('OMR'), 3);
      expect(Money.decimalsFor(null), 2);
    });
  });

  test('adding keeps the currency', () {
    const fare = Money(code: 'INR', value: 100);
    expect(fare + const Money(code: 'INR', value: 20), const Money(code: 'INR', value: 120));
    expect(fare + null, fare);
  });

  group('models read the new shape and the legacy one', () {
    test('the ride_offer estimatedFare object', () {
      final offer = RideRequest.fromJson({
        'rideId': 'r1',
        'estimatedFare': {'code': 'INR', 'value': 210.0},
      });
      expect(offer.amount, const Money(code: 'INR', value: 210));
      expect(offer.fareAmount, const Money(code: 'INR', value: 210));
    });

    test('earnings summary amounts', () {
      final summary = EarningsSummary.fromJson({
        'daily_earnings': {'code': 'INR', 'value': 480},
        'available_for_payout': 1200,
      });
      expect(summary.daily, const Money(code: 'INR', value: 480));
      expect(summary.availableForPayout, const Money(code: 'INR', value: 1200));
      expect(summary.weekly, isNull);
    });

    test('a payment transaction reads a legacy amount in its old separate currency', () {
      final tx = DriverPaymentTransaction.fromJson({'transactionAmount': 50, 'transactionCurrency': 'AED'});
      expect(tx.transactionAmount, const Money(code: 'AED', value: 50));
      final current = DriverPaymentTransaction.fromJson({
        'transactionAmount': {'code': 'INR', 'value': 75},
      });
      expect(current.transactionAmount, const Money(code: 'INR', value: 75));
    });

    test('a payout record and a push ride request', () {
      expect(
        DriverPayoutRecord.fromJson({'requestedAmount': {'code': 'INR', 'value': 500}}).requestedAmount,
        const Money(code: 'INR', value: 500),
      );
      expect(
        RideRequestPayload.fromMap({'rideId': 'r1', 'amount': '{"code":"INR","value":180}'}).amount,
        const Money(code: 'INR', value: 180),
      );
      expect(RideRequestPayload.fromMap({'rideId': 'r1', 'amount': '180'}).amount, const Money(code: 'INR', value: 180));
    });
  });
}
