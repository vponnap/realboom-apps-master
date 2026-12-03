import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_customerapp/core/constants/app_constants.dart';
import 'package:rider_customerapp/core/network/dio_client.dart';
import 'package:rider_customerapp/core/platform/external_actions.dart';
import 'package:rider_customerapp/core/theme/app_theme.dart';
import 'package:rider_customerapp/features/cab_booking/cab_booking_constants.dart';
import 'package:rider_customerapp/features/cab_booking/data/booking_repository.dart';
import 'package:rider_customerapp/features/cab_booking/domain/booking_details.dart';
import 'package:rider_customerapp/features/cab_booking/domain/map_models.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/ride_call_actions.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/trip_share_actions.dart';
import 'package:rider_customerapp/features/cab_booking/providers/booking_flow_provider.dart';
import 'package:rider_customerapp/features/cab_booking/providers/trip_share_provider.dart';

import '../wallet_credits/fake_http_adapter.dart';

class _FakeSharer extends TextSharer {
  final List<({String text, String? subject})> shared = [];

  @override
  Future<void> share(String text, {String? subject}) async => shared.add((text: text, subject: subject));
}

class _ShareBackend {
  FakeReply createReply = FakeReply(200, {
    'status': true,
    'object': {'url': 'https://track.example/track#tok123', 'expiresAt': '2026-11-04T16:00:00Z'},
  });
  FakeReply deleteReply = const FakeReply(204, null);

  late final FakeHttpAdapter adapter = FakeHttpAdapter((o) {
    if (o.path.endsWith('/share-links')) return o.method == 'POST' ? createReply : deleteReply;
    return const FakeReply(404, {'status': false});
  });

  BookingRepository repository() {
    final Dio dio = fakeDio(adapter);
    return BookingRepository(locationDio: dio, pricingDio: dio, rideDio: dio, customerServiceDio: dio);
  }
}

BookingFlowState _flow(String? status, {String? rideId = 'r1'}) => BookingFlowState(
      rideId: rideId,
      rideStatus: status,
      driverAssignment: const DriverAssignment(
        rideId: 'r1',
        driverId: 'd1',
        driverName: 'Ravi',
        vehicleNumber: 'TS09AB1234',
        vehicleType: 'CAB_ECONOMY',
      ),
    );

