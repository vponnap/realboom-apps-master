import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_customerapp/core/constants/app_constants.dart';
import 'package:rider_customerapp/core/storage/secure_storage.dart';
import 'package:rider_customerapp/core/theme/app_theme.dart';
import 'package:rider_customerapp/features/cab_booking/cab_booking_constants.dart';
import 'package:rider_customerapp/features/cab_booking/data/booking_repository.dart';
import 'package:rider_customerapp/features/cab_booking/domain/booking_details.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/widgets/no_driver_found_panel.dart';
import 'package:rider_customerapp/features/cab_booking/providers/booking_flow_provider.dart';

import '../../core/network/fake_secure_storage.dart';
import '../wallet_credits/fake_http_adapter.dart';

/// Ride service fake: books rides (POST /rides answers ride [nextRideId]), cancels, and reads ride r1.
class _RideBackend {
  String nextRideId = 'r2';
  bool bookingFails = false;
  String r1Status = 'SEARCHING';

  late final FakeHttpAdapter adapter = FakeHttpAdapter((o) {
    if (o.method == 'POST' && o.path.endsWith('/ride/rides')) {
      return bookingFails
          ? const FakeReply(503, {'status': false, 'errorMsg': 'down'})
          : FakeReply(200, {'status': true, 'object': _rideJson(nextRideId, 'SEARCHING')});
    }
    if (o.method == 'POST' && o.path.endsWith('/cancel')) return const FakeReply(200, {'status': true});
    if (o.method == 'GET' && o.path.endsWith('/ride/rides/r1')) return FakeReply(200, _rideJson('r1', r1Status));
    return const FakeReply(404, {'status': false});
  });

  List<RequestOptions> get bookings =>
      adapter.requests.where((o) => o.method == 'POST' && o.path.endsWith('/ride/rides')).toList();

  List<RequestOptions> get cancels => adapter.requests.where((o) => o.path.endsWith('/cancel')).toList();

  BookingRepository repository() {
    final Dio dio = fakeDio(adapter);
    return BookingRepository(locationDio: dio, pricingDio: dio, rideDio: dio, customerServiceDio: dio);
  }
}

Map<String, Object?> _rideJson(String id, String status) => {
      'id': id,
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
      'distanceKm': 7.2,
      'createdAt': '2026-11-08T10:00:00',
    };

final _start = DateTime(2026, 11, 8, 10);

/// A ride r1 that is searching for a driver (as the app has it after booking or a restore).
BookingFlowNotifier _searching(_RideBackend backend) =>
    BookingFlowNotifier(backend.repository(), now: () => _start)..restoreBooking(BookingDetails.fromJson(_rideJson('r1', 'SEARCHING')));

