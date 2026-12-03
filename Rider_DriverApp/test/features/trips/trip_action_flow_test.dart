import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:geolocator/geolocator.dart';
import 'package:latlong2/latlong.dart';
import 'package:rider_driverapp/core/theme/app_theme.dart';
import 'package:rider_driverapp/features/dashboard/data/dashboard_repository.dart';
import 'package:rider_driverapp/features/trips/data/device_location_service.dart';
import 'package:rider_driverapp/features/trips/domain/location_fix.dart';
import 'package:rider_driverapp/features/trips/domain/ride_snapshot.dart';
import 'package:rider_driverapp/features/trips/domain/trip_action_constants.dart';
import 'package:rider_driverapp/features/trips/presentation/trip_action_flow.dart';
import 'package:rider_driverapp/features/trips/presentation/trip_action_strings.dart';

final _now = DateTime.utc(2026, 11, 4, 10);
const _pickup = LatLng(12.9716, 77.5946);
const _drop = LatLng(12.9352, 77.6245);

/// About 110 m north of [_pickup] / [_drop]; about 2.2 km for the far one.
LocationFix _fixNear(LatLng p, {double dLat = 0.001}) =>
    LocationFix(lat: p.latitude + dLat, lng: p.longitude, accuracyMeters: 5, capturedAt: _now);

DioException _error(int status, Map<String, dynamic> body) {
  final options = RequestOptions(path: '/x');
  return DioException(
    requestOptions: options,
    response: Response(requestOptions: options, statusCode: status, data: body),
    type: DioExceptionType.badResponse,
  );
}

class _FakeLocation implements DeviceLocationService {
  _FakeLocation(this.result);

  LocationFixResult result;

  @override
  Future<LocationFixResult> currentFix({Duration timeLimit = TripActionConfig.fixTimeout}) async => result;

  @override
  Future<bool> ensurePermission() async => result.hasFix;

  @override
  Stream<Position> positions() => const Stream.empty();
}

/// Each call takes the next queued outcome: an error to throw, else success.
class _FakeRepo extends Fake implements DashboardRepository {
  final List<Object?> outcomes = [];
  final List<(String, LocationFix?)> calls = [];
  RideSnapshot? earlyDropAnswer;
  RideSnapshot? currentRide;

  Future<void> _next() async {
    final next = outcomes.isEmpty ? null : outcomes.removeAt(0);
    if (next != null) throw next;
  }

  @override
  Future<void> markArrived({required String rideId, required String driverId, LocationFix? fix}) async {
    calls.add(('arrived', fix));
    await _next();
  }

  @override
  Future<void> markEnRoute({required String rideId, required String driverId, LocationFix? fix}) async {
    calls.add(('arriving', fix));
  }

  @override
  Future<void> endRide({required String rideId, required String driverId, LocationFix? fix}) async {
    calls.add(('complete', fix));
    await _next();
  }

  @override
  Future<RideSnapshot?> requestEarlyDrop({required String rideId, LocationFix? fix, String? reason}) async {
    calls.add(('early-drop', fix));
    await _next();
    return earlyDropAnswer;
  }

  @override
  Future<RideSnapshot?> fetchRide(String rideId) async => currentRide;
}

/// Hosts a button that runs [action] and prints the outcome.
Future<void> _pumpHost(
  WidgetTester tester,
  Future<TripActionOutcome> Function(BuildContext context) action,
  void Function(TripActionOutcome) onDone,
) async {
  await tester.binding.setSurfaceSize(const Size(800, 1400));
  addTearDown(() => tester.binding.setSurfaceSize(null));
  await tester.pumpWidget(MaterialApp(
    theme: AppTheme.light(),
    home: Scaffold(
      body: Builder(
        builder: (context) => Center(
          child: ElevatedButton(onPressed: () async => onDone(await action(context)), child: const Text('go')),
        ),
      ),
    ),
  ));
  await tester.tap(find.text('go'));
  await tester.pumpAndSettle();
}

