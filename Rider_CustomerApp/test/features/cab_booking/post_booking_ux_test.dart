import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:rider_customerapp/core/constants/app_constants.dart';
import 'package:rider_customerapp/core/network/dio_client.dart';
import 'package:rider_customerapp/core/storage/secure_storage.dart';
import 'package:rider_customerapp/core/theme/app_theme.dart';
import 'package:rider_customerapp/features/cab_booking/cab_booking_constants.dart';
import 'package:rider_customerapp/features/cab_booking/data/booking_repository.dart';
import 'package:rider_customerapp/features/cab_booking/domain/booking_details.dart';
import 'package:rider_customerapp/features/cab_booking/domain/cancellation_reason.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/cancel_ride_actions.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/finding_driver_helpers.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/ride_help_actions.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/screens/booking_confirmation_screen.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/screens/locate_driver_screen.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/widgets/finding_driver_map.dart';
import 'package:rider_customerapp/features/cab_booking/providers/booking_flow_provider.dart';
import 'package:rider_customerapp/features/cab_booking/services/active_ride_restorer.dart';
import 'package:rider_customerapp/features/cab_booking/services/ride_rating_store.dart';
import 'package:rider_customerapp/features/support/support_constants.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../../core/network/fake_secure_storage.dart';
import '../wallet_credits/fake_http_adapter.dart';

Map<String, Object?> _rideJson(String status, [Map<String, Object?> extra = const {}]) => {
      'id': 'r1',
      'status': status,
      'paymentMethod': 'CASH',
      'vehicleType': 'CAB_ECONOMY',
      'estimatedFare': 250,
      'pickupAddress': 'MG Road',
      'pickupLat': 12.97,
      'pickupLng': 77.59,
      'dropAddress': 'Hebbal',
      'dropLat': 13.03,
      'dropLng': 77.59,
      ...extra,
    };

const Map<String, Object?> _driver = {
  'driverId': 'd1',
  'driverSummary': {'name': 'Ravi', 'vehicleNumber': 'TS09 AB 1234'},
};

/// The ride catalog as Rider_RideService serves it: {status, object: [{code, label, appliesTo}]}.
const Map<String, Object?> _reasonsBody = {
  'status': true,
  'object': [
    {'code': 'CHANGE_OF_PLANS', 'label': 'Change of plans', 'appliesTo': 'RIDER'},
    {'code': 'WAIT_TOO_LONG', 'label': 'Driver is taking too long', 'appliesTo': 'RIDER'},
    {'code': 'VEHICLE_ISSUE', 'label': 'Vehicle issue', 'appliesTo': 'DRIVER'},
    {'code': 'OTHER', 'label': 'Other', 'appliesTo': 'BOTH'},
  ],
};

/// One fake backend for ride, customer and help-desk calls.
class _Backend {
  String rideStatus = 'SEARCHING';
  Object? cancellationFee;
  Set<String> serverRated = {};
  bool ratingsFail = false;
  /// Extra fields of GET /rides/r1 (the driver summary by default).
  Map<String, Object?> rideExtra = _driver;

  late final FakeHttpAdapter adapter = FakeHttpAdapter((o) {
    final path = o.path;
    if (path.endsWith('/ride/cancellation-reasons')) return const FakeReply(200, _reasonsBody);
    if (path.endsWith('/ride/rides/r1/cancel')) {
      return FakeReply(200, {
        'status': true,
        'object': _rideJson('CANCELLED', {if (cancellationFee != null) 'cancellationFee': cancellationFee}),
      });
    }
    if (o.method == 'GET' && path.endsWith('/ride/rides/r1')) return FakeReply(200, _rideJson(rideStatus, rideExtra));
    if (path.endsWith('/customers/u1/ratings')) {
      if (ratingsFail) return const FakeReply(500, {});
      return FakeReply(200, [
        for (final id in serverRated) {'id': 'f-$id', 'rideId': id, 'rating': 5},
      ]);
    }
    if (path.endsWith('/rides/r1/rating')) return const FakeReply(201, {'id': 'f1', 'rideId': 'r1'});
    if (path.endsWith('/helpdesk/tickets') && o.method == 'POST') {
      return FakeReply(201, {
        'status': true,
        'data': {'id': 't1', 'subject': (o.data as Map)['subject'], 'category': 'RIDE', 'status': 'OPEN', 'rideId': 'r1'},
      });
    }
    return const FakeReply(404, null);
  });

