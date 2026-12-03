import 'dart:async';

import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:rider_driverapp/core/models/money.dart';
import 'package:rider_driverapp/core/location/driver_foreground_service.dart';
import 'package:rider_driverapp/core/network/trip_action_outbox.dart';
import 'package:rider_driverapp/core/notifications/in_app_notification_store.dart';
import 'package:rider_driverapp/core/overlay/ride_status_overlay_service.dart';
import 'package:rider_driverapp/core/socket/driver_socket_service.dart';
import 'package:rider_driverapp/core/socket/ride_cancellation.dart';
import 'package:rider_driverapp/core/theme/app_theme.dart';
import 'package:rider_driverapp/features/auth/data/auth_repository.dart';
import 'package:rider_driverapp/features/auth/presentation/auth_constants.dart';
import 'package:rider_driverapp/features/auth/presentation/screens/login_screen.dart';
import 'package:rider_driverapp/features/auth/providers/auth_provider.dart';
import 'package:rider_driverapp/features/dashboard/data/dashboard_repository.dart';
import 'package:rider_driverapp/features/more/presentation/screens/notifications_screen.dart';
import 'package:rider_driverapp/features/notifications/data/notification_inbox_repository.dart';
import 'package:rider_driverapp/features/notifications/notification_strings.dart';
import 'package:rider_driverapp/features/payment/data/payment_repository.dart';
import 'package:rider_driverapp/features/payment/domain/payment_models.dart';
import 'package:rider_driverapp/features/profile/data/upi_payee_provider.dart';
import 'package:rider_driverapp/features/trips/domain/upi_payment_constants.dart';
import 'package:rider_driverapp/features/trips/data/customer_rating_repository.dart';
import 'package:rider_driverapp/features/trips/domain/ride_request.dart';
import 'package:rider_driverapp/features/trips/domain/ride_snapshot.dart';
import 'package:rider_driverapp/features/trips/presentation/ride_cancellation_guard.dart';
import 'package:rider_driverapp/features/trips/presentation/screens/trip_summary_screen.dart';
import 'package:rider_driverapp/features/trips/presentation/trip_summary_constants.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../support/fake_http.dart';
import '../support/fake_secure_storage.dart';

class _Storage extends FakeSecureStorage {
  @override
  Future<String?> getPhone() async => null;
}

class _AuthRepo extends Fake implements AuthRepository {}

class _Foreground extends Fake implements DriverForegroundService {}

class _Overlay extends Fake implements RideStatusOverlayService {}

class _Dashboard extends Fake implements DashboardRepository {
  _Dashboard({this.snapshot, this.confirmError});

  final RideSnapshot? snapshot;
  final Object? confirmError;
  final List<String> confirmed = [];
  int fetches = 0;

  @override
  Future<void> confirmCashPayment(String rideId, {String collectedVia = CashCollectedVia.cash}) async {
    confirmed.add(rideId);
    if (confirmError != null) throw confirmError!;
  }

  @override
  Future<RideSnapshot?> fetchRide(String rideId) async {
    fetches++;
    return snapshot;
  }
}

class _Payments extends Fake implements DriverPaymentRepository {}

class _Ratings extends Fake implements CustomerRatingRepository {
  final List<(String, int)> sent = [];

  @override
  Future<CustomerRatingOutcome> submit({required String rideId, required int rating, String? comment}) async {
    sent.add((rideId, rating));
    return CustomerRatingOutcome.saved;
  }
}

class _Inbox extends Fake implements NotificationInboxRepository {
  @override
  Future<List<InboxNotification>> fetch({int page = 0}) async => const [];
}

/// Pumps [screen] at `/` with a `/dashboard` route, so `context.go('/dashboard')` can be observed.
Future<void> _pumpRouted(WidgetTester tester, Widget screen, List<Override> overrides) async {
  await tester.binding.setSurfaceSize(const Size(800, 1800));
  addTearDown(() => tester.binding.setSurfaceSize(null));
  final router = GoRouter(routes: [
    GoRoute(path: '/', builder: (_, __) => screen),
    GoRoute(path: '/dashboard', builder: (_, __) => const Scaffold(body: Text('HOME'))),
  ]);
  await tester.pumpWidget(ProviderScope(
    // No UPI ID: the cash card, never a payout-account lookup over the network.
    overrides: [upiPayeeProvider.overrideWith((ref) async => null), ...overrides],
    child: MaterialApp.router(theme: AppTheme.light(), routerConfig: router),
  ));
  await tester.pump();
}

