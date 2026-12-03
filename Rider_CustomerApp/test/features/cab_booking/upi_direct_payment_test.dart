import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:qr_flutter/qr_flutter.dart';
import 'package:rider_customerapp/core/constants/app_constants.dart';
import 'package:rider_customerapp/core/theme/app_theme.dart';
import 'package:rider_customerapp/features/cab_booking/cab_booking_constants.dart';
import 'package:rider_customerapp/features/cab_booking/domain/booking_details.dart';
import 'package:rider_customerapp/features/cab_booking/domain/upi_pay_link.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/widgets/cash_payment_card.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/widgets/upi_direct_payment_card.dart';

Widget _host(Widget child) => MaterialApp(
      theme: ThemeData(extensions: [AppTheme.paletteFor(AppThemeStyle.railConnect, Brightness.light)]),
      home: Scaffold(body: SingleChildScrollView(child: child)),
    );

void main() {
  group('PaymentMethods', () {
    test('cash and UPI are paid to the driver directly; card and wallet are not', () {
      for (final method in ['Cash', 'CASH', 'UPI', 'upi']) {
        expect(PaymentMethods.isDirectCollection(method), isTrue, reason: method);
      }
      for (final method in ['Card', 'Wallet', null, '']) {
        expect(PaymentMethods.isDirectCollection(method), isFalse, reason: '$method');
      }
      expect(PaymentMethods.isUpi('Upi'), isTrue);
      expect(PaymentMethods.isUpi('Cash'), isFalse);
    });
  });

  group('the UPI link', () {
    test('pays the UPI id the fare with the payee and the ride in the note', () {
      expect(
        buildUpiPayUri(upiId: ' Ravi@OKHDFC ', payeeName: 'Ravi Kumar', amount: 250, rideId: 'abcdef123456'),
        'upi://pay?pa=ravi@okhdfc&pn=Ravi%20Kumar&am=250.00&cu=INR&tn=BestRide%20ride%20abcdef12',
      );
      expect(buildUpiPayUri(upiId: 'a@b', payeeName: 'X', amount: 99.5, rideId: 'r1'),
          'upi://pay?pa=a@b&pn=X&am=99.50&cu=INR&tn=BestRide%20ride%20r1');
    });
  });

  group('BookingDetails', () {
    test("reads the driver's UPI id from the driver summary, null when absent", () {
      final withUpi = BookingDetails.fromJson({
        'id': 'r1',
        'status': 'PAYMENT_PENDING',
        'driverSummary': {'name': 'Ravi', 'upiId': 'ravi@okhdfc'},
      });
      expect(withUpi.driverUpiId, 'ravi@okhdfc');
      expect(withUpi.driverName, 'Ravi');
      expect(BookingDetails.fromJson({'id': 'r1', 'status': 'CLOSED', 'driverSummary': {'name': 'Ravi'}}).driverUpiId,
          isNull);
      expect(BookingDetails.fromJson({'id': 'r1', 'status': 'CLOSED'}).driverUpiId, isNull);
    });
  });

  group('UpiDirectPaymentCard', () {
    testWidgets('shows the amount, the QR of the link and a Pay by UPI button that opens it', (tester) async {
      Uri? opened;
      await tester.pumpWidget(_host(UpiDirectPaymentCard(
        amount: 250,
        upiId: 'ravi@okhdfc',
        rideId: 'r1',
        driverName: 'Ravi',
        onPay: (link) => opened = link,
      )));

      expect(find.text(UpiDirectPaymentStrings.title('₹250', 'Ravi')), findsOneWidget);
      expect(find.text(UpiDirectPaymentStrings.paysTo('ravi@okhdfc')), findsOneWidget);
      expect(find.byType(QrImageView), findsOneWidget);
      expect(find.byKey(const ValueKey(UpiPayConstants.qrKey)), findsOneWidget);

      await tester.tap(find.byKey(const ValueKey(UpiPayConstants.payButtonKey)));
      expect(opened.toString(), 'upi://pay?pa=ravi@okhdfc&pn=Ravi&am=250.00&cu=INR&tn=BestRide%20ride%20r1');
      expect(opened!.scheme, 'upi');
    });

    testWidgets('without a driver name it names "your driver"', (tester) async {
      await tester.pumpWidget(_host(UpiDirectPaymentCard(amount: 80, upiId: 'a@bank', rideId: 'r2', onPay: (_) {})));

      expect(find.text(UpiDirectPaymentStrings.title('₹80', UpiDirectPaymentStrings.driverFallback)), findsOneWidget);
    });
  });

  group('CashPaymentCard of a UPI ride', () {
    testWidgets('says the fare was paid to the driver, not in cash', (tester) async {
      await tester.pumpWidget(_host(const CashPaymentCard(amount: 250, paid: true, upi: true)));

      expect(find.text(UpiDirectPaymentStrings.paidTitle), findsOneWidget);
      expect(find.text(CashPaymentStrings.paidInCashTitle), findsNothing);
    });
  });
}
