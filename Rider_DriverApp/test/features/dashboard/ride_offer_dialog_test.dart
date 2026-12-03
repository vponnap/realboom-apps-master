import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:rider_driverapp/core/models/money.dart';
import 'package:rider_driverapp/core/socket/driver_socket_service.dart';
import 'package:rider_driverapp/core/theme/app_theme.dart';
import 'package:rider_driverapp/features/dashboard/data/dashboard_repository.dart';
import 'package:rider_driverapp/features/dashboard/domain/ride_request_events.dart';
import 'package:rider_driverapp/features/dashboard/presentation/ride_offer_providers.dart';
import 'package:rider_driverapp/features/dashboard/presentation/screens/ride_request_dialog.dart';
import 'package:rider_driverapp/features/trips/domain/ride_request.dart';

/// Records the answers the sheet hands back to dispatch.
class _RecordingDashboard extends Fake implements DashboardRepository {
  final List<(String rideId, String eventType)> events = [];

  @override
  Future<void> recordRideRequestEvent({
    required String driverId,
    required String rideId,
    required String eventType,
    String? reason,
  }) async {
    events.add((rideId, eventType));
  }
}

/// The driver shell's offer handling (same function the real shell calls) around a home screen.
class _OfferShell extends ConsumerWidget {
  const _OfferShell({required this.child});

  final Widget child;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    ref.listen(driverSocketProvider.select((s) => s.requests), (prev, next) => presentNewRideOffers(context, prev, next));
    return Scaffold(body: child);
  }
}

const _home = 'Home dashboard - online';
const _title = 'New Ride Request';

void main() {
  late ProviderContainer container;
  late _RecordingDashboard dashboard;

  DriverSocketNotifier socket() => container.read(driverSocketProvider.notifier);

  Future<void> pumpApp(WidgetTester tester) async {
    tester.view.physicalSize = const Size(1200, 2600);
    tester.view.devicePixelRatio = 2;
    addTearDown(tester.view.reset);
    dashboard = _RecordingDashboard();
    container = ProviderContainer(overrides: [
      dashboardRepositoryProvider.overrideWithValue(dashboard),
      offerDriverIdProvider.overrideWithValue('d1'),
    ]);
    addTearDown(container.dispose);
    final router = GoRouter(initialLocation: '/dashboard', routes: [
      ShellRoute(
        builder: (context, state, child) => _OfferShell(child: child),
        routes: [GoRoute(path: '/dashboard', builder: (_, __) => const Center(child: Text(_home)))],
      ),
    ]);
    addTearDown(router.dispose);
    await tester.pumpWidget(UncontrolledProviderScope(
      container: container,
      child: MaterialApp.router(theme: AppTheme.light(), routerConfig: router),
    ));
    await tester.pumpAndSettle();
  }

  Future<void> offer(WidgetTester tester, String rideId, {DateTime? expiresAt, int? ttl}) async {
    socket().addExternalRideRequest(RideRequest(
      rideId: rideId,
      pickup: 'MG Road',
      drop: 'Hebbal',
      amount: const Money(code: 'INR', value: 180),
      offerExpiresAt: expiresAt,
      offerTtlSeconds: ttl,
    ));
    await tester.pumpAndSettle();
  }

  void expectHomeOnly() {
    expect(find.text(_title), findsNothing);
    expect(find.text(_home), findsOneWidget, reason: 'the dashboard must be back, not an empty (black) navigator');
  }

  testWidgets('an unanswered offer counts down 20 s, then closes, hands the ride back and shows the dashboard',
      (tester) async {
    await pumpApp(tester);
    await offer(tester, 'r1');

    expect(find.text(_title), findsOneWidget);
    expect(find.text('20'), findsOneWidget);

    await tester.pump(const Duration(seconds: 19));
    expect(find.text(_title), findsOneWidget);
    expect(find.text('1'), findsOneWidget);

    await tester.pump(const Duration(seconds: 1));
    await tester.pumpAndSettle();

    expectHomeOnly();
    expect(dashboard.events, [('r1', RideRequestEvents.missed)]);
    expect(container.read(driverSocketProvider).requests, isEmpty);
    expect(tester.takeException(), isNull);
  });

  testWidgets('the countdown follows the server expiry when the offer carries one', (tester) async {
    await pumpApp(tester);
    await offer(tester, 'r1', expiresAt: DateTime.now().toUtc().add(const Duration(seconds: 8)), ttl: 20);

    expect(find.text('8'), findsOneWidget);
    await tester.pump(const Duration(seconds: 8));
    await tester.pumpAndSettle();

    expectHomeOnly();
    expect(dashboard.events, [('r1', RideRequestEvents.missed)]);
  });

  testWidgets('declining closes the sheet once and shows the dashboard', (tester) async {
    await pumpApp(tester);
    await offer(tester, 'r1');

    await tester.tap(find.text('Decline this ride'));
    await tester.pumpAndSettle();

    expectHomeOnly();
    expect(dashboard.events, [('r1', RideRequestEvents.declined)]);
    expect(tester.takeException(), isNull);
  });

  testWidgets('a ride taken by another driver (or cancelled) closes the sheet without declining it', (tester) async {
    await pumpApp(tester);
    await offer(tester, 'r1');

    // What the ride_taken / ride_cancelled_by_user / offer_expired frames do.
    socket().endOffer('r1', message: 'Ride accepted by another driver');
    await tester.pumpAndSettle();

    expectHomeOnly();
    expect(dashboard.events, isEmpty);
    expect(container.read(driverSocketProvider).lastMessage, 'Ride accepted by another driver');
  });

  testWidgets('with two offers open, the one that ends closes alone and the other stays', (tester) async {
    await pumpApp(tester);
    await offer(tester, 'r1');
    await offer(tester, 'r2');
    expect(find.text(_title), findsNWidgets(2));

    // r1 (underneath) is taken by another driver while r2 is on top.
    socket().endOffer('r1');
    await tester.pumpAndSettle();
    expect(find.text(_title), findsOneWidget);
    expect(find.text(_home), findsOneWidget);
    expect(container.read(driverSocketProvider).requests.map((r) => r.rideId), ['r2']);

    await tester.tap(find.text('Decline this ride'));
    await tester.pumpAndSettle();
    expectHomeOnly();
    expect(dashboard.events, [('r2', RideRequestEvents.declined)]);
  });

  testWidgets('a late poll or push of an offer the driver already declined does not reopen it', (tester) async {
    await pumpApp(tester);
    await offer(tester, 'r1');
    await tester.tap(find.text('Decline this ride'));
    await tester.pumpAndSettle();

    await offer(tester, 'r1');

    expectHomeOnly();
    expect(container.read(driverSocketProvider).requests, isEmpty);
  });

  testWidgets('an offer nobody shows a sheet for still leaves the request list when its window ends', (tester) async {
    dashboard = _RecordingDashboard();
    container = ProviderContainer(overrides: [dashboardRepositoryProvider.overrideWithValue(dashboard)]);
    addTearDown(container.dispose);
    await tester.pumpWidget(UncontrolledProviderScope(container: container, child: const SizedBox()));

    socket().addExternalRideRequest(const RideRequest(rideId: 'r9', offerTtlSeconds: 20));
    expect(container.read(driverSocketProvider).requests, hasLength(1));

    await tester.pump(const Duration(seconds: 23));
    expect(container.read(driverSocketProvider).requests, isEmpty);
  });
}
