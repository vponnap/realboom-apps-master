import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:rider_customerapp/core/storage/secure_storage.dart';
import 'package:rider_customerapp/core/theme/app_theme.dart';
import 'package:rider_customerapp/features/cab_booking/cab_booking_constants.dart';
import 'package:rider_customerapp/features/cab_booking/data/booking_repository.dart';
import 'package:rider_customerapp/features/cab_booking/domain/booking_details.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/screens/locate_driver_screen.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/widgets/finding_driver_map.dart';
import 'package:rider_customerapp/features/cab_booking/providers/booking_flow_provider.dart';

import '../../core/network/fake_secure_storage.dart';
import '../wallet_credits/fake_http_adapter.dart';

Map<String, Object?> _ride(String status) => {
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
    };

void main() {
  late String serverStatus;
  late ProviderContainer container;

  Future<void> pumpScreen(WidgetTester tester) async {
    tester.view.physicalSize = const Size(1200, 2600);
    tester.view.devicePixelRatio = 2;
    addTearDown(tester.view.reset);
    serverStatus = 'SEARCHING';
    final adapter = FakeHttpAdapter((o) =>
        o.method == 'GET' && o.path.endsWith('/ride/rides/r1') ? FakeReply(200, _ride(serverStatus)) : const FakeReply(404, null));
    final Dio dio = fakeDio(adapter);
    final repository = BookingRepository(locationDio: dio, pricingDio: dio, rideDio: dio, customerServiceDio: dio);
    container = ProviderContainer(overrides: [
      bookingRepositoryProvider.overrideWithValue(repository),
      rideMapBuilderProvider.overrideWithValue((center, markers) => const SizedBox(key: ValueKey('test-map'))),
      secureStorageProvider.overrideWithValue(FakeSecureStorage(userId: 'u1') as SecureStorageService),
      bookingFlowProvider.overrideWith((ref) => BookingFlowNotifier(repository, now: () => DateTime.now())
        ..restoreBooking(BookingDetails.fromJson({..._ride('SEARCHING'), 'createdAt': DateTime.now().toIso8601String()}))),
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
    // Lets the first nearby-vehicles read (map) finish.
    await tester.pump(const Duration(milliseconds: 1));
  }

  testWidgets('searching shows the elapsed time; NO_DRIVER replaces the spinner with "Unable to book"', (tester) async {
    await pumpScreen(tester);
    expect(find.textContaining('Searching for 00:0'), findsOneWidget);
    expect(find.text('Open live tracking'), findsOneWidget);

    // The server ends the search; the next re-read (every 4 s) brings NO_DRIVER even if the frame was missed.
    serverStatus = 'NO_DRIVER';
    await tester.pump(const Duration(seconds: 4));
    await tester.pump(const Duration(milliseconds: 100));

    expect(find.text(SearchingStrings.noDriverTitle), findsOneWidget);
    expect(find.text(SearchingStrings.tryAgain), findsOneWidget);
    expect(find.text(SearchingStrings.cancel), findsOneWidget);
    expect(find.text('Open live tracking'), findsNothing);

    await tester.tap(find.text(SearchingStrings.cancel));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 500));
    expect(find.text('Home'), findsOneWidget);
    expect(container.read(bookingFlowProvider).rideId, isNull);
  });

  testWidgets('the NO_DRIVER frame shows the panel at once', (tester) async {
    await pumpScreen(tester);

    container.read(bookingFlowProvider.notifier).applyLifecycleFrame({'event': 'NO_DRIVER', 'rideId': 'r1'});
    await tester.pump();

    expect(find.text(SearchingStrings.noDriverTitle), findsOneWidget);
    expect(find.text(SearchingStrings.headerTitle), findsOneWidget);
    await tester.pumpWidget(const SizedBox());
  });
}
