import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_customerapp/core/constants/app_constants.dart';
import 'package:rider_customerapp/core/notifications/fcm_message_router.dart';
import 'package:rider_customerapp/core/notifications/fcm_message_type.dart';
import 'package:rider_customerapp/core/theme/app_theme.dart';
import 'package:rider_customerapp/features/cab_booking/cab_booking_constants.dart';
import 'package:rider_customerapp/features/cab_booking/data/booking_repository.dart';
import 'package:rider_customerapp/features/cab_booking/domain/booking_details.dart';
import 'package:rider_customerapp/features/cab_booking/domain/early_drop.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/trip_status_helpers.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/widgets/early_drop_sheet.dart';
import 'package:rider_customerapp/features/cab_booking/providers/booking_flow_provider.dart';

import '../wallet_credits/fake_http_adapter.dart';

/// Ride service fake: answers early-drop calls and GET /rides/{id} from queued replies.
class _RideBackend {
  FakeReply acceptReply = FakeReply(200, {'status': true, 'object': _rideJson('PAYMENT_PENDING')});
  FakeReply declineReply = FakeReply(200, {'status': true, 'object': _rideJson('RIDE_STARTED')});
  Map<String, Object?> rideRead = _rideJson('RIDE_STARTED');

  late final FakeHttpAdapter adapter = FakeHttpAdapter((o) {
    if (o.method == 'POST' && o.path.endsWith('/early-drop/accept')) return acceptReply;
    if (o.method == 'POST' && o.path.endsWith('/early-drop/decline')) return declineReply;
    if (o.method == 'GET' && o.path.endsWith('/ride/rides/r1')) return FakeReply(200, rideRead);
    return const FakeReply(404, {'status': false});
  });

  BookingRepository repository() {
    final Dio dio = fakeDio(adapter);
    return BookingRepository(locationDio: dio, pricingDio: dio, rideDio: dio, customerServiceDio: dio);
  }
}

Map<String, Object?> _rideJson(String status, {String paymentMethod = 'CASH', Map<String, Object?> extra = const {}}) =>
    {
      'id': 'r1',
      'status': status,
      'paymentMethod': paymentMethod,
      'estimatedFare': {'code': 'INR', 'value': 250.0},
      ...extra,
    };

BookingDetails _ride(String status, {Map<String, Object?> extra = const {}, String paymentMethod = 'CASH'}) =>
    BookingDetails.fromJson(_rideJson(status, extra: extra, paymentMethod: paymentMethod));

Map<String, Object?> _invalidState() => failEnvelope(RideErrorCodes.invalidState, 'Ride is not awaiting a decision');

BookingFlowNotifier _startedRide(_RideBackend backend) =>
    BookingFlowNotifier(backend.repository())..restoreBooking(_ride(RideStatuses.rideStarted));

Map<String, dynamic> _requestFrame() => {
      'event': 'EARLY_DROP_REQUESTED',
      'rideId': 'r1',
      'status': 'EARLY_DROP_REQUESTED',
      'earlyDropExpiresAt': '2026-11-04T10:01:00Z',
      'dropLat': 17.44,
      'dropLng': 78.38,
      'finalFare': {'code': 'INR', 'value': 250.0},
    };

