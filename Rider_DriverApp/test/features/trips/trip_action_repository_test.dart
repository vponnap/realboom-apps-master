import 'dart:convert';

import 'package:dio/dio.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/network/trip_action_outbox.dart';
import 'package:rider_driverapp/features/dashboard/data/dashboard_repository.dart';
import 'package:rider_driverapp/features/trips/domain/location_fix.dart';
import 'package:rider_driverapp/features/trips/domain/trip_action_constants.dart';

/// Answers every request with [body]; remembers each request.
class _RecordingAdapter implements HttpClientAdapter {
  _RecordingAdapter([this.body = const {'status': true}]);

  final Object? body;
  final List<RequestOptions> requests = [];

  @override
  Future<ResponseBody> fetch(RequestOptions options, Stream<Uint8List>? requestStream, Future<void>? cancelFuture) async {
    requests.add(options);
    return ResponseBody.fromString(jsonEncode(body), 200, headers: {
      Headers.contentTypeHeader: [Headers.jsonContentType],
    });
  }

  @override
  void close({bool force = false}) {}
}

DashboardRepository _repo(_RecordingAdapter adapter) {
  final dio = Dio(BaseOptions(baseUrl: 'https://gateway.example/api'))..httpClientAdapter = adapter;
  return DashboardRepository(
    rideDio: dio,
    dispatchDio: dio,
    earningsDio: dio,
    locationDio: dio,
    outbox: TripActionOutbox(dio),
  );
}

final _fix = LocationFix(lat: 12.97, lng: 77.59, accuracyMeters: 8, capturedAt: DateTime.utc(2026, 11, 4, 10, 0, 0));

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  // endRide tells the Android foreground task the ride ended; answer its channel.
  setUp(() {
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger.setMockMethodCallHandler(
      const MethodChannel('flutter_foreground_task/methods'),
      (_) async => null,
    );
  });

  const expectedFix = {
    'lat': 12.97,
    'lng': 77.59,
    'accuracyMeters': 8.0,
    'capturedAt': '2026-11-04T10:00:00.000Z',
  };

  test('driver-arrived sends the location fix body', () async {
    final adapter = _RecordingAdapter();
    await _repo(adapter).markArrived(rideId: 'r1', driverId: 'd1', fix: _fix);

    final request = adapter.requests.single;
    expect(request.path, endsWith('/v1/ride/rides/r1/driver-arrived'));
    expect(request.data, expectedFix);
    expect(request.headers['Idempotency-Key'], isNotNull);
  });

  test('driver-arriving sends the fix; without one the body is empty', () async {
    final adapter = _RecordingAdapter();
    await _repo(adapter).markEnRoute(rideId: 'r1', driverId: 'd1', fix: _fix);
    await _repo(adapter).markEnRoute(rideId: 'r1', driverId: 'd1');

    expect(adapter.requests[0].path, endsWith('/driver-arriving'));
    expect(adapter.requests[0].data, expectedFix);
    expect(adapter.requests[1].data, <String, dynamic>{});
  });

  test('start keeps the OTP query and sends the fix body', () async {
    final adapter = _RecordingAdapter();
    await _repo(adapter).verifyTripOtp(rideId: 'r1', otp: '1234', fix: _fix);

    expect(adapter.requests.single.uri.toString(), endsWith('/v1/ride/rides/r1/start?otp=1234'));
    expect(adapter.requests.single.data, expectedFix);
  });

  test('complete sends the fix and never a finalFare', () async {
    final adapter = _RecordingAdapter();
    await _repo(adapter).endRide(rideId: 'r1', driverId: 'd1', fix: _fix);

    final request = adapter.requests.single;
    expect(request.uri.path, endsWith('/v1/ride/rides/r1/complete'));
    expect(request.uri.queryParameters, isEmpty);
    expect(request.uri.toString(), isNot(contains('finalFare')));
    expect(request.data, expectedFix);
  });

  test('an override reason without a position is sent as such', () async {
    final adapter = _RecordingAdapter();
    await _repo(adapter).markArrived(
      rideId: 'r1',
      driverId: 'd1',
      fix: const LocationFix(overrideReason: LocationOverrideReasons.other, overrideNote: 'basement'),
    );
    expect(adapter.requests.single.data, {'overrideReason': 'OTHER', 'overrideNote': 'basement'});
  });

  test('early-drop posts the fix and reads the ride from the envelope', () async {
    final adapter = _RecordingAdapter({
      'status': true,
      'object': {
        'id': 'r1',
        'status': 'EARLY_DROP_REQUESTED',
        'earlyDropExpiresAt': '2026-11-04T10:01:00Z',
        'paymentMethod': 'CASH',
      },
    });
    final ride = await _repo(adapter).requestEarlyDrop(rideId: 'r1', fix: _fix, reason: 'customer asked');

    expect(adapter.requests.single.path, endsWith('/v1/ride/rides/r1/early-drop'));
    expect(adapter.requests.single.data, {...expectedFix, 'reason': 'customer asked'});
    expect(ride!.isEarlyDropRequested, isTrue);
    expect(ride.earlyDropExpiresAt, DateTime.utc(2026, 11, 4, 10, 1));
    expect(ride.paymentMethod, 'CASH');
  });

  test('fetchRide reads a bare RideResponse', () async {
    final adapter = _RecordingAdapter({'id': 'r1', 'status': 'DRIVER_AT_PICKUP'});
    final ride = await _repo(adapter).fetchRide('r1');

    expect(adapter.requests.single.path, '/v1/ride/rides/r1');
    expect(ride!.isAtOrPastPickup, isTrue);
  });
}
