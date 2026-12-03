import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/models/money.dart';
import 'package:rider_driverapp/features/trips/domain/ride_snapshot.dart';
import 'package:rider_driverapp/features/trips/domain/waiting_charge.dart';

void main() {
  final arrived = DateTime.utc(2026, 11, 8, 10);
  DateTime after(int seconds) => arrived.add(Duration(seconds: seconds));
  int minutes(int seconds, {int free = 3}) =>
      WaitingChargeMath.chargeableMinutes(arrivedAt: arrived, now: after(seconds), freeMinutes: free);

  group('chargeable minutes (ceil of started minutes beyond the free ones)', () {
    test('nothing within the free minutes, including the last second of them', () {
      expect(minutes(0), 0);
      expect(minutes(59), 0);
      expect(minutes(180), 0);
    });

    test('a started minute counts as a whole one', () {
      expect(minutes(181), 1);
      expect(minutes(240), 1);
      expect(minutes(241), 2);
      expect(minutes(600), 7);
    });

    test('no free minutes: the first second already starts a minute', () {
      expect(minutes(1, free: 0), 1);
    });

    test('a clock behind the arrival time never goes negative', () {
      expect(minutes(-30), 0);
    });
  });

  test('free waiting countdown', () {
    expect(WaitingChargeMath.freeRemaining(arrivedAt: arrived, now: after(20), freeMinutes: 3),
        const Duration(minutes: 2, seconds: 40));
    expect(WaitingChargeMath.freeRemaining(arrivedAt: arrived, now: after(400), freeMinutes: 3), Duration.zero);
  });

  test('charge rounds half up to 2 decimals', () {
    expect(WaitingChargeMath.charge(3, 1.5), 4.5);
    expect(WaitingChargeMath.charge(3, 0.125), 0.38);
    expect(WaitingChargeMath.charge(0, 2), 0);
  });

  group('WaitingInfo', () {
    test('reads a STOMP frame or push data where every value is a string', () {
      final info = WaitingInfo.fromMap({
        'arrivedAtPickupAt': '2026-11-08T10:00:00Z',
        'freeWaitingMinutes': '3',
        'waitingChargePerMin': '2.5',
      })!;

      expect(info.arrivedAt, arrived);
      expect(info.freeMinutes, 3);
      expect(info.ratePerMin, const Money(code: 'INR', value: 2.5));
      expect(info.chargeableMinutes(after(300)), 2);
    });

    test('needs the arrival time; free minutes default to 3', () {
      expect(WaitingInfo.fromMap({'freeWaitingMinutes': 3}), isNull);
      expect(WaitingInfo.fromMap({'arrivedAtPickupAt': '2026-11-08T10:00:00Z'})!.freeMinutes, 3);
    });

    test('a later frame with only the rate keeps the arrival time', () {
      final info = WaitingInfo.fromMap({'arrivedAtPickupAt': '2026-11-08T10:00:00Z', 'freeWaitingMinutes': 5})!;
      final merged = info.merge({'event': 'WAITING_CHARGE_STARTED', 'waitingChargePerMin': '1.5'});

      expect(merged.arrivedAt, arrived);
      expect(merged.freeMinutes, 5);
      expect(merged.ratePerMin, const Money(code: 'INR', value: 1.5));
    });

    test('the ride response exposes the waiting fields and the dispute status', () {
      final ride = RideSnapshot.fromJson({
        'id': 'r1',
        'status': 'PAYMENT_PENDING',
        'arrivedAtPickupAt': '2026-11-08T10:00:00Z',
        'freeWaitingMinutes': 3,
        'waitingChargePerMin': {'code': 'INR', 'value': 2},
        'waitingMinutes': 4,
        'waitingCharge': {'code': 'INR', 'value': 8.0},
        'disputeStatus': 'OPEN',
      });

      expect(ride.waiting!.ratePerMin, const Money(code: 'INR', value: 2));
      expect(ride.waitingMinutes, 4);
      expect(ride.waitingCharge, const Money(code: 'INR', value: 8.0));
      expect(ride.hasOpenDispute, isTrue);
    });
  });
}