void main() {
  group('BookingDetails early-drop and payment fields', () {
    test('parses earlyDrop times, the requested point and the upper-case paymentMethod', () {
      final ride = _ride(RideStatuses.earlyDropRequested, extra: {
        'earlyDropRequestedAt': '2026-11-04T10:00:00Z',
        'earlyDropExpiresAt': '2026-11-04T10:01:00Z',
        'actualDropLat': 17.44,
        'actualDropLng': '78.38',
      });
      expect(ride.earlyDropRequestedAt, DateTime.utc(2026, 11, 4, 10));
      expect(ride.earlyDropExpiresAt, DateTime.utc(2026, 11, 4, 10, 1));
      expect(ride.actualDropLat, 17.44);
      expect(ride.actualDropLng, 78.38);
      expect(ride.paymentMethod, 'CASH');
      expect(ride.isActive, isTrue, reason: 'an early-drop request is still an ongoing trip');
    });

    test('status sets and labels know EARLY_DROP_REQUESTED', () {
      expect(RideStatuses.inTrip, containsAll([RideStatuses.rideStarted, RideStatuses.earlyDropRequested]));
      expect(RideStatuses.shareable, contains(RideStatuses.earlyDropRequested));
      expect(RideStatuses.ended, isNot(contains(RideStatuses.earlyDropRequested)));
      expect(tripStatusLabel(RideStatuses.earlyDropRequested), TripStatusStrings.earlyDropRequested);
    });
  });

  group('PaymentMethods', () {
    test('normalises any case to the app spelling and compares case-insensitively', () {
      expect(PaymentMethods.normalize('CASH'), PaymentMethods.cash);
      expect(PaymentMethods.normalize('upi'), PaymentMethods.upi);
      expect(PaymentMethods.normalize('CARD'), PaymentMethods.card);
      expect(PaymentMethods.normalize('WALLET'), PaymentMethods.wallet);
      expect(PaymentMethods.normalize('NETBANKING'), 'NETBANKING');
      expect(PaymentMethods.normalize('  '), isNull);
      expect(PaymentMethods.isCash('CASH'), isTrue);
      expect(PaymentMethods.isCash('Cash'), isTrue);
      expect(PaymentMethods.isCash('UPI'), isFalse);
    });
  });

  group('ride status ranks with early drop', () {
    test('EARLY_DROP_REQUESTED sits between RIDE_STARTED and RIDE_COMPLETED', () {
      expect(BookingFlowNotifier.canMoveRideStatus(RideStatuses.rideStarted, RideStatuses.earlyDropRequested), isTrue);
      expect(BookingFlowNotifier.canMoveRideStatus(RideStatuses.earlyDropRequested, RideStatuses.rideCompleted), isTrue);
      expect(BookingFlowNotifier.canMoveRideStatus(RideStatuses.earlyDropRequested, RideStatuses.paymentPending), isTrue);
      expect(BookingFlowNotifier.canMoveRideStatus(RideStatuses.rideCompleted, RideStatuses.earlyDropRequested), isFalse);
      expect(BookingFlowNotifier.canMoveRideStatus(RideStatuses.driverAtPickup, RideStatuses.rideStarted), isTrue);
    });

    test('a decline back to RIDE_STARTED is not blocked by the forward-only rule', () {
      expect(BookingFlowNotifier.canMoveRideStatus(RideStatuses.earlyDropRequested, RideStatuses.rideStarted), isTrue);
      // ...but nothing else may go backwards.
      expect(BookingFlowNotifier.canMoveRideStatus(RideStatuses.paymentPending, RideStatuses.rideStarted), isFalse);
      expect(BookingFlowNotifier.canMoveRideStatus(RideStatuses.closed, RideStatuses.rideStarted), isFalse);
    });

    test('the ride re-read detects EARLY_DROP_REQUESTED and then the decline back to RIDE_STARTED', () {
      final flow = _startedRide(_RideBackend());
      flow.reconcileRideStatus(_ride(RideStatuses.earlyDropRequested, extra: {
        'earlyDropExpiresAt': '2026-11-04T10:01:00Z',
        'actualDropLat': 17.44,
        'actualDropLng': 78.38,
      }));
      expect(flow.state.rideStatus, RideStatuses.earlyDropRequested);
      expect(flow.state.awaitingEarlyDropAnswer, isTrue);
      expect(flow.state.earlyDrop?.expiresAt, DateTime.utc(2026, 11, 4, 10, 1));
      expect(flow.state.earlyDrop?.point?.latitude, 17.44);
      expect(flow.state.earlyDrop?.fare?.value, 250, reason: 'the early-drop fare is the original estimate');

      flow.reconcileRideStatus(_ride(RideStatuses.rideStarted));
      expect(flow.state.rideStatus, RideStatuses.rideStarted);
      expect(flow.state.earlyDrop, isNull);
    });
  });

  group('lifecycle frames', () {
    test('EARLY_DROP_REQUESTED opens the request with expiry, point and fare', () {
      final flow = _startedRide(_RideBackend());
      flow.applyLifecycleFrame(_requestFrame());
      expect(flow.state.rideStatus, RideStatuses.earlyDropRequested);
      expect(flow.state.earlyDrop?.expiresAt, DateTime.utc(2026, 11, 4, 10, 1));
      expect(flow.state.earlyDrop?.point?.longitude, 78.38);
      expect(flow.state.earlyDrop?.fare?.value, 250);
    });

    for (final event in ['EARLY_DROP_ACCEPTED', 'EARLY_DROP_AUTO_ACCEPTED']) {
      test('$event completes the ride with the estimate', () {
        final flow = _startedRide(_RideBackend())..applyLifecycleFrame(_requestFrame());
        flow.applyLifecycleFrame({'event': event, 'rideId': 'r1'});
        expect(flow.state.rideStatus, RideStatuses.rideCompleted);
        expect(RideStatuses.tripFinished, contains(flow.state.rideStatus));
        expect(flow.state.finalAmount, 250);
        expect(flow.state.earlyDrop, isNull);
      });
    }

    for (final event in ['EARLY_DROP_DECLINED', 'EARLY_DROP_AUTO_DECLINED']) {
      test('$event moves the ride back to RIDE_STARTED', () {
        final flow = _startedRide(_RideBackend())..applyLifecycleFrame(_requestFrame());
        flow.applyLifecycleFrame({'event': event, 'rideId': 'r1'});
        expect(flow.state.rideStatus, RideStatuses.rideStarted);
        expect(flow.state.earlyDrop, isNull);
      });
    }

    test('a late decline frame never pulls a completed ride back', () {
      final flow = BookingFlowNotifier(_RideBackend().repository())
        ..restoreBooking(_ride(RideStatuses.paymentPending));
      flow.applyLifecycleFrame({'event': 'EARLY_DROP_DECLINED', 'rideId': 'r1'});
      expect(flow.state.rideStatus, RideStatuses.paymentPending);
      flow.applyLifecycleFrame(_requestFrame());
      expect(flow.state.rideStatus, RideStatuses.paymentPending);
    });

    test('frames of another ride are ignored', () {
      final flow = _startedRide(_RideBackend());
      flow.applyLifecycleFrame({..._requestFrame(), 'rideId': 'other'});
      expect(flow.state.rideStatus, RideStatuses.rideStarted);
    });

    test('PAYMENT_COMPLETED carries paymentStatus and marks the ride paid', () {
      final flow = BookingFlowNotifier(_RideBackend().repository())
        ..restoreBooking(_ride(RideStatuses.paymentPending, extra: {'paymentStatus': 'PENDING'}));
      expect(flow.state.isRidePaid, isFalse);
      flow.applyLifecycleFrame({'event': 'PAYMENT_COMPLETED', 'rideId': 'r1', 'paymentStatus': 'COMPLETED'});
      expect(flow.state.rideStatus, RideStatuses.paymentCompleted);
      expect(flow.state.paymentStatus, 'COMPLETED');
      expect(flow.state.isRidePaid, isTrue);
    });

    test('PAYMENT_FAILED carries paymentStatus and keeps the fare due', () {
      final flow = BookingFlowNotifier(_RideBackend().repository())
        ..restoreBooking(_ride(RideStatuses.paymentPending));
      flow.applyLifecycleFrame({'event': 'payment_failed', 'rideId': 'r1', 'paymentStatus': 'FAILED'});
      expect(flow.state.rideStatus, RideStatuses.paymentFailed);
      expect(flow.state.paymentStatus, 'FAILED');
      expect(flow.state.isRidePaid, isFalse);
    });

    test('a late PAYMENT_FAILED after CLOSED keeps the ride closed', () {
      final flow = BookingFlowNotifier(_RideBackend().repository())
        ..restoreBooking(_ride(RideStatuses.closed, extra: {'paymentStatus': 'COMPLETED'}));
      flow.applyLifecycleFrame({'event': 'PAYMENT_FAILED', 'rideId': 'r1'});
      expect(flow.state.rideStatus, RideStatuses.closed);
      expect(flow.state.isRidePaid, isTrue);
    });
  });

  group('restoreBooking payment method', () {
    test('a resumed UPI ride restores UPI, so the cash card is not shown', () {
      final flow = BookingFlowNotifier(_RideBackend().repository());
      expect(flow.state.paymentMethod, PaymentMethods.cash, reason: 'the default before any ride');
      flow.restoreBooking(_ride(RideStatuses.paymentPending, paymentMethod: 'UPI'));
      expect(flow.state.paymentMethod, PaymentMethods.upi);
      expect(PaymentMethods.isCash(flow.state.paymentMethod), isFalse);
    });

    test('upper-case CASH restores as Cash', () {
      final flow = BookingFlowNotifier(_RideBackend().repository())
        ..setPaymentMethod(PaymentMethods.upi)
        ..restoreBooking(_ride(RideStatuses.paymentPending, paymentMethod: 'CASH'));
      expect(flow.state.paymentMethod, PaymentMethods.cash);
    });

    test('restoring an early-drop ride keeps the request open', () {
      final flow = BookingFlowNotifier(_RideBackend().repository())
        ..restoreBooking(_ride(RideStatuses.earlyDropRequested, extra: {'earlyDropExpiresAt': '2026-11-04T10:01:00Z'}));
      expect(flow.state.awaitingEarlyDropAnswer, isTrue);
      expect(flow.state.earlyDrop?.expiresAt, isNotNull);
    });
  });

  group('accept / decline', () {
    test('accept posts early-drop/accept and applies the completed ride', () async {
      final backend = _RideBackend();
      final flow = _startedRide(backend)..applyLifecycleFrame(_requestFrame());
      final result = await flow.acceptEarlyDrop();
      expect(result, EarlyDropAnswerResult.done);
      expect(backend.adapter.requests.single.path, endsWith('/v1/ride/rides/r1/early-drop/accept'));
      expect(backend.adapter.requests.single.method, 'POST');
      expect(flow.state.rideStatus, RideStatuses.paymentPending);
      expect(flow.state.earlyDrop, isNull);
    });

    test('decline posts early-drop/decline and goes back to RIDE_STARTED', () async {
      final backend = _RideBackend();
      final flow = _startedRide(backend)..applyLifecycleFrame(_requestFrame());
      final result = await flow.declineEarlyDrop();
      expect(result, EarlyDropAnswerResult.done);
      expect(backend.adapter.requests.single.path, endsWith('/early-drop/decline'));
      expect(flow.state.rideStatus, RideStatuses.rideStarted);
    });

    test('an answer without a ride body is applied locally', () async {
      final backend = _RideBackend()..declineReply = const FakeReply(200, {'status': true});
      final flow = _startedRide(backend)..applyLifecycleFrame(_requestFrame());
      await flow.declineEarlyDrop();
      expect(flow.state.rideStatus, RideStatuses.rideStarted);
    });

    test('409 RIDE_INVALID_STATE means already decided: the ride is re-read', () async {
      final backend = _RideBackend()
        ..acceptReply = FakeReply(409, _invalidState())
        ..rideRead = _rideJson(RideStatuses.rideStarted);
      final flow = _startedRide(backend)..applyLifecycleFrame(_requestFrame());
      final result = await flow.acceptEarlyDrop();
      expect(result, EarlyDropAnswerResult.alreadyDecided);
      expect(backend.adapter.requests.map((r) => r.method), ['POST', 'GET']);
      expect(flow.state.rideStatus, RideStatuses.rideStarted, reason: 'the timeout had declined it');
    });

    test('any other failure is rethrown and the request stays open', () async {
      final backend = _RideBackend()..declineReply = const FakeReply(500, {'status': false});
      final flow = _startedRide(backend)..applyLifecycleFrame(_requestFrame());
      await expectLater(flow.declineEarlyDrop(), throwsA(isA<DioException>()));
      expect(flow.state.rideStatus, RideStatuses.earlyDropRequested);
    });
  });

  group('early-drop push', () {
    test('push types map to ride lifecycle frames', () {
      expect(FcmMessageType.fromString('EARLY_DROP_REQUESTED'), FcmMessageType.earlyDropRequested);
      expect(FcmMessageType.fromString('EARLY_DROP_AUTO_DECLINED').isRideLifecycleFrame, isTrue);
      expect(FcmMessageType.fromString('PAYMENT_COMPLETED').isRideLifecycleFrame, isTrue);
      // DRIVER_ARRIVED now carries the waiting facts (docs/RIDE_FLOW_FIXES_2026-11.md F2), so it updates the flow too.
      expect(FcmMessageType.driverArrived.isRideLifecycleFrame, isTrue);
      expect(FcmMessageType.chatMessage.isRideLifecycleFrame, isFalse);
    });

    test('an EARLY_DROP_REQUESTED push opens the request and re-reads the ride', () async {
      final backend = _RideBackend()
        ..rideRead = _rideJson(RideStatuses.earlyDropRequested, extra: {'earlyDropExpiresAt': '2026-11-04T10:01:00Z'});
      final container = ProviderContainer(overrides: [bookingRepositoryProvider.overrideWithValue(backend.repository())]);
      addTearDown(container.dispose);
      container.read(bookingFlowProvider.notifier).restoreBooking(_ride(RideStatuses.rideStarted));

      await FcmMessageRouter.applyRideLifecyclePush(container, {
        'type': 'EARLY_DROP_REQUESTED',
        'rideId': 'r1',
        'earlyDropExpiresAt': '2026-11-04T10:01:00Z',
        'dropLat': '17.44',
        'dropLng': '78.38',
      });

      final state = container.read(bookingFlowProvider);
      expect(state.rideStatus, RideStatuses.earlyDropRequested);
      expect(state.earlyDrop?.point?.latitude, 17.44);
      expect(backend.adapter.requests.single.method, 'GET');
    });
  });

  group('EarlyDropSheet', () {
    final now = DateTime.utc(2026, 11, 4, 10, 0, 15);

    Future<ProviderContainer> pumpSheet(WidgetTester tester, _RideBackend backend) async {
      final container = ProviderContainer(overrides: [bookingRepositoryProvider.overrideWithValue(backend.repository())]);
      addTearDown(container.dispose);
      container.read(bookingFlowProvider.notifier)
        ..restoreBooking(_ride(RideStatuses.rideStarted))
        ..applyLifecycleFrame(_requestFrame());
      await tester.pumpWidget(UncontrolledProviderScope(
        container: container,
        child: MaterialApp(
          theme: ThemeData(extensions: [AppTheme.paletteFor(AppThemeStyle.railConnect, Brightness.light)]),
          home: Scaffold(body: EarlyDropListener(now: () => now, child: const SizedBox.expand())),
        ),
      ));
      await tester.pumpAndSettle();
      return container;
    }

    Future<void> unmount(WidgetTester tester) async {
      await tester.pumpWidget(const SizedBox());
      await tester.pump();
    }

    testWidgets('opens for a pending request with the fare and the countdown', (tester) async {
      await pumpSheet(tester, _RideBackend());
      expect(find.text(EarlyDropStrings.title), findsOneWidget);
      expect(find.text(EarlyDropStrings.fare('₹250')), findsOneWidget);
      expect(find.text(EarlyDropStrings.countdown('0:45')), findsOneWidget);
      await unmount(tester);
    });

    testWidgets('Accept completes the ride and closes the sheet', (tester) async {
      final backend = _RideBackend();
      final container = await pumpSheet(tester, backend);
      await tester.tap(find.text(EarlyDropStrings.accept));
      await tester.pumpAndSettle();
      expect(backend.adapter.requests.first.path, endsWith('/early-drop/accept'));
      expect(container.read(bookingFlowProvider).rideStatus, RideStatuses.paymentPending);
      expect(find.text(EarlyDropStrings.title), findsNothing);
      await unmount(tester);
    });

    testWidgets('Decline closes the sheet and says the trip goes on', (tester) async {
      final backend = _RideBackend();
      final container = await pumpSheet(tester, backend);
      await tester.tap(find.text(EarlyDropStrings.decline));
      await tester.pumpAndSettle();
      expect(container.read(bookingFlowProvider).rideStatus, RideStatuses.rideStarted);
      expect(find.text(EarlyDropStrings.title), findsNothing);
      expect(find.text(EarlyDropStrings.declinedNotice), findsOneWidget);
      await unmount(tester);
    });

    testWidgets('a 409 answer says it was already decided and refreshes', (tester) async {
      final backend = _RideBackend()
        ..acceptReply = FakeReply(409, _invalidState())
        ..rideRead = _rideJson(RideStatuses.paymentPending);
      final container = await pumpSheet(tester, backend);
      await tester.tap(find.text(EarlyDropStrings.accept));
      await tester.pumpAndSettle();
      expect(find.text(EarlyDropStrings.alreadyDecided), findsOneWidget);
      expect(container.read(bookingFlowProvider).rideStatus, RideStatuses.paymentPending);
      expect(find.text(EarlyDropStrings.title), findsNothing);
      await unmount(tester);
    });

    testWidgets('a failed answer stays on the sheet with an error', (tester) async {
      final backend = _RideBackend()..acceptReply = const FakeReply(500, {'status': false});
      await pumpSheet(tester, backend);
      await tester.tap(find.text(EarlyDropStrings.accept));
      await tester.pumpAndSettle();
      expect(find.text(EarlyDropStrings.acceptFailed), findsOneWidget);
      expect(find.text(EarlyDropStrings.title), findsOneWidget);
      await unmount(tester);
    });

    testWidgets('the sheet closes on its own when a frame settles the request', (tester) async {
      final container = await pumpSheet(tester, _RideBackend());
      container.read(bookingFlowProvider.notifier).applyLifecycleFrame({'event': 'EARLY_DROP_AUTO_ACCEPTED', 'rideId': 'r1'});
      await tester.pumpAndSettle();
      expect(find.text(EarlyDropStrings.title), findsNothing);
      await unmount(tester);
    });

    testWidgets('re-reads the ride every few seconds while waiting', (tester) async {
      final backend = _RideBackend()
        ..rideRead = _rideJson(RideStatuses.earlyDropRequested, extra: {'earlyDropExpiresAt': '2026-11-04T10:01:00Z'});
      await pumpSheet(tester, backend);
      await tester.pump(EarlyDropConfig.pollInterval);
      await tester.pump();
      expect(backend.adapter.requests.where((r) => r.method == 'GET'), isNotEmpty);
      await unmount(tester);
    });
  });

  test('formatCountdown shows m:ss', () {
    expect(formatCountdown(const Duration(seconds: 45)), '0:45');
    expect(formatCountdown(const Duration(minutes: 1, seconds: 5)), '1:05');
  });
}
