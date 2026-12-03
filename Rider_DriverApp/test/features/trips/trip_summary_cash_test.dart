import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/models/money.dart';
import 'package:rider_driverapp/core/theme/app_theme.dart';
import 'package:rider_driverapp/features/dashboard/data/dashboard_repository.dart';
import 'package:rider_driverapp/features/payment/data/payment_repository.dart';
import 'package:rider_driverapp/features/payment/domain/payment_models.dart';
import 'package:rider_driverapp/features/profile/data/upi_payee_provider.dart';
import 'package:rider_driverapp/features/trips/domain/upi_payment_constants.dart';
import 'package:rider_driverapp/features/trips/presentation/widgets/upi_pay_qr.dart';
import 'package:rider_driverapp/features/trips/domain/ride_request.dart';
import 'package:rider_driverapp/features/trips/presentation/screens/trip_summary_screen.dart';
import 'package:rider_driverapp/features/trips/presentation/trip_summary_constants.dart';

/// Records confirm-cash calls; each call completes with the next queued outcome.
class _FakeDashboardRepository extends Fake implements DashboardRepository {
  final List<String> confirmedRideIds = [];
  final List<String> collectedVia = [];
  final List<Completer<void>> pending = [];

  @override
  Future<void> confirmCashPayment(String rideId, {String collectedVia = CashCollectedVia.cash}) {
    confirmedRideIds.add(rideId);
    this.collectedVia.add(collectedVia);
    final completer = Completer<void>();
    pending.add(completer);
    return completer.future;
  }
}

class _FakePaymentRepository extends Fake implements DriverPaymentRepository {
  _FakePaymentRepository({this.ride, this.fail = false});

  final RidePaymentInfo? ride;
  final bool fail;
  int fetches = 0;
  int checks = 0;

  @override
  Future<RidePaymentInfo?> fetchRidePayment(String rideId) async {
    fetches++;
    if (fail) throw Exception('offline');
    return ride;
  }

  @override
  Future<DriverPaymentTransaction?> checkPaymentByRideId(String rideId) async {
    checks++;
    return null;
  }
}

Future<void> _pump(
  WidgetTester tester, {
  required RideRequest ride,
  required _FakeDashboardRepository dashboard,
  _FakePaymentRepository? payments,
  UpiPayee? payee,
}) async {
  await tester.binding.setSurfaceSize(const Size(800, 1600));
  addTearDown(() => tester.binding.setSurfaceSize(null));
  await tester.pumpWidget(ProviderScope(
    overrides: [
      dashboardRepositoryProvider.overrideWithValue(dashboard),
      driverPaymentRepositoryProvider.overrideWithValue(payments ?? _FakePaymentRepository()),
      upiPayeeProvider.overrideWith((ref) async => payee),
    ],
    child: MaterialApp(theme: AppTheme.light(), home: TripSummaryScreen(ride: ride)),
  ));
  await tester.pump();
}

const _inr250 = Money(code: 'INR', value: 250);
const _cashRide = RideRequest(rideId: 'r1', amount: _inr250, fareAmount: _inr250, paymentMethod: 'Cash');

