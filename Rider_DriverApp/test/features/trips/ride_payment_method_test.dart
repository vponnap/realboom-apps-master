import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/models/money.dart';
import 'package:rider_driverapp/features/trips/domain/booking_details.dart';
import 'package:rider_driverapp/features/trips/domain/ride_request.dart';

void main() {
  group('RideRequest payment method', () {
    test('accepting an offer (copyWith with the OTP) keeps paymentMethod and every other field', () {
      final offer = RideRequest.fromJson({
        'rideId': 'r1',
        'pickup': 'A',
        'drop': 'B',
        'estimatedFare': {'code': 'INR', 'value': 250},
        'paymentMethod': 'Cash',
      });

      final accepted = offer.copyWith(otp: '1234');

      expect(accepted.rideId, 'r1');
      expect(accepted.otp, '1234');
      expect(accepted.paymentMethod, 'Cash');
      expect(accepted.pickup, 'A');
      expect(accepted.amount, const Money(code: 'INR', value: 250));
      expect(accepted.isCash, isTrue);
    });

    test('copyWith with a null OTP keeps the existing one', () {
      const ride = RideRequest(rideId: 'r1', otp: '9999', paymentMethod: 'UPI');
      expect(ride.copyWith().otp, '9999');
      expect(ride.copyWith().isCash, isFalse);
    });

    test('isCash ignores the casing the backend used', () {
      for (final method in ['Cash', 'CASH', 'cash', ' Cash ']) {
        expect(RideRequest(rideId: 'r', paymentMethod: method).isCash, isTrue, reason: method);
      }
      expect(const RideRequest(rideId: 'r').isCash, isFalse);
    });
  });

  group('resume path (BookingDetails -> RideRequest)', () {
    test('fromRideJson reads paymentMethod/paymentStatus and toRideRequest carries paymentMethod', () {
      final booking = BookingDetails.fromRideJson({
        'id': 'r1',
        'status': 'RIDE_STARTED',
        'paymentMethod': 'Cash',
        'paymentStatus': 'PENDING',
        'finalFare': 180, // legacy bare number, read in the default currency
      });

      expect(booking.paymentMethod, 'Cash');
      expect(booking.paymentStatus, 'PENDING');
      final ride = booking.toRideRequest();
      expect(ride.paymentMethod, 'Cash');
      expect(ride.isCash, isTrue);
      expect(ride.amount, const Money(code: 'INR', value: 180));
    });

    test('fromJson (older shape) also carries paymentMethod', () {
      final booking = BookingDetails.fromJson({'rideId': 'r2', 'status': 'RIDE_STARTED', 'paymentMethod': 'UPI'});
      expect(booking.toRideRequest().paymentMethod, 'UPI');
    });
  });
}
