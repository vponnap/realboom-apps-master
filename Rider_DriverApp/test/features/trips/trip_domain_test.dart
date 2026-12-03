import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/notifications/fcm_payloads.dart';
import 'package:rider_driverapp/features/trips/domain/booking_details.dart';
import 'package:rider_driverapp/features/trips/domain/location_fix.dart';
import 'package:rider_driverapp/features/trips/domain/ride_action_error.dart';
import 'package:rider_driverapp/features/trips/domain/ride_request.dart';
import 'package:rider_driverapp/features/trips/domain/ride_snapshot.dart';
import 'package:rider_driverapp/features/trips/domain/trip_action_constants.dart';
import 'package:rider_driverapp/features/trips/presentation/trip_action_flow.dart';
import 'package:rider_driverapp/features/trips/presentation/trip_action_strings.dart';

DioException _dioError(int status, Object? body) {
  final options = RequestOptions(path: '/x');
  return DioException(
    requestOptions: options,
    response: Response(requestOptions: options, statusCode: status, data: body),
    type: DioExceptionType.badResponse,
  );
}

void main() {
  group('LocationFix', () {
    test('leaves out absent values', () {
      expect(const LocationFix().toJson(), isEmpty);
      expect(const LocationFix(overrideReason: 'GPS_UNAVAILABLE', overrideNote: '').toJson(),
          {'overrideReason': 'GPS_UNAVAILABLE'});
    });

    test('freshness needs a position and a recent time', () {
      final now = DateTime.utc(2026, 11, 4, 10);
      final fix = LocationFix(lat: 1, lng: 2, capturedAt: now.subtract(const Duration(seconds: 10)));
      expect(fix.isFresh(now, const Duration(seconds: 30)), isTrue);
      expect(fix.isFresh(now, const Duration(seconds: 5)), isFalse);
      expect(LocationFix(capturedAt: now).isFresh(now, const Duration(seconds: 30)), isFalse);
    });
  });

  group('RideActionError', () {
    test('reads code and distance from the envelope', () {
      final e = RideActionError.from(_dioError(422, {
        'status': false,
        'errorMsg': 'Too far',
        'errorCode': RideErrorCodes.notAtPickup,
        'distanceMeters': 812.4,
        'radiusMeters': 500,
      }));
      expect(e.httpStatus, 422);
      expect(e.code, RideErrorCodes.notAtPickup);
      expect(e.distanceMeters, 812.4);
      expect(e.radiusMeters, 500);
    });

    test('reads distance nested in object, and a code inside the message', () {
      final e = RideActionError.from(_dioError(409, {
        'status': false,
        'errorMsg': 'EARLY_DROP_CONFIRMATION_REQUIRED: far from drop',
        'object': {'distanceMeters': 1500},
      }));
      expect(e.code, RideErrorCodes.earlyDropConfirmationRequired);
      expect(e.distanceMeters, 1500);
    });

    test('no response is a network error', () {
      final e = RideActionError.from(DioException(
        requestOptions: RequestOptions(path: '/x'),
        type: DioExceptionType.connectionError,
      ));
      expect(e.isNetwork, isTrue);
      expect(messageForRideError(e), TripActionStrings.network);
    });

    test('messages for the codes without dedicated handling', () {
      String msg(String code) => messageForRideError(RideActionError.from(_dioError(422, {'errorCode': code})));
      expect(msg(RideErrorCodes.overrideNotAllowed), TripActionStrings.overrideNotAllowed);
      expect(msg(RideErrorCodes.notAssignedDriver), TripActionStrings.notAssignedDriver);
      expect(msg(RideErrorCodes.invalidState), TripActionStrings.invalidState);
      expect(messageForRideError(RideActionError.from(_dioError(500, {'errorMsg': 'Boom'}))), 'Boom');
      expect(messageForRideError(RideActionError.from(_dioError(503, 'down'))), TripActionStrings.failedWithStatus(503));
    });
  });

  group('RideSnapshot.fromResponse', () {
    test('bare ride and envelope', () {
      expect(RideSnapshot.fromResponse({'id': 'r1', 'status': 'RIDE_STARTED'})!.status, 'RIDE_STARTED');
      expect(RideSnapshot.fromResponse({'status': true, 'object': {'id': 'r1', 'status': 'CLOSED'}})!.isFinished, isTrue);
      expect(RideSnapshot.fromResponse({'status': true}), isNull);
      expect(RideSnapshot.fromResponse('nope'), isNull);
    });
  });

  group('resume (status fix)', () {
    BookingDetails booking(String status) => BookingDetails(rideId: 'r1', status: status);

    test('RIDE_STARTED resumes to the live trip, not the trip details', () {
      expect(booking('RIDE_STARTED').isActive, isTrue);
      expect(booking('RIDE_STARTED').resumeRoute, '/live-trip');
    });

    test('EARLY_DROP_REQUESTED is in trip', () {
      expect(booking('EARLY_DROP_REQUESTED').isActive, isTrue);
      expect(booking('EARLY_DROP_REQUESTED').isInTrip, isTrue);
      expect(booking('EARLY_DROP_REQUESTED').resumeRoute, '/live-trip');
    });

    test('before the trip starts it resumes to the trip details', () {
      for (final status in ['DRIVER_ASSIGNED', 'DRIVER_ACCEPTED', 'DRIVER_ARRIVING', 'DRIVER_AT_PICKUP']) {
        expect(booking(status).resumeRoute, '/trip-details', reason: status);
        expect(booking(status).isActive, isTrue, reason: status);
      }
    });

    test('the old monolith STARTED value is no longer the trigger', () {
      expect(booking('STARTED').isInTrip, isFalse);
      expect(booking('RIDE_COMPLETED').isActive, isFalse);
    });
  });

  group('payment method on the offer', () {
    test('socket offer carries paymentMethod; blank counts as unknown', () {
      expect(RideRequest.fromJson({'rideId': 'r1', 'paymentMethod': 'CASH'}).isCash, isTrue);
      expect(RideRequest.fromJson({'rideId': 'r1', 'paymentMethod': ' '}).paymentMethod, isNull);
      expect(RideRequest.fromJson({'rideId': 'r1'}).paymentMethod, isNull);
    });

    test('FCM offer carries paymentMethod when present', () {
      expect(RideRequestPayload.fromMap({'rideId': 'r1', 'paymentMethod': 'UPI'}).paymentMethod, 'UPI');
      expect(RideRequestPayload.fromMap({'rideId': 'r1'}).paymentMethod, isNull);
    });
  });

  test('distance text', () {
    expect(TripActionStrings.distance(349.6), '350 m');
    expect(TripActionStrings.distance(1260), '1.3 km');
    expect(TripActionStrings.fromPickup(812), 'You are 812 m from the pickup');
  });
}
