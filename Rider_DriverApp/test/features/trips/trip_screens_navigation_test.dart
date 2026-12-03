import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:geolocator/geolocator.dart';
import 'package:latlong2/latlong.dart';
import 'package:rider_driverapp/core/models/money.dart';
import 'package:rider_driverapp/core/launch/external_launcher.dart';
import 'package:rider_driverapp/core/map/app_map.dart';
import 'package:rider_driverapp/core/map/app_map_builder.dart';
import 'package:rider_driverapp/core/socket/driver_socket_service.dart';
import 'package:rider_driverapp/core/theme/app_theme.dart';
import 'package:rider_driverapp/features/dashboard/data/dashboard_repository.dart';
import 'package:rider_driverapp/features/trips/data/device_location_service.dart';
import 'package:rider_driverapp/features/trips/data/route_repository.dart';
import 'package:rider_driverapp/features/trips/domain/location_fix.dart';
import 'package:rider_driverapp/features/trips/domain/ride_request.dart';
import 'package:rider_driverapp/features/trips/domain/ride_snapshot.dart';
import 'package:rider_driverapp/features/trips/domain/route_info.dart';
import 'package:rider_driverapp/features/trips/domain/trip_action_constants.dart';
import 'package:rider_driverapp/features/trips/presentation/screens/live_trip_screen.dart';
import 'package:rider_driverapp/features/trips/presentation/screens/trip_details_screen.dart';
import 'package:rider_driverapp/features/trips/presentation/trip_action_strings.dart';

const _driver = LatLng(12.9716, 77.5946);
const _pickup = LatLng(12.9352, 77.6245);
const _drop = LatLng(12.9000, 77.6500);
const _ride = RideRequest(
  rideId: 'r1',
  pickup: 'MG Road',
  drop: 'Koramangala',
  pickupLat: 12.9352,
  pickupLng: 77.6245,
  dropLat: 12.9000,
  dropLng: 77.6500,
  amount: Money(code: 'INR', value: 250),
);

/// Shows nothing, but keeps the configured map so the test can read its markers and lines.
class _MapProbe extends StatelessWidget {
  const _MapProbe(this.map);

  final AppMap map;

  @override
  Widget build(BuildContext context) => const SizedBox.expand();
}

class _FakeRoutes extends Fake implements RouteRepository {
  final List<(LatLng, LatLng)> calls = [];
  RouteInfo? answer;

  @override
  Future<RouteInfo?> fetchRoute({required LatLng from, required LatLng to}) async {
    calls.add((from, to));
    return answer;
  }
}

class _FakeLocation implements DeviceLocationService {
  final StreamController<Position> controller = StreamController<Position>.broadcast();

  @override
  Future<bool> ensurePermission() async => true;

  @override
  Future<LocationFixResult> currentFix({Duration timeLimit = TripActionConfig.fixTimeout}) async =>
      const LocationFixResult.unavailable(LocationUnavailableReason.noSignal);

  @override
  Stream<Position> positions() => controller.stream;
}

class _FakeDashboard extends Fake implements DashboardRepository {
  _FakeDashboard(this.ride);

  final RideSnapshot? ride;

  @override
  Future<RideSnapshot?> fetchRide(String rideId) async => ride;
}

/// The real notifier minus the socket: no connection is opened in tests.
class _FakeSocket extends DriverSocketNotifier {
  _FakeSocket(super.ref);

  final StreamController<Map<String, dynamic>> events = StreamController<Map<String, dynamic>>.broadcast();

  @override
  Stream<Map<String, dynamic>> get rideEvents => events.stream;

  @override
  void subscribeToRideCallEvents(String rideId) {}

  @override
  void unsubscribeFromRideCallEvents([String? onlyIfRideId]) {}

  @override
  void subscribeToRideLifecycleEvents(String rideId) {}

  @override
  void unsubscribeFromRideLifecycleEvents([String? onlyIfRideId]) {}
}

Position _position(LatLng p) => Position(
      latitude: p.latitude,
      longitude: p.longitude,
      timestamp: DateTime.now(),
      accuracy: 5,
      altitude: 0,
      altitudeAccuracy: 0,
      heading: 0,
      headingAccuracy: 0,
      speed: 0,
      speedAccuracy: 0,
    );

