import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/payment/checkout_service.dart';
import 'package:pasupu_kunkuma_matrimony/features/monetization/domain/monetization.dart';

/// Pumps a throwaway app and hands back a context plus the container the
/// service is read from, so [CheckoutService.run] can be driven directly.
Future<(BuildContext, ProviderContainer)> _harness(WidgetTester tester) async {
  late BuildContext capturedContext;
  await tester.pumpWidget(
    ProviderScope(
      child: MaterialApp(
        home: Builder(
          builder: (context) {
            capturedContext = context;
            return const SizedBox.shrink();
          },
        ),
      ),
    ),
  );
  return (capturedContext, ProviderScope.containerOf(capturedContext));
}

PurchaseCheckout _checkout({
  required CheckoutCompletionMode mode,
  PaymentGatewayType gateway = PaymentGatewayType.devLogging,
  String? redirectUrl,
  Map<String, String>? formFields,
  Map<String, String>? clientParams,
}) => PurchaseCheckout(
  transactionId: 'txn-1',
  completionMode: mode,
  gatewayType: gateway,
  redirectUrl: redirectUrl,
  formFields: formFields,
  clientParams: clientParams,
);

void main() {
  group('PurchaseCheckout.fromJson', () {
    test('reads the client-SDK params and gateway type a widget needs', () {
      final checkout = PurchaseCheckout.fromJson({
        'transactionId': 'txn-1',
        'completionMode': 'CLIENT_SDK',
        'gatewayType': 'RAZORPAY',
        'redirectUrl': null,
        'formFields': null,
        'clientParams': {
          'keyId': 'rzp_test_key',
          'orderId': 'order_ABC123',
          'amountInSubunits': '49900',
          'currency': 'INR',
        },
      });

      expect(checkout.completionMode, CheckoutCompletionMode.clientSdk);
      expect(checkout.gatewayType, PaymentGatewayType.razorpay);
      expect(checkout.clientParams?['orderId'], 'order_ABC123');
    });

    test('an unrecognised gateway or mode degrades instead of throwing', () {
      final checkout = PurchaseCheckout.fromJson({
        'transactionId': 'txn-1',
        'completionMode': 'SOMETHING_NEW',
        'gatewayType': 'SOME_GATEWAY',
      });

      expect(checkout.completionMode, CheckoutCompletionMode.unknown);
      expect(checkout.gatewayType, PaymentGatewayType.unknown);
      expect(checkout.clientParams, isNull);
    });
  });

  group('CheckoutService.run', () {
    testWidgets(
      'AUTO_CONFIRM has no payment step, so it confirms straight away',
      (tester) async {
        final (context, container) = await _harness(tester);

        final result = await container
            .read(checkoutServiceProvider)
            .run(
              context,
              checkout: _checkout(mode: CheckoutCompletionMode.autoConfirm),
              description: 'Premium Monthly',
            );

        expect(result.shouldConfirm, isTrue);
      },
    );

    /// The regression this whole flow exists to prevent: a real gateway's
    /// checkout must never be treated as already paid.
    testWidgets('a CLIENT_SDK checkout missing its params never confirms', (
      tester,
    ) async {
      final (context, container) = await _harness(tester);

      final result = await container
          .read(checkoutServiceProvider)
          .run(
            context,
            checkout: _checkout(
              mode: CheckoutCompletionMode.clientSdk,
              gateway: PaymentGatewayType.razorpay,
              clientParams: const {'keyId': '', 'orderId': ''},
            ),
            description: 'Premium Monthly',
          );

      expect(result.shouldConfirm, isFalse);
      expect(result.outcome, CheckoutOutcome.failed);
      expect(result.message, isNotNull);
    });

    testWidgets(
      'a CLIENT_SDK gateway this build has no SDK for never confirms',
      (tester) async {
        final (context, container) = await _harness(tester);

        final result = await container
            .read(checkoutServiceProvider)
            .run(
              context,
              checkout: _checkout(
                mode: CheckoutCompletionMode.clientSdk,
                gateway: PaymentGatewayType.unknown,
                clientParams: const {'keyId': 'k', 'orderId': 'o'},
              ),
              description: 'Premium Monthly',
            );

        expect(result.outcome, CheckoutOutcome.unsupported);
        expect(result.shouldConfirm, isFalse);
      },
    );

    testWidgets('a completion mode this build does not know never confirms', (
      tester,
    ) async {
      final (context, container) = await _harness(tester);

      final result = await container
          .read(checkoutServiceProvider)
          .run(
            context,
            checkout: _checkout(mode: CheckoutCompletionMode.unknown),
            description: 'Premium Monthly',
          );

      expect(result.outcome, CheckoutOutcome.unsupported);
      expect(result.shouldConfirm, isFalse);
    });

    testWidgets('a REDIRECT with no url to open never confirms', (
      tester,
    ) async {
      final (context, container) = await _harness(tester);

      final result = await container
          .read(checkoutServiceProvider)
          .run(
            context,
            checkout: _checkout(
              mode: CheckoutCompletionMode.redirect,
              gateway: PaymentGatewayType.toucan,
            ),
            description: 'Premium Monthly',
          );

      expect(result.outcome, CheckoutOutcome.failed);
      expect(result.shouldConfirm, isFalse);
    });

    testWidgets('a FORM_POST with no fields to submit never confirms', (
      tester,
    ) async {
      final (context, container) = await _harness(tester);

      final result = await container
          .read(checkoutServiceProvider)
          .run(
            context,
            checkout: _checkout(
              mode: CheckoutCompletionMode.formPost,
              gateway: PaymentGatewayType.payu,
              redirectUrl: 'https://pay.example/checkout',
            ),
            description: 'Premium Monthly',
          );

      expect(result.outcome, CheckoutOutcome.failed);
      expect(result.shouldConfirm, isFalse);
    });
  });
}