  Dio dio() => fakeDio(adapter);

  BookingRepository repository() {
    final d = dio();
    return BookingRepository(locationDio: d, pricingDio: d, rideDio: d, customerServiceDio: d);
  }

  List<RequestOptions> calls(String method, String pathEnd) =>
      adapter.requests.where((r) => r.method == method && r.path.endsWith(pathEnd)).toList();
}

void _tallView(WidgetTester tester) {
  tester.view.physicalSize = const Size(1200, 2800);
  tester.view.devicePixelRatio = 2;
  addTearDown(tester.view.reset);
}

void main() {
  setUp(() => SharedPreferences.setMockInitialValues({}));

  group('restore routing (9.9)', () {
    test('only rides in flight and unpaid finished rides are restored; paid and closed ones never', () {
      expect(activeRideRoute(RideStatuses.searching), ActiveRideRoutes.locateDriver);
      expect(activeRideRoute(RideStatuses.driverArriving), ActiveRideRoutes.liveRide);
      expect(activeRideRoute(RideStatuses.rideStarted), ActiveRideRoutes.liveRide);
      // A finished ride comes back only when the customer still has to pay online.
      expect(activeRideRoute(RideStatuses.paymentPending, paymentMethod: 'UPI'), ActiveRideRoutes.summary);
      expect(activeRideRoute(RideStatuses.paymentFailed, paymentMethod: 'card'), ActiveRideRoutes.summary);
      expect(activeRideRoute(RideStatuses.rideCompleted, paymentMethod: 'ONLINE'), ActiveRideRoutes.summary);
      expect(activeRideRoute(RideStatuses.paymentPending, paymentMethod: 'UPI', paid: true), isNull);
      // Wallet rides are settled by the server and cash by the driver: never reopened.
      expect(activeRideRoute(RideStatuses.paymentPending, paymentMethod: 'WALLET'), isNull);
      expect(activeRideRoute(RideStatuses.paymentPending, paymentMethod: 'Cash'), isNull);
      expect(activeRideRoute(RideStatuses.rideCompleted, paymentMethod: 'wallet'), isNull);
      expect(activeRideRoute(RideStatuses.paymentPending), isNull, reason: 'unknown method: nothing to do');
      expect(activeRideRoute(RideStatuses.paymentCompleted), isNull);
      expect(activeRideRoute(RideStatuses.closed), isNull);
      expect(activeRideRoute(RideStatuses.cancelled), isNull);
    });

    Future<(ActiveRideRestore?, BookingFlowNotifier)> restore(Map<String, Object?> ride, {String? currentRide}) async {
      final backend = _Backend();
      final repository = BookingRepository(
        locationDio: backend.dio(),
        pricingDio: backend.dio(),
        rideDio: fakeDio(FakeHttpAdapter((o) => o.path.endsWith('/rides/active')
            ? const FakeReply(200, {'status': true, 'object': {'hasActiveRide': true, 'rideId': 'r1'}})
            : FakeReply(200, ride))),
        customerServiceDio: backend.dio(),
      );
      final flow = BookingFlowNotifier(repository);
      final restorer = ActiveRideRestorer(
        fetchActiveRideId: () => repository.fetchActiveRideId(customerId: 'u1'),
        fetchRide: repository.fetchRideStatus,
        flow: () => flow,
        currentRideId: () => currentRide ?? flow.state.rideId,
        subscribe: (_) {},
        hasSession: () async => true,
      );
      return (await restorer.restore(), flow);
    }

    test('a PAYMENT_COMPLETED ride the ride service still calls active is not reopened', () async {
      final (result, flow) = await restore(_rideJson('PAYMENT_COMPLETED', {'paymentStatus': 'COMPLETED'}));
      expect(result, isNull);
      expect(flow.state.rideId, isNull, reason: 'nothing of a finished ride becomes current');
    });

    test('an online ride already paid is not reopened; an unpaid one is', () async {
      final (paid, _) = await restore(_rideJson('PAYMENT_PENDING', {'paymentStatus': 'COMPLETED', 'paymentMethod': 'UPI'}));
      expect(paid, isNull);
      final (unpaid, flow) = await restore(_rideJson('PAYMENT_PENDING', {'paymentStatus': 'PENDING', 'paymentMethod': 'UPI'}));
      expect(unpaid!.route, ActiveRideRoutes.summary);
      expect(flow.state.rideId, 'r1');
    });

    test('a wallet ride left in PAYMENT_PENDING is never reopened (the reported repeating summary)', () async {
      final (result, flow) = await restore(_rideJson('PAYMENT_PENDING', {'paymentStatus': 'PENDING', 'paymentMethod': 'WALLET'}));
      expect(result, isNull);
      expect(flow.state.rideId, isNull, reason: 'the old wallet ride never becomes the current ride');
    });

    test('a restore never replaces a different booking in progress (reconnect while booking)', () async {
      final (result, flow) = await restore(_rideJson('SEARCHING', {'paymentMethod': 'UPI'}), currentRide: 'new-ride');
      expect(result, isNull);
      expect(flow.state.rideId, isNull, reason: 'the old ride is not written over the booking in progress');
    });

    test('a cash ride waiting for the driver to confirm is not reopened', () async {
      final (result, _) = await restore(_rideJson('PAYMENT_PENDING', {'paymentStatus': 'PENDING', 'paymentMethod': 'CASH'}));
      expect(result, isNull);
    });
  });

  group('RideRatingStore (9.9)', () {
    test('remembers submit/skip per ride id across instances', () async {
      final store = RideRatingStore(fetchRatedRideIds: () async => {});
      expect(await store.isHandled('r1'), isFalse);
      await store.markHandled('r1');
      expect(await RideRatingStore(fetchRatedRideIds: () async => {}).isHandled('r1'), isTrue);
      expect(await store.isHandled('r2'), isFalse);
    });

    test('a ride rated on the server counts as handled and is remembered; a failing server does not', () async {
      final store = RideRatingStore(fetchRatedRideIds: () async => {'r9'});
      expect(await store.isHandled('r9'), isTrue);
      final offline = RideRatingStore(fetchRatedRideIds: () async => throw DioException(requestOptions: RequestOptions()));
      expect(await offline.isHandled('r9'), isTrue, reason: 'remembered locally from the first answer');
      expect(await offline.isHandled('r10'), isFalse);
    });

    test('keeps only the most recent ride ids', () async {
      final store = RideRatingStore(fetchRatedRideIds: () async => {});
      for (var i = 0; i < RideRatingConfig.maxRemembered + 5; i++) {
        await store.markHandled('r$i');
      }
      final prefs = await SharedPreferences.getInstance();
      final ids = prefs.getStringList(RideRatingConfig.handledRidesKey)!;
      expect(ids.length, RideRatingConfig.maxRemembered);
      expect(ids.first, 'r5');
      expect(await store.isHandled('r0'), isFalse);
    });

    test('the repository reads the rated ride ids from Rider_CustomerService', () async {
      final backend = _Backend()..serverRated = {'r1', 'r2'};
      expect(await backend.repository().fetchRatedRideIds('u1'), {'r1', 'r2'});
      expect(backend.calls('GET', '/v1/customer/customers/u1/ratings'), hasLength(1));
    });
  });

  group('rating sheet on the ride summary (9.9)', () {
    late _Backend backend;
    late ProviderContainer container;

    Future<void> pumpSummary(WidgetTester tester, {bool liveFinish = true, String status = 'PAYMENT_PENDING'}) async {
      _tallView(tester);
      backend.rideStatus = status;
      container = ProviderContainer(overrides: [
        bookingRepositoryProvider.overrideWithValue(backend.repository()),
        secureStorageProvider.overrideWithValue(FakeSecureStorage(userId: 'u1') as SecureStorageService),
        bookingFlowProvider.overrideWith((ref) => BookingFlowNotifier(ref.watch(bookingRepositoryProvider))
          ..restoreBooking(BookingDetails.fromJson(_rideJson(status, _driver)))
          ..reconcileRideStatus(BookingDetails.fromJson(_rideJson(status, _driver)))),
      ]);
      addTearDown(container.dispose);
      if (liveFinish) container.read(liveFinishedRideIdProvider.notifier).state = 'r1';
      final router = GoRouter(initialLocation: '/booking-confirmation', routes: [
        GoRoute(path: '/booking-confirmation', builder: (_, __) => const BookingConfirmationScreen()),
        GoRoute(path: '/home', builder: (_, __) => const Text('Home')),
      ]);
      addTearDown(router.dispose);
      await tester.pumpWidget(UncontrolledProviderScope(
        container: container,
        child: MaterialApp.router(theme: AppTheme.light(AppThemeStyle.railConnect), routerConfig: router),
      ));
      await tester.pump(RideRatingConfig.promptDelay);
      await tester.pump(const Duration(milliseconds: 100));
      await tester.pump(const Duration(milliseconds: 500));
    }

    Future<void> unmount(WidgetTester tester) async {
      await tester.pumpWidget(const SizedBox());
      await tester.pump(const Duration(seconds: 6));
    }

    setUp(() => backend = _Backend());

    testWidgets('shown once: after Skip it never opens by itself again for that ride', (tester) async {
      await pumpSummary(tester);
      expect(find.text(RideRatingStrings.title), findsOneWidget);
      await tester.tap(find.byKey(const ValueKey('rating-skip')));
      await tester.pumpAndSettle(const Duration(milliseconds: 100));
      expect(find.text(RideRatingStrings.title), findsNothing);
      await unmount(tester);

      await pumpSummary(tester);
      expect(find.text(RideRatingStrings.title), findsNothing, reason: 'Skip is remembered for r1');
      expect(find.byKey(const ValueKey('rate-driver')), findsOneWidget, reason: 'the customer can still rate on purpose');
      await unmount(tester);
    });

    testWidgets('after Submit the rating is sent and the sheet never opens by itself again', (tester) async {
      await pumpSummary(tester);
      await tester.tap(find.byIcon(Icons.star_outline_rounded).at(4));
      await tester.pump();
      await tester.tap(find.text(RideRatingStrings.submit));
      await tester.pumpAndSettle(const Duration(milliseconds: 100));
      expect(backend.calls('POST', '/rides/r1/rating'), hasLength(1));
      expect(find.text(RideRatingStrings.rated), findsOneWidget);
      await unmount(tester);

      await pumpSummary(tester);
      expect(find.text(RideRatingStrings.title), findsNothing);
      await unmount(tester);
    });

    testWidgets('a ride restored or reopened (not finished in front of the customer) does not pop the sheet',
        (tester) async {
      await pumpSummary(tester, liveFinish: false);
      expect(find.text(RideRatingStrings.title), findsNothing);
      expect(find.byKey(const ValueKey('rate-driver')), findsOneWidget);
      await unmount(tester);
    });

    testWidgets('a ride the server already has a rating for does not pop the sheet', (tester) async {
      backend.serverRated = {'r1'};
      await pumpSummary(tester);
      expect(find.text(RideRatingStrings.title), findsNothing);
      await unmount(tester);
    });

    testWidgets('a cash ride awaiting payment says to pay by cash or UPI QR and offers help with the ride',
        (tester) async {
      await pumpSummary(tester, liveFinish: false);
      expect(find.text(CashPaymentStrings.payInCashTitle('₹250')), findsOneWidget);
      expect(find.text(RideHelpStrings.button), findsOneWidget);
      await unmount(tester);
    });
  });

  group('cancel with a reason (9.8)', () {
    late _Backend backend;
    late ProviderContainer container;
    bool? result;

    Future<void> pumpHost(WidgetTester tester, {String status = RideStatuses.searching}) async {
      _tallView(tester);
      result = null;
      container = ProviderContainer(overrides: [
        bookingRepositoryProvider.overrideWithValue(backend.repository()),
        secureStorageProvider.overrideWithValue(FakeSecureStorage(userId: 'u1') as SecureStorageService),
        bookingFlowProvider.overrideWith((ref) => BookingFlowNotifier(ref.watch(bookingRepositoryProvider))
          ..restoreBooking(BookingDetails.fromJson(_rideJson(status)))),
      ]);
      addTearDown(container.dispose);
      await tester.pumpWidget(UncontrolledProviderScope(
        container: container,
        child: MaterialApp(
          theme: AppTheme.light(AppThemeStyle.railConnect),
          home: Scaffold(
            body: Consumer(
              builder: (context, ref, _) => TextButton(
                onPressed: () async => result = await cancelRideWithReason(context, ref, rideId: 'r1', status: status),
                child: const Text('cancel-host'),
              ),
            ),
          ),
        ),
      ));
      await tester.tap(find.text('cancel-host'));
      await tester.pumpAndSettle();
    }

    setUp(() => backend = _Backend());

    testWidgets('loads the rider reasons from the ride service, plus Other; nothing is sent until one is chosen',
        (tester) async {
      await pumpHost(tester);
      expect(backend.calls('GET', '/v1/ride/cancellation-reasons'), hasLength(1));
      expect(find.text('Change of plans'), findsOneWidget);
      expect(find.text('Driver is taking too long'), findsOneWidget);
      expect(find.text('Vehicle issue'), findsNothing, reason: 'driver-only reason');
      expect(find.text(CancelRideStrings.otherLabel), findsOneWidget);
      expect(find.byKey(const ValueKey('cancel-fee-warning')), findsNothing);

      final confirm = find.byKey(const ValueKey('cancel-reason-confirm'));
      expect(tester.widget<ElevatedButton>(confirm).onPressed, isNull);

      await tester.tap(find.text('Driver is taking too long'));
      await tester.pump();
      await tester.tap(confirm);
      await tester.pumpAndSettle();

      final sent = backend.calls('POST', '/rides/r1/cancel').single.data as Map;
      expect(sent['cancellationReason'], 'WAIT_TOO_LONG');
      expect(sent.containsKey('reason'), isFalse, reason: 'Ride refuses a body carrying both names');
      expect(sent['cancelledBy'], ActorRoles.customer);
      expect(result, isTrue);
      expect(find.text(CancelRideStrings.cancelled), findsOneWidget);
      expect(container.read(bookingFlowProvider).rideId, isNull, reason: 'the cancelled ride is not current any more');
    });

    testWidgets('Other needs the customer\'s own words, which are sent as the reason', (tester) async {
      await pumpHost(tester);
      await tester.tap(find.text(CancelRideStrings.otherLabel));
      await tester.pump();
      final confirm = find.byKey(const ValueKey('cancel-reason-confirm'));
      expect(tester.widget<ElevatedButton>(confirm).onPressed, isNull);
      expect(find.text(CancelRideStrings.otherRequired), findsOneWidget);

      await tester.enterText(find.byKey(const ValueKey('cancel-reason-other-text')), '  Pickup is flooded  ');
      await tester.pump();
      await tester.tap(confirm);
      await tester.pumpAndSettle();

      expect((backend.calls('POST', '/rides/r1/cancel').single.data as Map)['cancellationReason'], 'Pickup is flooded');
    });

    testWidgets('keeping the ride sends nothing', (tester) async {
      await pumpHost(tester);
      await tester.tap(find.text(CancelRideStrings.keep));
      await tester.pumpAndSettle();
      expect(backend.calls('POST', '/rides/r1/cancel'), isEmpty);
      expect(result, isFalse);
    });

    testWidgets('while the driver is arriving it warns about the fee and reports the fee charged', (tester) async {
      backend.cancellationFee = {'code': 'INR', 'value': 50};
      await pumpHost(tester, status: RideStatuses.driverArriving);
      expect(find.byKey(const ValueKey('cancel-fee-warning')), findsOneWidget);
      expect(find.text(CancelRideStrings.feeWarning), findsOneWidget);
      await tester.tap(find.text('Change of plans'));
      await tester.pump();
      await tester.tap(find.byKey(const ValueKey('cancel-reason-confirm')));
      await tester.pumpAndSettle();
      expect(find.text(CancelRideStrings.cancelledWithFee('₹50')), findsOneWidget);
    });

    test('the catalog falls back to the built-in reasons when the ride service cannot be read', () async {
      final d = fakeDio(FakeHttpAdapter((_) => const FakeReply(500, {})));
      final reasons =
          await BookingRepository(locationDio: d, pricingDio: d, rideDio: d, customerServiceDio: d).getCancellationReasons();
      expect(reasons, isNotEmpty);
      expect(reasons.last.isOther, isTrue);
      expect(reasons.where((r) => r.isOther), hasLength(1));
    });

    test('customer reasons: rider and shared entries only, de-duplicated, Other always last', () {
      final reasons = customerCancellationReasons(const [
        CancellationReason(code: 'OTHER', label: 'Other', appliesTo: 'BOTH'),
        CancellationReason(code: 'A', label: 'A', appliesTo: 'RIDER'),
        CancellationReason(code: 'A', label: 'A again', appliesTo: 'RIDER'),
        CancellationReason(code: 'B', label: 'B', appliesTo: 'DRIVER'),
        CancellationReason(code: 'C', label: 'C'),
      ]);
      expect(reasons.map((r) => r.code), ['A', 'C', 'OTHER']);
      expect(canCustomerCancel(RideStatuses.rideStarted), isFalse);
      expect(canCustomerCancel(RideStatuses.driverAtPickup), isFalse);
      expect(canCustomerCancel(RideStatuses.driverArriving), isTrue);
    });
  });

  group('finding your driver (9.7)', () {
    test('"0 drivers notified" reads as searching at first and as "none yet" only after a while', () {
      final start = DateTime(2026, 11, 9, 10);
      expect(searchProgress(notified: 0, startedAt: start, now: start.add(const Duration(seconds: 2))),
          SearchProgress.searching);
      expect(searchProgress(notified: null, startedAt: start, now: start.add(const Duration(minutes: 3))),
          SearchProgress.searching);
      expect(searchProgress(notified: 0, startedAt: start, now: start.add(FindingDriverConfig.noDriversNearbyAfter)),
          SearchProgress.noneYet);
      expect(searchProgress(notified: 3, startedAt: start, now: start), SearchProgress.notified);
    });

    testWidgets('shows the map with the pickup, honest "searching" copy and a Cancel ride button that asks a reason',
        (tester) async {
      _tallView(tester);
      final backend = _Backend();
      final container = ProviderContainer(overrides: [
        bookingRepositoryProvider.overrideWithValue(backend.repository()),
        secureStorageProvider.overrideWithValue(FakeSecureStorage(userId: 'u1') as SecureStorageService),
        rideMapBuilderProvider.overrideWithValue(
            (center, markers) => SizedBox(key: ValueKey('test-map-${markers.length}'))),
        bookingFlowProvider.overrideWith((ref) => BookingFlowNotifier(ref.watch(bookingRepositoryProvider))
          ..restoreBooking(
              BookingDetails.fromJson({..._rideJson('SEARCHING'), 'createdAt': DateTime.now().toIso8601String()}))),
      ]);
      addTearDown(container.dispose);
      final router = GoRouter(initialLocation: '/locate-driver', routes: [
        GoRoute(path: '/locate-driver', builder: (_, __) => const LocateDriverScreen()),
        GoRoute(path: '/home', builder: (_, __) => const Text('Home')),
      ]);
      addTearDown(router.dispose);
      await tester.pumpWidget(UncontrolledProviderScope(
        container: container,
        child: MaterialApp.router(theme: AppTheme.light(AppThemeStyle.railConnect), routerConfig: router),
      ));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 1));

      expect(find.byKey(const ValueKey('finding-driver-map')), findsOneWidget);
      expect(find.byKey(const ValueKey('test-map-1')), findsOneWidget, reason: 'the pickup pin');
      expect(find.text(SearchProgressStrings.searching), findsOneWidget);
      expect(find.text(SearchProgressStrings.noneYetTitle), findsNothing);

      final cancel = find.byKey(const ValueKey('locate-cancel-ride'));
      expect(cancel, findsOneWidget);
      await tester.tap(cancel);
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 500));
      expect(find.text(CancelRideStrings.title), findsOneWidget);
      await tester.tap(find.text('Change of plans'));
      await tester.pump();
      await tester.tap(find.byKey(const ValueKey('cancel-reason-confirm')));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 500));
      await tester.pump(const Duration(milliseconds: 500));
      expect(find.text('Home'), findsOneWidget);
      expect((backend.calls('POST', '/rides/r1/cancel').single.data as Map)['cancellationReason'], 'CHANGE_OF_PLANS');
      await tester.pumpWidget(const SizedBox());
    });
  });

  group('help from a ride (9.10)', () {
    testWidgets('"Need help with this ride" opens the ticket form about the ride and sends rideId + RIDE',
        (tester) async {
      _tallView(tester);
      final backend = _Backend();
      await tester.pumpWidget(ProviderScope(
        overrides: [adminApiDioProvider.overrideWithValue(backend.dio())],
        child: MaterialApp(
          theme: AppTheme.light(AppThemeStyle.railConnect),
          home: const Scaffold(body: Center(child: NeedHelpWithRideButton(rideId: 'r1234567890'))),
        ),
      ));
      await tester.tap(find.text(RideHelpStrings.button));
      await tester.pumpAndSettle();

      expect(find.text(SupportStrings.aboutRide('r1234567')), findsOneWidget);
      await tester.enterText(find.byKey(const ValueKey('ticket-subject')), 'Driver was rude');
      await tester.enterText(find.byKey(const ValueKey('ticket-message')), 'He shouted at me.');
      await tester.tap(find.byKey(const ValueKey('ticket-submit')));
      await tester.pumpAndSettle();

      final body = backend.calls('POST', '/v1/helpdesk/tickets').single.data as Map;
      expect(body['rideId'], 'r1234567890');
      expect(body['category'], 'RIDE');
      expect(body['subject'], 'Driver was rude');
      expect(find.text(SupportStrings.created), findsOneWidget);
    });
  });

  group('UPI paid to the driver directly (D12)', () {
    Future<_Backend> pumpUpiSummary(WidgetTester tester, {required Map<String, Object?> driver}) async {
      _tallView(tester);
      final backend = _Backend()
        ..rideStatus = 'PAYMENT_PENDING'
        ..rideExtra = {...driver, 'paymentMethod': 'UPI'};
      final ride = BookingDetails.fromJson(_rideJson('PAYMENT_PENDING', {...driver, 'paymentMethod': 'UPI'}));
      final container = ProviderContainer(overrides: [
        bookingRepositoryProvider.overrideWithValue(backend.repository()),
        secureStorageProvider.overrideWithValue(FakeSecureStorage(userId: 'u1') as SecureStorageService),
        bookingFlowProvider.overrideWith((ref) => BookingFlowNotifier(ref.watch(bookingRepositoryProvider))
          ..restoreBooking(ride)
          ..reconcileRideStatus(ride)),
      ]);
      addTearDown(container.dispose);
      final router = GoRouter(initialLocation: '/booking-confirmation', routes: [
        GoRoute(path: '/booking-confirmation', builder: (_, __) => const BookingConfirmationScreen()),
      ]);
      addTearDown(router.dispose);
      await tester.pumpWidget(UncontrolledProviderScope(
        container: container,
        child: MaterialApp.router(theme: AppTheme.light(AppThemeStyle.railConnect), routerConfig: router),
      ));
      await tester.pump(const Duration(milliseconds: 100));
      await tester.pump(const Duration(milliseconds: 100));
      return backend;
    }

    testWidgets("shows the driver's UPI QR and Pay by UPI, and never opens the payment gateway", (tester) async {
      final backend = await pumpUpiSummary(tester, driver: {
        'driverId': 'd1',
        'driverSummary': {'name': 'Ravi', 'upiId': 'ravi@okhdfc'},
      });

      expect(find.byKey(const ValueKey(UpiPayConstants.cardKey)), findsOneWidget);
      expect(find.byKey(const ValueKey(UpiPayConstants.payButtonKey)), findsOneWidget);
      expect(find.text(UpiDirectPaymentStrings.paysTo('ravi@okhdfc')), findsOneWidget);
      expect(backend.adapter.requests.where((r) => r.path.contains('/payment')), isEmpty,
          reason: 'UPI is paid to the driver: no payment is created at the gateway');
      await tester.pumpWidget(const SizedBox());
      await tester.pump(const Duration(seconds: 6));
    });

    testWidgets('without a driver UPI ID the pay-the-driver card shows instead', (tester) async {
      await pumpUpiSummary(tester, driver: _driver);

      expect(find.byKey(const ValueKey(UpiPayConstants.cardKey)), findsNothing);
      expect(find.text(CashPaymentStrings.payInCashTitle('₹250')), findsOneWidget);
      await tester.pumpWidget(const SizedBox());
      await tester.pump(const Duration(seconds: 6));
    });
  });
}
