import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_customerapp/core/constants/app_constants.dart';
import 'package:rider_customerapp/core/theme/app_theme.dart';
import 'package:rider_customerapp/features/cab_booking/cab_booking_constants.dart';
import 'package:rider_customerapp/features/cab_booking/data/booking_repository.dart';
import 'package:rider_customerapp/features/cab_booking/domain/booking_details.dart';
import 'package:rider_customerapp/features/cab_booking/domain/early_drop.dart';
import 'package:rider_customerapp/features/cab_booking/domain/ride_waiting.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/widgets/early_drop_sheet.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/widgets/ride_status_banners.dart';
import 'package:rider_customerapp/features/cab_booking/providers/booking_flow_provider.dart';
import 'package:rider_customerapp/features/cab_booking/services/active_ride_restorer.dart';

import '../wallet_credits/fake_http_adapter.dart';

BookingRepository _repository(FakeReply Function(RequestOptions) handler) {
  final Dio dio = fakeDio(FakeHttpAdapter(handler));
  return BookingRepository(locationDio: dio, pricingDio: dio, rideDio: dio, customerServiceDio: dio);
}

BookingDetails _ride(String status, [Map<String, Object?> extra = const {}]) => BookingDetails.fromJson({
      'id': 'r1',
      'status': status,
      'paymentMethod': 'CASH',
      'estimatedFare': 250,
      'driverId': 'd1',
      'driverSummary': {'name': 'Ravi', 'vehicleNumber': 'TS09 AB 1234'},
      ...extra,
    });

final DateTime _arrived = DateTime.utc(2026, 11, 8, 10);