void main() {
  late _FakeRepo repo;
  late _FakeLocation location;
  late TripActionFlow flow;
  TripActionOutcome? outcome;

  setUp(() {
    repo = _FakeRepo();
    location = _FakeLocation(LocationFixResult.fix(_fixNear(_pickup)));
    flow = TripActionFlow(repository: repo, location: location, now: () => _now);
    outcome = null;
  });

  Future<void> arrive(WidgetTester tester) => _pumpHost(
        tester,
        (c) => flow.arrive(c, rideId: 'r1', driverId: 'd1', pickup: _pickup),
        (o) => outcome = o,
      );

  group('arrive', () {
    testWidgets('near the pickup: sends arrived with the GPS fix', (tester) async {
      await arrive(tester);

      expect(repo.calls.single.$1, 'arrived');
      expect(repo.calls.single.$2!.lat, closeTo(12.9726, 1e-9));
      expect(repo.calls.single.$2!.overrideReason, isNull);
      expect(outcome!.kind, TripActionKind.done);
    });

    testWidgets('a fresh fix the screen holds is reused without asking the GPS', (tester) async {
      location.result = const LocationFixResult.unavailable(LocationUnavailableReason.noSignal);
      final held = _fixNear(_pickup);
      await _pumpHost(
        tester,
        (c) => flow.arrive(c, rideId: 'r1', driverId: 'd1', pickup: _pickup, latest: held),
        (o) => outcome = o,
      );
      expect(repo.calls.single.$2, same(held));
    });

    testWidgets('far from the pickup: asks before sending, shows the distance', (tester) async {
      location.result = LocationFixResult.fix(_fixNear(_pickup, dLat: 0.02));
      await arrive(tester);

      expect(find.text(TripActionStrings.arriveFarTitle), findsOneWidget);
      expect(find.textContaining('km from the pickup'), findsOneWidget);
      expect(repo.calls, isEmpty);

      await tester.tap(find.text(TripActionStrings.arriveAnyway));
      await tester.pumpAndSettle();
      expect(repo.calls.single.$1, 'arrived');
      expect(outcome!.kind, TripActionKind.done);
    });

    testWidgets('GPS unavailable: reason picker, override reason sent', (tester) async {
      location.result = const LocationFixResult.unavailable(LocationUnavailableReason.permissionDenied);
      await arrive(tester);

      expect(find.text(TripActionStrings.reasonTitle), findsOneWidget);
      expect(find.text(TripActionStrings.reasonPickupPinWrong), findsOneWidget);
      expect(find.text(TripActionStrings.reasonDropPinWrong), findsNothing);

      await tester.tap(find.text(TripActionStrings.reasonPickupPinWrong));
      await tester.pump();
      await tester.tap(find.text(TripActionStrings.reasonContinue));
      await tester.pumpAndSettle();

      final fix = repo.calls.single.$2!;
      expect(fix.hasPosition, isFalse);
      expect(fix.overrideReason, LocationOverrideReasons.pickupPinWrong);
      expect(outcome!.kind, TripActionKind.done);
    });

    testWidgets('reason OTHER needs a note, which is sent', (tester) async {
      location.result = const LocationFixResult.unavailable(LocationUnavailableReason.serviceDisabled);
      await arrive(tester);

      await tester.tap(find.text(TripActionStrings.reasonOther));
      await tester.pump();
      await tester.tap(find.text(TripActionStrings.reasonContinue));
      await tester.pump();
      expect(find.text(TripActionStrings.reasonNoteRequired), findsOneWidget);
      expect(repo.calls, isEmpty);

      await tester.enterText(find.byKey(const ValueKey('reason-note')), 'Underground parking');
      await tester.tap(find.text(TripActionStrings.reasonContinue));
      await tester.pumpAndSettle();

      expect(repo.calls.single.$2!.overrideReason, LocationOverrideReasons.other);
      expect(repo.calls.single.$2!.overrideNote, 'Underground parking');
    });

    testWidgets('cancelling the picker sends nothing', (tester) async {
      location.result = const LocationFixResult.unavailable(LocationUnavailableReason.noSignal);
      await arrive(tester);
      await tester.tap(find.text(TripActionStrings.cancel));
      await tester.pumpAndSettle();

      expect(repo.calls, isEmpty);
      expect(outcome!.kind, TripActionKind.cancelled);
    });

    testWidgets('RIDE_NOT_AT_PICKUP shows the server distance', (tester) async {
      repo.outcomes.add(_error(422, {
        'errorCode': RideErrorCodes.notAtPickup,
        'distanceMeters': 812,
        'radiusMeters': 500,
      }));
      await arrive(tester);

      expect(outcome!.kind, TripActionKind.failed);
      expect(outcome!.message, 'You are 812 m from the pickup');
    });

    testWidgets('RIDE_LOCATION_REQUIRED opens the picker and resends with the reason', (tester) async {
      repo.outcomes.add(_error(422, {'errorCode': RideErrorCodes.locationRequired}));
      await arrive(tester);

      expect(find.text(TripActionStrings.reasonServerBody), findsOneWidget);
      await tester.tap(find.text(TripActionStrings.reasonContinue)); // GPS_UNAVAILABLE preselected
      await tester.pumpAndSettle();

      expect(repo.calls, hasLength(2));
      expect(repo.calls[1].$2!.overrideReason, LocationOverrideReasons.gpsUnavailable);
      expect(repo.calls[1].$2!.hasPosition, isTrue);
      expect(outcome!.kind, TripActionKind.done);
    });

    testWidgets('RIDE_LOCATION_REQUIRED twice gives up with a message', (tester) async {
      repo.outcomes.addAll([
        _error(422, {'errorCode': RideErrorCodes.locationRequired}),
        _error(422, {'errorCode': RideErrorCodes.locationRequired}),
      ]);
      await arrive(tester);
      await tester.tap(find.text(TripActionStrings.reasonContinue));
      await tester.pumpAndSettle();

      expect(outcome!.message, TripActionStrings.locationStillRequired);
    });

    testWidgets('RIDE_LOCATION_OVERRIDE_NOT_ALLOWED is explained', (tester) async {
      repo.outcomes.add(_error(422, {'errorCode': RideErrorCodes.overrideNotAllowed}));
      await arrive(tester);
      expect(outcome!.message, TripActionStrings.overrideNotAllowed);
    });

    testWidgets('RIDE_NOT_ASSIGNED_DRIVER is explained', (tester) async {
      repo.outcomes.add(_error(403, {'errorCode': RideErrorCodes.notAssignedDriver}));
      await arrive(tester);
      expect(outcome!.message, TripActionStrings.notAssignedDriver);
    });

    testWidgets('a repeated arrived on a ride already at the pickup counts as done', (tester) async {
      repo.outcomes.add(_error(409, {'errorCode': RideErrorCodes.invalidState}));
      repo.currentRide = const RideSnapshot(rideId: 'r1', status: 'DRIVER_AT_PICKUP');
      await arrive(tester);
      expect(outcome!.kind, TripActionKind.done);
    });
  });

  group('complete', () {
    Future<void> complete(WidgetTester tester) => _pumpHost(
          tester,
          (c) => flow.complete(c, rideId: 'r1', driverId: 'd1', drop: _drop),
          (o) => outcome = o,
        );

    setUp(() => location.result = LocationFixResult.fix(_fixNear(_drop)));

    testWidgets('confirms, then completes with the fix', (tester) async {
      await complete(tester);
      expect(find.text(TripActionStrings.completeMessage), findsOneWidget);
      await tester.tap(find.text(TripActionStrings.completeConfirm));
      await tester.pumpAndSettle();

      expect(repo.calls.single.$1, 'complete');
      expect(repo.calls.single.$2!.hasPosition, isTrue);
      expect(outcome!.kind, TripActionKind.done);
    });

    testWidgets('EARLY_DROP_CONFIRMATION_REQUIRED offers the early drop, which is requested', (tester) async {
      repo.outcomes.add(_error(409, {
        'errorCode': RideErrorCodes.earlyDropConfirmationRequired,
        'distanceMeters': 1500,
        'radiusMeters': 500,
      }));
      repo.earlyDropAnswer = RideSnapshot(
        rideId: 'r1',
        status: 'EARLY_DROP_REQUESTED',
        earlyDropExpiresAt: _now.add(const Duration(seconds: 60)),
      );
      await complete(tester);
      await tester.tap(find.text(TripActionStrings.completeConfirm));
      await tester.pumpAndSettle();

      expect(find.text(TripActionStrings.earlyDropTitle), findsOneWidget);
      expect(find.text(TripActionStrings.earlyDropFarMessage(1500)), findsOneWidget);
      await tester.tap(find.text(TripActionStrings.earlyDropConfirm));
      await tester.pumpAndSettle();

      expect(repo.calls.map((c) => c.$1), ['complete', 'early-drop']);
      expect(outcome!.kind, TripActionKind.earlyDropRequested);
      expect(outcome!.snapshot!.earlyDropExpiresAt, _now.add(const Duration(seconds: 60)));
    });

    testWidgets('declining the early-drop offer sends nothing more', (tester) async {
      repo.outcomes.add(_error(409, {'errorCode': RideErrorCodes.earlyDropConfirmationRequired}));
      await complete(tester);
      await tester.tap(find.text(TripActionStrings.completeConfirm));
      await tester.pumpAndSettle();
      await tester.tap(find.text(TripActionStrings.notYet));
      await tester.pumpAndSettle();

      expect(repo.calls.map((c) => c.$1), ['complete']);
      expect(outcome!.kind, TripActionKind.cancelled);
    });

    testWidgets('RIDE_NOT_AT_DROP shows the distance', (tester) async {
      repo.outcomes.add(_error(422, {'errorCode': RideErrorCodes.notAtDrop, 'distanceMeters': 640}));
      await complete(tester);
      await tester.tap(find.text(TripActionStrings.completeConfirm));
      await tester.pumpAndSettle();
      expect(outcome!.message, 'You are 640 m from the drop');
    });

    testWidgets('GPS off at the drop offers the drop-pin reason', (tester) async {
      location.result = const LocationFixResult.unavailable(LocationUnavailableReason.noSignal);
      await complete(tester);
      expect(find.text(TripActionStrings.reasonDropPinWrong), findsOneWidget);
      await tester.tap(find.text(TripActionStrings.reasonDropPinWrong));
      await tester.pump();
      await tester.tap(find.text(TripActionStrings.reasonContinue));
      await tester.pumpAndSettle();
      await tester.tap(find.text(TripActionStrings.completeConfirm));
      await tester.pumpAndSettle();

      expect(repo.calls.single.$2!.overrideReason, LocationOverrideReasons.dropPinWrong);
    });
  });

  group('early drop', () {
    testWidgets('asks, then requests with the fix', (tester) async {
      location.result = LocationFixResult.fix(_fixNear(_drop, dLat: 0.01));
      repo.earlyDropAnswer = const RideSnapshot(rideId: 'r1', status: 'EARLY_DROP_REQUESTED');
      await _pumpHost(tester, (c) => flow.earlyDrop(c, rideId: 'r1', drop: _drop), (o) => outcome = o);

      expect(find.text(TripActionStrings.earlyDropTitle), findsOneWidget);
      await tester.tap(find.text(TripActionStrings.earlyDropConfirm));
      await tester.pumpAndSettle();

      expect(repo.calls.single.$1, 'early-drop');
      expect(repo.calls.single.$2!.hasPosition, isTrue);
      expect(outcome!.kind, TripActionKind.earlyDropRequested);
    });

    testWidgets('wrong state is explained', (tester) async {
      repo.outcomes.add(_error(409, {'errorCode': RideErrorCodes.invalidState}));
      await _pumpHost(tester, (c) => flow.earlyDrop(c, rideId: 'r1', drop: _drop), (o) => outcome = o);
      await tester.tap(find.text(TripActionStrings.earlyDropConfirm));
      await tester.pumpAndSettle();
      expect(outcome!.message, TripActionStrings.invalidState);
    });
  });

  testWidgets('driver-arriving sends the fix when the GPS has one, nothing asked', (tester) async {
    await flow.markEnRoute(rideId: 'r1', driverId: 'd1');
    location.result = const LocationFixResult.unavailable(LocationUnavailableReason.noSignal);
    await flow.markEnRoute(rideId: 'r1', driverId: 'd1');

    expect(repo.calls[0].$2!.hasPosition, isTrue);
    expect(repo.calls[1].$2, isNull);
  });
}