void main() {
  group('TripShareStrings.message', () {
    test('contains the url and the driver and vehicle when known', () {
      final text = TripShareStrings.message(url: 'https://x/track#t', driverName: 'Ravi', vehicle: 'TS09');
      expect(text, startsWith('Track my ride live: https://x/track#t'));
      expect(text, contains('Driver: Ravi'));
      expect(text, contains('Vehicle: TS09'));
      expect(TripShareStrings.message(url: 'u'), 'Track my ride live: u');
    });
  });

  group('TripShareController', () {
    test('creates the link, opens the share sheet with it and remembers it', () async {
      final backend = _ShareBackend();
      final sharer = _FakeSharer();
      final controller = TripShareController(backend.repository(), sharer);

      final outcome = await controller.share(_flow(RideStatuses.rideStarted));

      expect(outcome, TripShareOutcome.shared);
      final request = backend.adapter.requests.single;
      expect(request.method, 'POST');
      expect(request.path, endsWith('/v1/ride/rides/r1/share-links'));
      expect(sharer.shared.single.text, contains('Track my ride live: https://track.example/track#tok123'));
      expect(sharer.shared.single.text, contains('Driver: Ravi'));
      expect(sharer.shared.single.text, contains('Vehicle: TS09AB1234'));
      expect(sharer.shared.single.text, isNot(contains('CAB_ECONOMY')), reason: 'backend codes stay out of the message');
      expect(controller.state.isSharing('r1'), isTrue);
      expect(controller.state.link?.expiresAt, DateTime.utc(2026, 11, 4, 16));
    });

    test('accepts a bare {url, expiresAt} body too', () async {
      final backend = _ShareBackend()..createReply = const FakeReply(200, {'url': 'https://t/track#a'});
      final sharer = _FakeSharer();
      final outcome = await TripShareController(backend.repository(), sharer).share(_flow(RideStatuses.driverAssigned));
      expect(outcome, TripShareOutcome.shared);
      expect(sharer.shared.single.text, contains('https://t/track#a'));
    });

    test('is offered during EARLY_DROP_REQUESTED but not before a driver or after the trip', () async {
      final backend = _ShareBackend();
      final controller = TripShareController(backend.repository(), _FakeSharer());
      expect(await controller.share(_flow(RideStatuses.earlyDropRequested)), TripShareOutcome.shared);
      expect(await controller.share(_flow(RideStatuses.searching)), TripShareOutcome.notAvailable);
      expect(await controller.share(_flow(RideStatuses.paymentPending)), TripShareOutcome.notAvailable);
      expect(await controller.share(_flow(null, rideId: null)), TripShareOutcome.noActiveTrip);
      expect(backend.adapter.requests, hasLength(1));
    });

    test('409 RIDE_INVALID_STATE says the trip can no longer be shared and forgets the link', () async {
      final backend = _ShareBackend();
      final controller = TripShareController(backend.repository(), _FakeSharer());
      await controller.share(_flow(RideStatuses.rideStarted));
      backend.createReply = FakeReply(409, failEnvelope(RideErrorCodes.invalidState));
      final sharer = _FakeSharer();
      final again = TripShareController(backend.repository(), sharer);
      expect(await again.share(_flow(RideStatuses.rideStarted)), TripShareOutcome.rideEnded);
      expect(sharer.shared, isEmpty);
      expect(again.state.isSharing('r1'), isFalse);
      expect(tripShareMessage(TripShareOutcome.rideEnded), TripShareStrings.rideEnded);
    });

    test('503 RIDE_SHARE_NOT_CONFIGURED gets its own friendly message', () async {
      final backend = _ShareBackend()
        ..createReply = FakeReply(503, failEnvelope(RideErrorCodes.shareNotConfigured));
      final controller = TripShareController(backend.repository(), _FakeSharer());
      expect(await controller.share(_flow(RideStatuses.rideStarted)), TripShareOutcome.notConfigured);
      expect(tripShareMessage(TripShareOutcome.notConfigured), TripShareStrings.notConfigured);
    });

    test('any other failure is a generic failure', () async {
      final backend = _ShareBackend()..createReply = const FakeReply(500, {'status': false});
      final controller = TripShareController(backend.repository(), _FakeSharer());
      expect(await controller.share(_flow(RideStatuses.rideStarted)), TripShareOutcome.failed);
    });

    test('stop sends DELETE and forgets the link; a failure keeps it', () async {
      final backend = _ShareBackend();
      final controller = TripShareController(backend.repository(), _FakeSharer());
      await controller.share(_flow(RideStatuses.rideStarted));

      backend.deleteReply = const FakeReply(500, {'status': false});
      expect(await controller.stop('r1'), TripShareOutcome.stopFailed);
      expect(controller.state.isSharing('r1'), isTrue);

      backend.deleteReply = const FakeReply(204, null);
      expect(await controller.stop('r1'), TripShareOutcome.stopped);
      expect(backend.adapter.requests.last.method, 'DELETE');
      expect(backend.adapter.requests.last.path, endsWith('/v1/ride/rides/r1/share-links'));
      expect(controller.state.isSharing('r1'), isFalse);
    });
  });

  group('share actions in a screen', () {
    Widget host(ProviderContainer container, Widget Function(WidgetRef ref) button) => UncontrolledProviderScope(
          container: container,
          child: MaterialApp(
            theme: ThemeData(extensions: [AppTheme.paletteFor(AppThemeStyle.railConnect, Brightness.light)]),
            home: Scaffold(body: Consumer(builder: (_, ref, __) => button(ref))),
          ),
        );

    testWidgets('a share failure is shown, stopping says so', (tester) async {
      final backend = _ShareBackend()
        ..createReply = FakeReply(503, failEnvelope(RideErrorCodes.shareNotConfigured));
      final container = ProviderContainer(overrides: [
        bookingRepositoryProvider.overrideWithValue(backend.repository()),
        textSharerProvider.overrideWithValue(_FakeSharer()),
      ]);
      addTearDown(container.dispose);
      container.read(bookingFlowProvider.notifier).restoreBooking(
            BookingDetails.fromJson(const {'id': 'r1', 'status': 'RIDE_STARTED'}),
          );

      await tester.pumpWidget(host(
        container,
        (ref) => Column(children: [
          Builder(builder: (c) => TextButton(onPressed: () => shareLiveTrip(c, ref), child: const Text('share'))),
          Builder(builder: (c) => TextButton(onPressed: () => stopLiveTripShare(c, ref), child: const Text('stop'))),
        ]),
      ));
      await tester.tap(find.text('share'));
      await tester.pumpAndSettle();
      expect(find.text(TripShareStrings.notConfigured), findsOneWidget);

      await tester.tap(find.text('stop'));
      // Snackbars queue: let the first one time out.
      await tester.pump(const Duration(seconds: 5));
      await tester.pumpAndSettle();
      expect(find.text(TripShareStrings.stopped), findsOneWidget);
    });
  });

  group('startRideCall', () {
    Future<void> pumpCall(WidgetTester tester, FakeReply reply) async {
      final adapter = FakeHttpAdapter((_) => reply);
      await tester.pumpWidget(ProviderScope(
        overrides: [rideServiceDioProvider.overrideWithValue(fakeDio(adapter))],
        child: MaterialApp(
          home: Scaffold(
            body: Consumer(
              builder: (context, ref, _) =>
                  TextButton(onPressed: () => startRideCall(context, ref, 'r1'), child: const Text('call')),
            ),
          ),
        ),
      ));
      await tester.tap(find.text('call'));
      await tester.pumpAndSettle();
    }

    testWidgets('a refused call/initiate says calling is not available now', (tester) async {
      await pumpCall(tester, const FakeReply(409, {'status': false, 'errorCode': 'RIDE_INVALID_STATE'}));
      expect(find.text(RideChatStrings.callNotAllowed), findsOneWidget);
    });

    testWidgets('a failed call/initiate is shown, not swallowed', (tester) async {
      await pumpCall(tester, const FakeReply(500, {'status': false}));
      expect(find.text(RideChatStrings.callFailed), findsOneWidget);
    });
  });
}