void main() {
  group('the search ends without a driver', () {
    test('the NO_DRIVER frame ends a search', () {
      final flow = _searching(_RideBackend());
      expect(flow.state.isSearching, isTrue);

      flow.applyLifecycleFrame({'event': 'NO_DRIVER', 'rideId': 'r1', 'status': 'NO_DRIVER'});

      expect(flow.state.rideStatus, RideStatuses.noDriver);
      expect(flow.state.noDriverFound, isTrue);
      expect(flow.state.isSearching, isFalse);
    });

    test('the NO_DRIVER_FOUND push and the polled status end it too', () async {
      final push = _searching(_RideBackend())..applyLifecycleFrame({'event': 'NO_DRIVER_FOUND', 'rideId': 'r1'});
      expect(push.state.noDriverFound, isTrue);

      final backend = _RideBackend()..r1Status = 'NO_DRIVER';
      final polled = _searching(backend);
      await polled.refreshRideStatus();
      expect(polled.state.noDriverFound, isTrue);
    });

    test('a late NO_DRIVER frame never undoes an assigned driver or touches another ride', () {
      final flow = _searching(_RideBackend())
        ..reconcileRideStatus(BookingDetails.fromJson({..._rideJson('r1', 'DRIVER_ASSIGNED'), 'driverId': 'd1'}));

      flow.applyLifecycleFrame({'event': 'NO_DRIVER', 'rideId': 'r1'});
      flow.applyLifecycleFrame({'event': 'NO_DRIVER', 'rideId': 'other'});

      expect(flow.state.rideStatus, RideStatuses.driverAssigned);
    });
  });

  group('try again', () {
    test('books the same pickup, drop and vehicle again and starts a new search', () async {
      final backend = _RideBackend();
      final flow = _searching(backend)..applyLifecycleFrame({'event': 'NO_DRIVER', 'rideId': 'r1'});

      final rideId = await flow.retryBooking('u1');

      expect(rideId, 'r2');
      expect(backend.cancels, isEmpty, reason: 'a ride the server already ended is not cancelled');
      final body = backend.bookings.single.data as Map;
      expect(body['pickupLat'], 12.97);
      expect(body['dropLat'], 13.03);
      expect(body['pickupAddress'], 'MG Road');
      expect(body['dropAddress'], 'Hebbal');
      expect(body['vehicleType'], 'CAB_ECONOMY');
      expect(flow.state.rideId, 'r2');
      expect(flow.state.rideStatus, RideStatuses.localPending);
      expect(flow.state.isSearching, isTrue);
      expect(flow.state.searchStartedAt, _start);
    });

    test('after the app gave up on a search the server still lists, it is cancelled before booking again', () async {
      final backend = _RideBackend();
      final flow = _searching(backend);

      await flow.retryBooking('u1');

      expect(backend.cancels.single.path, endsWith('/rides/r1/cancel'));
      expect(backend.bookings, hasLength(1));
      expect(backend.adapter.requests.indexOf(backend.cancels.single),
          lessThan(backend.adapter.requests.indexOf(backend.bookings.single)));
    });

    test('a restored search counts from the ride creation', () {
      final flow = _searching(_RideBackend());
      expect(flow.state.searchStartedAt, DateTime.parse('2026-11-08T10:00:00'));
    });
  });

  group('the "unable to book" panel', () {
    late _RideBackend backend;
    late ProviderContainer container;
    String? rebooked;
    var cancelled = false;

    Future<void> pumpPanel(WidgetTester tester, {bool serverEnded = true}) async {
      backend = _RideBackend();
      rebooked = null;
      cancelled = false;
      container = ProviderContainer(overrides: [
        bookingRepositoryProvider.overrideWithValue(backend.repository()),
        secureStorageProvider.overrideWithValue(FakeSecureStorage(userId: 'u1') as SecureStorageService),
        bookingFlowProvider.overrideWith((ref) {
          final flow = _searching(backend);
          if (serverEnded) flow.applyLifecycleFrame({'event': 'NO_DRIVER', 'rideId': 'r1'});
          return flow;
        }),
      ]);
      addTearDown(container.dispose);
      await tester.pumpWidget(UncontrolledProviderScope(
        container: container,
        child: MaterialApp(
          theme: AppTheme.light(AppThemeStyle.railConnect),
          home: Scaffold(
            body: NoDriverFoundPanel(onRebooked: (id) => rebooked = id, onCancelled: () => cancelled = true),
          ),
        ),
      ));
    }

    testWidgets('says the ride could not be booked, with Try again and Cancel', (tester) async {
      await pumpPanel(tester);

      expect(find.text(SearchingStrings.noDriverTitle), findsOneWidget);
      expect(find.text(SearchingStrings.noDriverBody), findsOneWidget);
      expect(find.text(SearchingStrings.tryAgain), findsOneWidget);
      expect(find.text(SearchingStrings.cancel), findsOneWidget);
    });

    testWidgets('Try again books the trip again and hands the new ride to the screen', (tester) async {
      await pumpPanel(tester);

      await tester.tap(find.text(SearchingStrings.tryAgain));
      await tester.pumpAndSettle();

      expect(rebooked, 'r2');
      expect(container.read(bookingFlowProvider).isSearching, isTrue);
      expect(backend.bookings, hasLength(1));
    });

    testWidgets('a failed new booking stays on the panel with an error', (tester) async {
      await pumpPanel(tester);
      backend.bookingFails = true;

      await tester.tap(find.text(SearchingStrings.tryAgain));
      await tester.pumpAndSettle();

      expect(rebooked, isNull);
      expect(find.text(SearchingStrings.retryFailed), findsOneWidget);
      expect(find.text(SearchingStrings.tryAgain), findsOneWidget);
    });

    testWidgets('Cancel forgets the ended search and leaves', (tester) async {
      await pumpPanel(tester);

      await tester.tap(find.text(SearchingStrings.cancel));
      await tester.pumpAndSettle();

      expect(cancelled, isTrue);
      expect(container.read(bookingFlowProvider).rideId, isNull);
      expect(backend.cancels, isEmpty);
    });

    testWidgets('Cancel after the app gave up also cancels the search on the server', (tester) async {
      await pumpPanel(tester, serverEnded: false);

      await tester.tap(find.text(SearchingStrings.cancel));
      await tester.pumpAndSettle();

      expect(cancelled, isTrue);
      expect(backend.cancels.single.path, endsWith('/rides/r1/cancel'));
    });
  });

  test('the elapsed search time reads as minutes and seconds', () {
    expect(SearchingStrings.searchingFor(const Duration(seconds: 5)), 'Searching for 00:05');
    expect(SearchingStrings.searchingFor(const Duration(minutes: 4, seconds: 1)), 'Searching for 04:01');
    expect(SearchingStrings.searchingFor(const Duration(seconds: -3)), 'Searching for 00:00');
    // The app's own give-up comes only after the server's longest timeout (300 s) and its sweep.
    expect(SearchingConfig.clientGiveUp, greaterThan(const Duration(seconds: 300)));
  });
}