const _inr250 = Money(code: 'INR', value: 250);
const _cashRide = RideRequest(rideId: 'r1', amount: _inr250, fareAmount: _inr250, paymentMethod: 'Cash');

void main() {
  setUp(() => SharedPreferences.setMockInitialValues({}));

  testWidgets('item 3: Mobile -> Email -> Mobile swaps the keyboard type', (tester) async {
    await tester.binding.setSurfaceSize(const Size(800, 1800));
    addTearDown(() => tester.binding.setSurfaceSize(null));
    await tester.pumpWidget(ProviderScope(
      overrides: [
        authStateProvider.overrideWith((ref) => AuthNotifier(
              _AuthRepo(),
              _Storage(),
              ref.read(driverSocketProvider.notifier),
              _Foreground(),
              _Overlay(),
            )),
      ],
      child: MaterialApp(theme: AppTheme.light(), home: const LoginScreen()),
    ));
    await tester.pump();

    TextInputType? keyboardOf(String key) =>
        tester.widget<EditableText>(find.descendant(of: find.byKey(ValueKey(key)), matching: find.byType(EditableText))).keyboardType;

    expect(keyboardOf(LoginFieldKeys.mobile), TextInputType.number);
    await tester.tap(find.text('Continue with Email'));
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey(LoginFieldKeys.mobile)), findsNothing);
    expect(keyboardOf(LoginFieldKeys.email), TextInputType.emailAddress);
    expect(tester.binding.focusManager.primaryFocus?.context?.findAncestorWidgetOfExactType<TextFormField>()?.key,
        const ValueKey(LoginFieldKeys.email));

    await tester.tap(find.text('Back to phone login'));
    await tester.pumpAndSettle();
    expect(keyboardOf(LoginFieldKeys.mobile), TextInputType.number);
  });

  group('item 11: Back to Home on an unconfirmed cash ride', () {
    testWidgets('Yes confirms the cash, then goes home', (tester) async {
      final dashboard = _Dashboard();
      await _pumpRouted(tester, const TripSummaryScreen(ride: _cashRide), [
        dashboardRepositoryProvider.overrideWithValue(dashboard),
        driverPaymentRepositoryProvider.overrideWithValue(_Payments()),
      ]);

      await tester.tap(find.byKey(const ValueKey(TripSummaryKeys.backHome)));
      await tester.pumpAndSettle();
      expect(find.text(TripSummaryStrings.cashQuestionBody(_inr250.format(decimalDigits: 0))), findsOneWidget);
      await tester.tap(find.byKey(const ValueKey(TripSummaryKeys.cashYes)));
      await tester.pumpAndSettle();

      expect(dashboard.confirmed, ['r1']);
      expect(find.text('HOME'), findsOneWidget);
    });

    testWidgets('No leaves the ride pending (no confirm call) and goes home', (tester) async {
      final dashboard = _Dashboard();
      await _pumpRouted(tester, const TripSummaryScreen(ride: _cashRide), [
        dashboardRepositoryProvider.overrideWithValue(dashboard),
        driverPaymentRepositoryProvider.overrideWithValue(_Payments()),
      ]);

      await tester.tap(find.byKey(const ValueKey(TripSummaryKeys.backHome)));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const ValueKey(TripSummaryKeys.cashNo)));
      await tester.pumpAndSettle();

      expect(dashboard.confirmed, isEmpty);
      expect(find.text('HOME'), findsOneWidget);
    });

    testWidgets('confirm-cash refused with 409 (open dispute): stays and shows the server message', (tester) async {
      final request = RequestOptions(path: '/confirm-cash');
      final dashboard = _Dashboard(
        confirmError: DioException(
          requestOptions: request,
          response: Response(
            requestOptions: request,
            statusCode: 409,
            data: {'status': false, 'errorMsg': 'A fare dispute is open for this ride.'},
          ),
        ),
      );
      await _pumpRouted(tester, const TripSummaryScreen(ride: _cashRide), [
        dashboardRepositoryProvider.overrideWithValue(dashboard),
        driverPaymentRepositoryProvider.overrideWithValue(_Payments()),
      ]);

      await tester.tap(find.byKey(const ValueKey(TripSummaryKeys.backHome)));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const ValueKey(TripSummaryKeys.cashYes)));
      await tester.pumpAndSettle();

      expect(find.text('HOME'), findsNothing);
      expect(find.text('A fare dispute is open for this ride.'), findsOneWidget);
    });
  });

  testWidgets('item 12: a summary opened without a fare shows the ride service fare, not 0', (tester) async {
    final dashboard = _Dashboard(snapshot: RideSnapshot.fromJson({'id': 's1', 'status': 'PAYMENT_PENDING', 'estimatedFare': 320}));
    await _pumpRouted(tester, const TripSummaryScreen(ride: RideRequest(rideId: 's1', paymentMethod: 'UPI')), [
      dashboardRepositoryProvider.overrideWithValue(dashboard),
      driverPaymentRepositoryProvider.overrideWithValue(_PollingPayments()),
    ]);
    await tester.pump();

    expect(dashboard.fetches, 1);
    expect(find.text('₹320.00'), findsWidgets);
  });

  testWidgets('item 10: the driver rates the rider from the summary', (tester) async {
    final ratings = _Ratings();
    await _pumpRouted(tester, const TripSummaryScreen(ride: _cashRide), [
      dashboardRepositoryProvider.overrideWithValue(_Dashboard()),
      driverPaymentRepositoryProvider.overrideWithValue(_Payments()),
      customerRatingRepositoryProvider.overrideWithValue(ratings),
    ]);

    await tester.ensureVisible(find.byKey(const ValueKey('${TripSummaryKeys.ratingStarPrefix}4')));
    await tester.tap(find.byKey(const ValueKey('${TripSummaryKeys.ratingStarPrefix}4')));
    await tester.pump();
    await tester.tap(find.byKey(const ValueKey(TripSummaryKeys.rateSubmit)));
    await tester.pumpAndSettle();

    expect(ratings.sent, [('r1', 4)]);
    expect(find.text(TripSummaryStrings.rateThanks), findsOneWidget);
  });

  testWidgets('item 7: a customer cancellation closes the trip screen and goes home', (tester) async {
    SharedPreferences.setMockInitialValues({});
    late ProviderContainer container;
    await _pumpRouted(
      tester,
      Consumer(builder: (context, ref, _) {
        container = ProviderScope.containerOf(context);
        return const RideCancellationGuard(rideId: 'r9', child: Scaffold(body: Text('TRIP')));
      }),
      [
        dashboardRepositoryProvider.overrideWithValue(_Dashboard()),
        tripActionOutboxProvider.overrideWithValue(TripActionOutbox(fakeDio(FakeHttpAdapter((_) async => (200, null))))),
      ],
    );
    expect(find.text('TRIP'), findsOneWidget);

    SelfCancelledRides.clear();
    container.read(driverSocketProvider.notifier).reportRideCancelled('other-ride');
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey(RideCancellationStrings.dialogKey)), findsNothing);

    container.read(driverSocketProvider.notifier).reportRideCancelled('r9', reason: 'Plans changed');
    await tester.pumpAndSettle();
    expect(find.text(RideCancellationStrings.title), findsOneWidget);
    expect(find.text(RideCancellationStrings.bodyWithReason('Plans changed')), findsOneWidget);

    await tester.tap(find.text(RideCancellationStrings.backHome));
    await tester.pumpAndSettle();
    expect(find.text('HOME'), findsOneWidget);
  });

  testWidgets('item 7: the driver own cancel is not announced', (tester) async {
    late ProviderContainer container;
    await _pumpRouted(
      tester,
      Consumer(builder: (context, ref, _) {
        container = ProviderScope.containerOf(context);
        return const RideCancellationGuard(rideId: 'r5', child: Scaffold(body: Text('TRIP')));
      }),
      [dashboardRepositoryProvider.overrideWithValue(_Dashboard())],
    );
    SelfCancelledRides.mark('r5');
    container.read(driverSocketProvider.notifier).reportRideCancelled('r5');
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey(RideCancellationStrings.dialogKey)), findsNothing);
    SelfCancelledRides.clear();
  });

  testWidgets('item 4: an empty inbox shows the empty state, not an error', (tester) async {
    await _pumpRouted(tester, const NotificationsScreen(), [
      notificationInboxRepositoryProvider.overrideWithValue(_Inbox()),
      inAppNotificationsProvider.overrideWith((ref) => InAppNotificationsNotifier()),
    ]);
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey(NotificationStrings.emptyStateKey)), findsOneWidget);
    expect(find.text('Something went wrong'), findsNothing);
  });

  // Keeps SystemChannels quiet for the haptics the summary fires.
  setUpAll(() {
    TestWidgetsFlutterBinding.ensureInitialized();
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(SystemChannels.platform, (_) async => null);
  });
}

class _PollingPayments extends Fake implements DriverPaymentRepository {
  @override
  Future<DriverPaymentTransaction?> checkPaymentByRideId(String rideId) async => null;
}