void main() {
  group('activeRideRoute', () {
    test('searching -> locate driver; driver on ride -> live screen; online payment due -> summary; cash, wallet, paid or over -> none', () {
      expect(activeRideRoute(RideStatuses.searching), ActiveRideRoutes.locateDriver);
      expect(activeRideRoute(RideStatuses.created), ActiveRideRoutes.locateDriver);
      expect(activeRideRoute(RideStatuses.driverAssigned), ActiveRideRoutes.liveRide);
      expect(activeRideRoute(RideStatuses.driverAtPickup), ActiveRideRoutes.liveRide);
      expect(activeRideRoute(RideStatuses.earlyDropRequested), ActiveRideRoutes.liveRide);
      expect(activeRideRoute(RideStatuses.paymentPending, paymentMethod: 'UPI'), ActiveRideRoutes.summary);
      expect(activeRideRoute(RideStatuses.paymentPending, paymentMethod: 'CASH'), isNull);
      expect(activeRideRoute(RideStatuses.paymentPending, paymentMethod: 'WALLET'), isNull);
      expect(activeRideRoute(RideStatuses.paymentCompleted), isNull);
      expect(activeRideRoute(RideStatuses.rideCompleted, paymentMethod: 'UPI'), ActiveRideRoutes.summary);
      expect(activeRideRoute(RideStatuses.closed), isNull);
      expect(activeRideRoute(RideStatuses.cancelled), isNull);
      expect(activeRideRoute(RideStatuses.scheduled), isNull);
    });

    test('navigates only from a home tab, never from a ride screen or another flow', () {
      expect(shouldNavigateToActiveRide('/home', ActiveRideRoutes.summary), isTrue);
      expect(shouldNavigateToActiveRide('/my-trips', ActiveRideRoutes.liveRide), isTrue);
      expect(shouldNavigateToActiveRide(ActiveRideRoutes.liveRide, ActiveRideRoutes.summary), isFalse);
      expect(shouldNavigateToActiveRide('/book-ride', ActiveRideRoutes.liveRide), isFalse);
      expect(shouldNavigateToActiveRide('/otp', ActiveRideRoutes.liveRide), isFalse);
      expect(shouldNavigateToActiveRide(null, ActiveRideRoutes.liveRide), isFalse);
    });
  });

  group('ActiveRideRestorer', () {
    late Map<String, Object?> activeBody;
    late Map<String, Object?> rideBody;
    late List<RequestOptions> calls;
    late BookingFlowNotifier flow;
    late List<String> subscribed;

    ActiveRideRestorer restorer({bool session = true}) {
      calls = [];
      final repository = _repository((o) {
        calls.add(o);
        if (o.path.endsWith('/ride/rides/active')) return FakeReply(200, activeBody);
        if (o.path.endsWith('/ride/rides/r1')) return FakeReply(200, rideBody);
        return const FakeReply(404, {});
      });
      flow = BookingFlowNotifier(repository);
      subscribed = [];
      return ActiveRideRestorer(
        fetchActiveRideId: () => repository.fetchActiveRideId(customerId: 'c1'),
        fetchRide: repository.fetchRideStatus,
        flow: () => flow,
        currentRideId: () => flow.state.rideId,
        subscribe: subscribed.add,
        hasSession: () async => session,
      );
    }

    setUp(() {
      activeBody = {'status': true, 'object': {'hasActiveRide': true, 'rideId': 'r1'}};
      rideBody = {
        'id': 'r1',
        'status': 'PAYMENT_PENDING',
        'paymentMethod': 'CASH',
        'estimatedFare': 250,
        'finalFare': {'code': 'INR', 'value': 262.0},
        'waitingCharge': {'code': 'INR', 'value': 12.0},
        'waitingMinutes': 6,
      };
    });

    test('a cash ride waiting for the driver to confirm is not reopened on start', () async {
      final result = await restorer().restore();
      expect(result, isNull);
      expect(flow.state.rideId, isNull, reason: 'the finished cash ride does not become the current ride');
      expect(subscribed, isEmpty);
      expect(calls.first.path, endsWith('/v1/ride/rides/active'));
    });

    test('a killed app with an online payment still due is restored to the summary with the fare facts', () async {
      rideBody = {...rideBody, 'paymentMethod': 'UPI'};
      final result = await restorer().restore();
      expect(result!.route, ActiveRideRoutes.summary);
      expect(flow.state.rideId, 'r1');
      expect(flow.state.rideStatus, RideStatuses.paymentPending);
      expect(flow.state.finalAmount, 262);
      expect(flow.state.waitingCharge, 12);
      expect(subscribed, ['r1']);
    });

    test('a ride in progress opens the live screen with the driver', () async {
      rideBody = {
        ..._rideJson('DRIVER_AT_PICKUP'),
        'arrivedAtPickupAt': '2026-11-08T10:00:00Z',
        'freeWaitingMinutes': 3,
        'waitingChargePerMin': 2,
      };
      final result = await restorer().restore();
      expect(result!.route, ActiveRideRoutes.liveRide);
      expect(flow.state.rideStatus, RideStatuses.driverAtPickup);
      expect(flow.state.driverAssignment?.driverName, 'Ravi');
      expect(flow.state.waiting?.arrivedAt, _arrived);
      expect(flow.state.waiting?.ratePerMin, 2);
    });

    test('no active ride, no session, or a failed read: nothing restored', () async {
      activeBody = {'status': true, 'object': {'hasActiveRide': false, 'rideId': null}};
      expect(await restorer().restore(), isNull);
      expect(subscribed, isEmpty);

      expect(await restorer(session: false).restore(), isNull);
      expect(calls, isEmpty, reason: 'no API call without a session');

      final failing = ActiveRideRestorer(
        fetchActiveRideId: () async => throw DioException(requestOptions: RequestOptions()),
        fetchRide: (_) async => _ride('PAYMENT_PENDING'),
        flow: () => flow,
        currentRideId: () => null,
        subscribe: (_) {},
        hasSession: () async => true,
      );
      expect(await failing.restore(), isNull);
    });
  });

  group('RideWaiting', () {

    test('free countdown, then charge per started minute (same rule as the ride service)', () {
      final w = RideWaiting(arrivedAt: _arrived, freeMinutes: 3, ratePerMin: 2);
      final at0 = w.at(_arrived);
      expect(at0.inFreeWindow, isTrue);
      expect(at0.freeLeft, const Duration(minutes: 3));
      expect(w.at(_arrived.add(const Duration(minutes: 2, seconds: 15))).freeLeft, const Duration(seconds: 45));
      final atLimit = w.at(_arrived.add(const Duration(minutes: 3)));
      expect((atLimit.inFreeWindow, atLimit.chargedMinutes), (false, 0));
      final justOver = w.at(_arrived.add(const Duration(minutes: 3, seconds: 1)));
      expect((justOver.chargedMinutes, justOver.charge), (1, 2.0));
      final later = w.at(_arrived.add(const Duration(minutes: 7, seconds: 30)));
      expect((later.chargedMinutes, later.charge), (5, 10.0));
      expect(w.at(_arrived.subtract(const Duration(seconds: 5))).freeLeft, const Duration(minutes: 3),
          reason: 'clock skew never counts negative time');
    });

    test('reads the frame/ride fields; defaults to 3 free minutes; null without arrivedAtPickupAt', () {
      final w = RideWaiting.fromMap({'arrivedAtPickupAt': '2026-11-08T10:00:00Z', 'waitingChargePerMin': '1.5'})!;
      expect((w.arrivedAt, w.freeMinutes, w.ratePerMin), (_arrived, defaultFreeWaitingMinutes, 1.5));
      expect(RideWaiting.fromMap({'freeWaitingMinutes': 3}), isNull);
    });

    test('status text: countdown, then rate and minutes', () {
      final w = RideWaiting(arrivedAt: _arrived, freeMinutes: 3, ratePerMin: 2);
      expect(waitingStatusText(w, _arrived.add(const Duration(seconds: 50))), WaitingStrings.freeWaitingLeft('2:10'));
      expect(waitingStatusText(w, _arrived.add(const Duration(minutes: 4, seconds: 10))),
          WaitingStrings.charging('₹2', 2));
    });
  });

  group('lifecycle frames (socket) for the new events', () {
    BookingFlowNotifier started(String status) =>
        BookingFlowNotifier(_repository((_) => const FakeReply(404, {})))..restoreBooking(_ride(status));

    test('DRIVER_AT_PICKUP carries the waiting facts; WAITING_CHARGE_STARTED updates the rate', () {
      final flow = started(RideStatuses.driverArriving);
      flow.applyLifecycleFrame({
        'event': 'DRIVER_ARRIVED',
        'rideId': 'r1',
        'arrivedAtPickupAt': '2026-11-08T10:00:00Z',
        'freeWaitingMinutes': 3,
      });
      expect(flow.state.rideStatus, RideStatuses.driverAtPickup);
      expect(flow.state.waiting?.ratePerMin, isNull);
      flow.applyLifecycleFrame({'event': 'WAITING_CHARGE_STARTED', 'rideId': 'r1', 'waitingChargePerMin': '2'});
      expect(flow.state.waiting?.ratePerMin, 2);
      flow.applyLifecycleFrame({'event': 'RIDE_STARTED', 'rideId': 'r1', 'waitingCharge': '4.00'});
      expect(flow.state.rideStatus, RideStatuses.rideStarted);
      expect(flow.state.waitingCharge, 4);
    });

    test('a frame for another ride is ignored; a late RIDE_COMPLETED never pulls a closed ride back', () {
      final flow = started(RideStatuses.closed);
      flow.applyLifecycleFrame({'event': 'RIDE_COMPLETED', 'rideId': 'r1', 'finalFare': 250});
      expect(flow.state.rideStatus, RideStatuses.closed);
      flow.applyLifecycleFrame({'event': 'DRIVER_NEARBY', 'rideId': 'other', 'distanceMeters': 300});
      expect(flow.state.driverNearbyMeters, isNull);
    });
  });

  group('early drop countdown (180 s window)', () {
    test('remaining time and its m:ss text', () {
      final request = EarlyDropRequest(expiresAt: _arrived.add(const Duration(seconds: 180)));
      expect(formatCountdown(request.remaining(_arrived)!), '3:00');
      expect(formatCountdown(request.remaining(_arrived.add(const Duration(seconds: 61)))!), '1:59');
      expect(request.remaining(_arrived.add(const Duration(minutes: 5))), Duration.zero);
    });

    testWidgets('the sheet shows the live countdown from earlyDropExpiresAt', (tester) async {
      var now = _arrived;
      final flow = BookingFlowNotifier(_repository((_) => const FakeReply(404, {})))
        ..restoreBooking(_ride(RideStatuses.rideStarted))
        ..applyLifecycleFrame({
          'event': 'EARLY_DROP_REQUESTED',
          'rideId': 'r1',
          'earlyDropExpiresAt': '2026-11-08T10:03:00Z',
          'finalFare': 250,
        });
      await tester.pumpWidget(_host(flow, EarlyDropSheet(now: () => now)));
      expect(find.text(EarlyDropStrings.countdown('3:00')), findsOneWidget);
      now = now.add(const Duration(seconds: 100));
      await tester.pump(const Duration(seconds: 1));
      expect(find.text(EarlyDropStrings.countdown('1:20')), findsOneWidget);
    });
  });

  group('banners', () {
    testWidgets('driver nearby shows the distance while the driver is on the way', (tester) async {
      final flow = BookingFlowNotifier(_repository((_) => const FakeReply(404, {})))
        ..restoreBooking(_ride(RideStatuses.driverArriving))
        ..applyLifecycleFrame({'event': 'DRIVER_NEARBY', 'rideId': 'r1', 'distanceMeters': 450});
      await tester.pumpWidget(_host(flow, const DriverNearbyBanner()));
      expect(find.text(DriverNearbyStrings.banner(450)), findsOneWidget);
    });

    testWidgets('waiting banner counts down, then shows the accruing charge', (tester) async {
      var now = _arrived.add(const Duration(seconds: 30));
      final flow = BookingFlowNotifier(_repository((_) => const FakeReply(404, {})))
        ..restoreBooking(_ride(RideStatuses.driverArriving))
        ..applyLifecycleFrame({
          'event': 'DRIVER_AT_PICKUP',
          'rideId': 'r1',
          'arrivedAtPickupAt': '2026-11-08T10:00:00Z',
          'freeWaitingMinutes': 3,
          'waitingChargePerMin': 2,
        });
      await tester.pumpWidget(_host(flow, WaitingTimerBanner(now: () => now)));
      expect(find.text(WaitingStrings.driverArrived), findsOneWidget);
      expect(find.text(WaitingStrings.freeWaitingLeft('2:30')), findsOneWidget);
      now = _arrived.add(const Duration(minutes: 5, seconds: 2));
      await tester.pump(const Duration(seconds: 1));
      expect(find.text(WaitingStrings.charging('₹2', 3)), findsOneWidget);
    });

    testWidgets('dispute: under review, then the outcome and final fare', (tester) async {
      final flow = BookingFlowNotifier(_repository((_) => const FakeReply(404, {})))
        ..restoreBooking(_ride(RideStatuses.paymentPending))
        ..applyLifecycleFrame({'event': 'RIDE_DISPUTE_OPENED', 'rideId': 'r1', 'reason': 'EARLY_DROP_TIMEOUT'});
      await tester.pumpWidget(_host(flow, const RideDisputeBanner()));
      expect(find.text(RideDisputeStrings.openBody), findsOneWidget);
      flow.applyLifecycleFrame({'event': 'RIDE_DISPUTE_RESOLVED', 'rideId': 'r1', 'resolution': 'REFUND', 'finalFare': {'code': 'INR', 'value': 0}});
      await tester.pump();
      expect(find.textContaining(RideDisputeStrings.outcome(RideDisputeStatuses.resolvedRefunded)), findsOneWidget);
      expect(find.textContaining(RideDisputeStrings.finalFare('₹0')), findsOneWidget);
    });
  });
}

Map<String, Object?> _rideJson(String status) => {
      'id': 'r1',
      'status': status,
      'paymentMethod': 'CASH',
      'estimatedFare': 250,
      'driverId': 'd1',
      'driverSummary': {'name': 'Ravi', 'vehicleNumber': 'TS09 AB 1234'},
    };

Widget _host(BookingFlowNotifier flow, Widget child) => ProviderScope(
      overrides: [bookingFlowProvider.overrideWith((ref) => flow)],
      child: MaterialApp(
        theme: ThemeData(extensions: [AppTheme.paletteFor(AppThemeStyle.railConnect, Brightness.light)]),
        home: Scaffold(body: child),
      ),
    );