void main() {
  testWidgets('cash ride: Collect cash, success only after confirm-cash succeeds', (tester) async {
    final dashboard = _FakeDashboardRepository();
    await _pump(tester, ride: _cashRide, dashboard: dashboard);

    expect(find.text(TripSummaryStrings.collectCashTitle(_inr250.format(decimalDigits: 0))), findsOneWidget);
    expect(find.text(TripSummaryStrings.cashConfirmedTitle), findsNothing);

    await tester.tap(find.text(TripSummaryStrings.confirmCash));
    await tester.pump();

    expect(dashboard.confirmedRideIds, ['r1']);
    // Still in flight: no success yet.
    expect(find.text(TripSummaryStrings.cashConfirmedTitle), findsNothing);

    dashboard.pending.single.complete();
    await tester.pump();

    expect(find.text(TripSummaryStrings.cashConfirmedTitle), findsOneWidget);
    expect(find.text(TripSummaryStrings.cashConfirmedBody(_inr250.format(decimalDigits: 0))), findsOneWidget);
    expect(find.text(TripSummaryStrings.confirmCash), findsNothing);
  });

  testWidgets('cash ride: a failed confirm shows an error and a retry that calls again', (tester) async {
    final dashboard = _FakeDashboardRepository();
    await _pump(tester, ride: _cashRide, dashboard: dashboard);

    await tester.tap(find.text(TripSummaryStrings.confirmCash));
    await tester.pump();
    dashboard.pending.single.completeError(Exception('503'));
    await tester.pump();

    expect(find.text(TripSummaryStrings.confirmCashFailed), findsOneWidget);
    expect(find.text(TripSummaryStrings.cashConfirmedTitle), findsNothing);

    await tester.tap(find.text(TripSummaryStrings.retryConfirmCash));
    await tester.pump();
    expect(dashboard.confirmedRideIds, ['r1', 'r1']);
    dashboard.pending.last.complete();
    await tester.pump();

    expect(find.text(TripSummaryStrings.cashConfirmedTitle), findsOneWidget);
    expect(find.text(TripSummaryStrings.confirmCashFailed), findsNothing);
  });

  testWidgets('missing paymentMethod is re-read from the ride; "Cash" shows the cash card', (tester) async {
    final payments = _FakePaymentRepository(
      ride: const RidePaymentInfo(status: 'PAYMENT_PENDING', paymentMethod: 'Cash', amount: _inr250),
    );
    await _pump(
      tester,
      ride: const RideRequest(rideId: 'r1', amount: _inr250),
      dashboard: _FakeDashboardRepository(),
      payments: payments,
    );
    await tester.pump();

    expect(payments.fetches, 1);
    expect(find.text(TripSummaryStrings.collectCashTitle(_inr250.format(decimalDigits: 0))), findsOneWidget);
    expect(find.text(TripSummaryStrings.confirmCash), findsOneWidget);
  });

  testWidgets('a reopened cash ride that is already CLOSED shows as confirmed', (tester) async {
    final payments = _FakePaymentRepository(
      ride: const RidePaymentInfo(status: 'CLOSED', paymentMethod: 'Cash', paymentStatus: 'COMPLETED'),
    );
    await _pump(tester, ride: const RideRequest(rideId: 'r1', amount: _inr250), dashboard: _FakeDashboardRepository(), payments: payments);
    await tester.pump();

    expect(find.text(TripSummaryStrings.cashConfirmedTitle), findsOneWidget);
  });

  testWidgets('lookup failure offers a retry', (tester) async {
    final payments = _FakePaymentRepository(fail: true);
    await _pump(tester, ride: const RideRequest(rideId: 'r1', amount: _inr250), dashboard: _FakeDashboardRepository(), payments: payments);
    await tester.pump();

    expect(find.text(TripSummaryStrings.paymentLookupFailed), findsOneWidget);
    await tester.tap(find.text(TripSummaryStrings.retry));
    await tester.pump();
    expect(payments.fetches, 2);
  });

  testWidgets('digital ride: no cash card, payment polling instead', (tester) async {
    await _pump(
      tester,
      ride: const RideRequest(rideId: 'r1', amount: _inr250, paymentMethod: 'CARD'),
      dashboard: _FakeDashboardRepository(),
    );

    expect(find.text(TripSummaryStrings.confirmCash), findsNothing);
    expect(find.text('Waiting for customer payment'), findsOneWidget);
    // Leave no periodic timer running past the test.
    await tester.pumpWidget(const SizedBox());
  });

  testWidgets('the waiting charge is listed in the fare breakdown when there is one', (tester) async {
    final dashboard = _FakeDashboardRepository();
    await _pump(tester, ride: _cashRide.copyWith(waitingCharge: const Money(code: 'INR', value: 6)), dashboard: dashboard);

    expect(find.byKey(const ValueKey('summary-waiting-charge')), findsOneWidget);
    expect(find.text(TripSummaryStrings.waitingCharge), findsOneWidget);
    expect(find.text('₹6.00'), findsOneWidget);
  });

  group('UPI QR to the driver\'s own UPI id', () {
    const payee = UpiPayee(upiId: 'ravi@okhdfc', name: 'Ravi Kumar');
    final amount = _inr250.format(decimalDigits: 0);

    testWidgets('a pending cash ride with a UPI ID shows the fare, the QR of the UPI link and both actions',
        (tester) async {
      await _pump(tester, ride: _cashRide, dashboard: _FakeDashboardRepository(), payee: payee);
      await tester.pump();

      expect(find.byKey(const ValueKey(TripSummaryKeys.upiQr)), findsOneWidget);
      final qr = tester.widget<UpiPayQr>(find.byKey(const ValueKey(TripSummaryKeys.upiQr)));
      expect(qr.payload, 'upi://pay?pa=ravi@okhdfc&pn=Ravi%20Kumar&am=250.00&cu=INR&tn=BestRide%20ride%20r1');
      expect(find.text(TripSummaryStrings.upiQrTitle(amount)), findsOneWidget);
      expect(find.text(TripSummaryStrings.upiReceived), findsOneWidget);
      expect(find.text(TripSummaryStrings.cashReceived), findsOneWidget);
      expect(find.text(TripSummaryStrings.confirmCash), findsNothing);
      expect(find.byKey(const ValueKey(TripSummaryKeys.addUpiLink)), findsNothing);
    });

    testWidgets('"Received by UPI" asks first, then confirms with collectedVia UPI', (tester) async {
      final dashboard = _FakeDashboardRepository();
      await _pump(tester, ride: _cashRide, dashboard: dashboard, payee: payee);
      await tester.pump();

      await tester.tap(find.byKey(const ValueKey(TripSummaryKeys.upiReceived)));
      await tester.pumpAndSettle();
      expect(find.text(TripSummaryStrings.upiQuestionBody(amount)), findsOneWidget);
      // "Not yet" sends nothing.
      await tester.tap(find.byKey(const ValueKey(TripSummaryKeys.cashNo)));
      await tester.pumpAndSettle();
      expect(dashboard.confirmedRideIds, isEmpty);

      await tester.tap(find.byKey(const ValueKey(TripSummaryKeys.upiReceived)));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const ValueKey(TripSummaryKeys.cashYes)));
      await tester.pump();
      expect(dashboard.confirmedRideIds, ['r1']);
      expect(dashboard.collectedVia, [CashCollectedVia.upi]);

      dashboard.pending.single.complete();
      await tester.pump();
      expect(find.text(TripSummaryStrings.cashConfirmedTitle), findsOneWidget);
      expect(find.byKey(const ValueKey(TripSummaryKeys.upiQr)), findsNothing);
    });

    testWidgets('"Received in cash" asks the cash question, then confirms with collectedVia CASH', (tester) async {
      final dashboard = _FakeDashboardRepository();
      await _pump(tester, ride: _cashRide, dashboard: dashboard, payee: payee);
      await tester.pump();

      await tester.tap(find.byKey(const ValueKey(TripSummaryKeys.cashReceived)));
      await tester.pumpAndSettle();
      expect(find.text(TripSummaryStrings.cashQuestionBody(amount)), findsOneWidget);
      await tester.tap(find.byKey(const ValueKey(TripSummaryKeys.cashYes)));
      await tester.pump();

      expect(dashboard.collectedVia, [CashCollectedVia.cash]);
      dashboard.pending.single.complete();
      await tester.pump();
      expect(find.text(TripSummaryStrings.cashConfirmedTitle), findsOneWidget);
    });

    testWidgets('a refusal (409 open dispute) keeps the QR card and shows why', (tester) async {
      final dashboard = _FakeDashboardRepository();
      await _pump(tester, ride: _cashRide, dashboard: dashboard, payee: payee);
      await tester.pump();

      await tester.tap(find.byKey(const ValueKey(TripSummaryKeys.upiReceived)));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const ValueKey(TripSummaryKeys.cashYes)));
      await tester.pump();
      dashboard.pending.single.completeError(Exception('503'));
      await tester.pump();

      expect(find.text(TripSummaryStrings.confirmCashFailed), findsOneWidget);
      expect(find.byKey(const ValueKey(TripSummaryKeys.upiQr)), findsOneWidget);
      expect(find.text(TripSummaryStrings.cashConfirmedTitle), findsNothing);
    });

    testWidgets('no UPI ID saved: cash only, with a link to add one', (tester) async {
      final dashboard = _FakeDashboardRepository();
      await _pump(tester, ride: _cashRide, dashboard: dashboard);
      await tester.pump();

      expect(find.byKey(const ValueKey(TripSummaryKeys.upiQr)), findsNothing);
      expect(find.text(TripSummaryStrings.confirmCash), findsOneWidget);
      expect(find.byKey(const ValueKey(TripSummaryKeys.addUpiLink)), findsOneWidget);

      await tester.tap(find.text(TripSummaryStrings.confirmCash));
      await tester.pump();
      expect(dashboard.collectedVia, [CashCollectedVia.cash]);
    });

    testWidgets('a card ride never shows the QR even with a UPI ID', (tester) async {
      await _pump(tester,
          ride: const RideRequest(rideId: 'r1', amount: _inr250, paymentMethod: 'CARD'),
          dashboard: _FakeDashboardRepository(),
          payee: payee);
      await tester.pump();

      expect(find.byKey(const ValueKey(TripSummaryKeys.upiQr)), findsNothing);
      await tester.pumpWidget(const SizedBox());
    });

    testWidgets('a UPI ride is paid to the driver too: the QR and both actions show', (tester) async {
      final dashboard = _FakeDashboardRepository();
      await _pump(tester,
          ride: const RideRequest(rideId: 'r1', amount: _inr250, fareAmount: _inr250, paymentMethod: 'UPI'),
          dashboard: dashboard,
          payee: payee);
      await tester.pump();

      expect(find.byKey(const ValueKey(TripSummaryKeys.upiQr)), findsOneWidget);
      expect(find.text(TripSummaryStrings.upiReceived), findsOneWidget);
      expect(find.text(TripSummaryStrings.cashReceived), findsOneWidget);

      await tester.tap(find.byKey(const ValueKey(TripSummaryKeys.upiReceived)));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const ValueKey(TripSummaryKeys.cashYes)));
      await tester.pump();
      expect(dashboard.collectedVia, [CashCollectedVia.upi]);
      dashboard.pending.single.complete();
      await tester.pump();
      expect(find.text(TripSummaryStrings.cashConfirmedTitle), findsOneWidget);
    });

    testWidgets('a UPI ride without a UPI ID offers cash and the link to add one', (tester) async {
      await _pump(tester,
          ride: const RideRequest(rideId: 'r1', amount: _inr250, fareAmount: _inr250, paymentMethod: 'upi'),
          dashboard: _FakeDashboardRepository());
      await tester.pump();

      expect(find.byKey(const ValueKey(TripSummaryKeys.upiQr)), findsNothing);
      expect(find.text(TripSummaryStrings.confirmCash), findsOneWidget);
      expect(find.byKey(const ValueKey(TripSummaryKeys.addUpiLink)), findsOneWidget);
    });

    testWidgets('Back to Home on a UPI ride asks whether the UPI payment came and confirms it as UPI', (tester) async {
      final dashboard = _FakeDashboardRepository();
      await _pump(tester,
          ride: const RideRequest(rideId: 'r1', amount: _inr250, fareAmount: _inr250, paymentMethod: 'UPI'),
          dashboard: dashboard,
          payee: payee);
      await tester.pump();

      await tester.ensureVisible(find.byKey(const ValueKey(TripSummaryKeys.backHome)));
      await tester.tap(find.byKey(const ValueKey(TripSummaryKeys.backHome)));
      await tester.pumpAndSettle();
      expect(find.text(TripSummaryStrings.upiQuestionBody(amount)), findsOneWidget);
      await tester.tap(find.byKey(const ValueKey(TripSummaryKeys.cashYes)));
      await tester.pump();
      expect(dashboard.collectedVia, [CashCollectedVia.upi]);
    });

    testWidgets('a cash ride already paid shows no QR', (tester) async {
      final payments = _FakePaymentRepository(
        ride: const RidePaymentInfo(status: 'CLOSED', paymentMethod: 'Cash', paymentStatus: 'COMPLETED'),
      );
      await _pump(tester,
          ride: const RideRequest(rideId: 'r1', amount: _inr250),
          dashboard: _FakeDashboardRepository(),
          payments: payments,
          payee: payee);
      await tester.pump();

      expect(find.byKey(const ValueKey(TripSummaryKeys.upiQr)), findsNothing);
      expect(find.text(TripSummaryStrings.cashConfirmedTitle), findsOneWidget);
    });

    testWidgets('Back to Home still asks the cash question and confirms as CASH', (tester) async {
      final dashboard = _FakeDashboardRepository();
      await _pump(tester, ride: _cashRide, dashboard: dashboard, payee: payee);
      await tester.pump();

      await tester.ensureVisible(find.byKey(const ValueKey(TripSummaryKeys.backHome)));
      await tester.tap(find.byKey(const ValueKey(TripSummaryKeys.backHome)));
      await tester.pumpAndSettle();
      expect(find.text(TripSummaryStrings.cashQuestionBody(amount)), findsOneWidget);
      await tester.tap(find.byKey(const ValueKey(TripSummaryKeys.cashYes)));
      await tester.pump();
      expect(dashboard.collectedVia, [CashCollectedVia.cash]);
    });
  });

  testWidgets('no waiting charge row without a charge', (tester) async {
    final dashboard = _FakeDashboardRepository();
    await _pump(tester, ride: _cashRide.copyWith(waitingCharge: const Money(code: 'INR', value: 0)), dashboard: dashboard);

    expect(find.byKey(const ValueKey('summary-waiting-charge')), findsNothing);
  });
}