void main() {
  late _FakeRoutes routes;
  late _FakeLocation location;
  late List<Uri> launched;

  setUp(() {
    routes = _FakeRoutes();
    location = _FakeLocation();
    launched = [];
  });

  Future<void> pump(WidgetTester tester, Widget screen, {RideSnapshot? ride}) async {
    await tester.binding.setSurfaceSize(const Size(800, 2400));
    addTearDown(() => tester.binding.setSurfaceSize(null));
    await tester.pumpWidget(ProviderScope(
      overrides: [
        appMapBuilderProvider.overrideWithValue((map) => _MapProbe(map)),
        routeRepositoryProvider.overrideWithValue(routes),
        deviceLocationServiceProvider.overrideWithValue(location),
        dashboardRepositoryProvider.overrideWithValue(_FakeDashboard(ride)),
        driverSocketProvider.overrideWith((ref) => _FakeSocket(ref)),
        externalLauncherProvider.overrideWithValue((uri) async {
          launched.add(uri);
          return true;
        }),
      ],
      child: MaterialApp(theme: AppTheme.light(), home: screen),
    ));
    await tester.pump();
  }

  AppMap map(WidgetTester tester) => tester.widget<_MapProbe>(find.byType(_MapProbe)).map;

  group('trip details (before the OTP)', () {
    testWidgets('shows the route from the driver to the pickup with its ETA, and one pickup navigation button',
        (tester) async {
      routes.answer = const RouteInfo(path: [_driver, LatLng(12.95, 77.61), _pickup], distanceKm: 5.2, durationMinutes: 14);
      await pump(tester, const TripDetailsScreen(ride: _ride),
          ride: const RideSnapshot(rideId: 'r1', status: 'DRIVER_ACCEPTED'));

      // No GPS yet: the pickup is on the map, no line, the button still opens directions to the pickup.
      expect(map(tester).markers.map((m) => m.id), ['pickup']);
      expect(find.byKey(const ValueKey('navigate-to-pickup')), findsOneWidget);
      expect(find.text(TripActionStrings.navigateToDrop), findsNothing);

      location.controller.add(_position(_driver));
      await tester.pump();
      await tester.pump();

      expect(routes.calls, [(_driver, _pickup)]);
      expect(map(tester).markers.map((m) => m.id), containsAll(['pickup', 'driver']));
      expect(map(tester).polylines.single.points, routes.answer!.path);
      expect(find.text('14 min · 5.2 km to pickup'), findsOneWidget);

      await tester.tap(find.byKey(const ValueKey('navigate-to-pickup')));
      await tester.pump();

      final uri = launched.single;
      expect(uri.host, 'www.google.com');
      expect(uri.queryParameters['origin'], '${_driver.latitude},${_driver.longitude}');
      expect(uri.queryParameters['destination'], '${_pickup.latitude},${_pickup.longitude}');
      expect(uri.queryParameters['travelmode'], 'driving');
    });

    testWidgets('without a routed path the line is straight from the driver to the pickup', (tester) async {
      routes.answer = null;
      await pump(tester, const TripDetailsScreen(ride: _ride),
          ride: const RideSnapshot(rideId: 'r1', status: 'DRIVER_ARRIVING'));

      location.controller.add(_position(_driver));
      await tester.pump();
      await tester.pump();

      expect(map(tester).polylines.single.points, [_driver, _pickup]);
    });

    testWidgets('after arriving: free waiting is over, the waiting charge accrues per started minute', (tester) async {
      final arrivedAt = DateTime.now().toUtc().subtract(const Duration(seconds: 270));
      await pump(tester, const TripDetailsScreen(ride: _ride),
          ride: RideSnapshot.fromJson({
            'id': 'r1',
            'status': 'DRIVER_AT_PICKUP',
            'arrivedAtPickupAt': arrivedAt.toIso8601String(),
            'freeWaitingMinutes': 3,
            'waitingChargePerMin': {'code': 'INR', 'value': 2},
          }));
      await tester.pump();

      expect(find.byKey(const ValueKey('waiting-at-pickup')), findsOneWidget);
      expect(find.text(TripActionStrings.waitingCharge(Money.formatValue(2, 'INR', decimalDigits: 0), 2)), findsOneWidget);
      expect(find.text(TripActionStrings.enterOtpAndStart), findsOneWidget);
      // The map and the pickup navigation belong to the drive to the pickup.
      expect(find.byKey(const ValueKey('navigate-to-pickup')), findsNothing);
    });

    testWidgets('after arriving within the free minutes: the countdown, filled in by the DRIVER_AT_PICKUP frame',
        (tester) async {
      await pump(tester, const TripDetailsScreen(ride: _ride),
          ride: const RideSnapshot(rideId: 'r1', status: 'DRIVER_AT_PICKUP'));
      await tester.pump();
      expect(find.byKey(const ValueKey('waiting-at-pickup')), findsNothing);

      final socket = ProviderScope.containerOf(tester.element(find.byType(TripDetailsScreen)))
          .read(driverSocketProvider.notifier) as _FakeSocket;
      socket.events.add({
        'event': 'DRIVER_AT_PICKUP',
        'rideId': 'r1',
        'status': 'DRIVER_AT_PICKUP',
        'arrivedAtPickupAt': DateTime.now().toUtc().subtract(const Duration(seconds: 10)).toIso8601String(),
        'freeWaitingMinutes': '3',
        'waitingChargePerMin': '2',
      });
      await tester.pump(); // delivers the frame
      await tester.pump(); // draws the section

      expect(find.textContaining('Free waiting: 2:'), findsOneWidget);
    });
  });

  group('live trip (after the OTP)', () {
    testWidgets('has only the drop navigation button, opening directions to the drop', (tester) async {
      await pump(tester, const LiveTripScreen(ride: _ride), ride: const RideSnapshot(rideId: 'r1', status: 'RIDE_STARTED'));

      expect(find.text('Pickup Nav'), findsNothing);
      expect(find.text(TripActionStrings.navigateToPickup), findsNothing);
      expect(find.byKey(const ValueKey('navigate-to-drop')), findsOneWidget);

      await tester.tap(find.byKey(const ValueKey('navigate-to-drop')));
      await tester.pump();

      expect(launched.single.queryParameters['destination'], '${_drop.latitude},${_drop.longitude}');
    });

    testWidgets('no straight pickup-to-drop line: nothing is drawn until the driver position is known',
        (tester) async {
      await pump(tester, const LiveTripScreen(ride: _ride), ride: const RideSnapshot(rideId: 'r1', status: 'RIDE_STARTED'));

      expect(map(tester).polylines, isEmpty);
    });
  });
}
