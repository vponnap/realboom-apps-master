import 'package:flutter/widgets.dart' show Locale;
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/money/money.dart';
import 'package:pasupu_kunkuma_matrimony/core/network/paged_result.dart';
import 'package:pasupu_kunkuma_matrimony/features/monetization/data/monetization_repository.dart';
import 'package:pasupu_kunkuma_matrimony/features/monetization/domain/monetization.dart';
import 'package:pasupu_kunkuma_matrimony/features/payments/data/payments_repository.dart';
import 'package:pasupu_kunkuma_matrimony/features/payments/domain/payment_transaction.dart';
import 'package:pasupu_kunkuma_matrimony/features/payments/providers/payments_providers.dart';
import 'package:pasupu_kunkuma_matrimony/l10n/generated/app_localizations.dart';

final AppLocalizations _en = lookupAppLocalizations(const Locale('en'));

/// Only the subscription confirm matters here (credit packs are discontinued,
/// so their confirm must never be called); `noSuchMethod` covers the rest of
/// the repository, so any other call fails the test.
class _FakeMonetizationRepository implements MonetizationRepository {
  _FakeMonetizationRepository({this.onConfirm});

  final Object? Function(String kind)? onConfirm;
  int subscriptionConfirms = 0;

  @override
  Future<Subscription> confirmSubscriptionPurchase(String transactionId) async {
    subscriptionConfirms++;
    final thrown = onConfirm?.call('subscription');
    if (thrown != null) throw thrown;
    return Subscription(
      id: 'sub-1',
      planId: 'plan-1',
      planName: 'Premium Monthly',
      startedAt: DateTime.utc(2026, 9, 2),
      expiresAt: DateTime.utc(2026, 10, 2),
      status: SubscriptionStatus.active,
    );
  }

  @override
  dynamic noSuchMethod(Invocation invocation) =>
      throw UnimplementedError('${invocation.memberName} not stubbed');
}

class _FakePaymentsRepository implements PaymentsRepository {
  _FakePaymentsRepository(this.transaction);

  final PaymentTransaction transaction;
  int reads = 0;

  @override
  Future<PaymentTransaction> getPayment(String transactionId) async {
    reads++;
    return transaction;
  }

  @override
  Future<PagedResult<PaymentTransaction>> getMyPayments({
    int page = 0,
    int size = 20,
  }) async => PagedResult(
    items: [transaction],
    page: page,
    size: size,
    totalElements: 1,
    totalPages: 1,
    last: true,
    first: true,
  );
}

PaymentTransaction _transaction({
  required PaymentStatus status,
  PaymentTransactionType type = PaymentTransactionType.subscription,
}) => PaymentTransaction(
  id: 'txn-1',
  type: type,
  referenceId: 'plan-1',
  productName: 'Premium Monthly',
  amount: const Money('INR', 499),
  status: status,
  gatewayType: PaymentGatewayType.razorpay,
  gatewayReference: 'order_ABC123',
  createdAt: DateTime.utc(2026, 9, 2, 10),
  updatedAt: DateTime.utc(2026, 9, 2, 10, 1),
);

ProviderContainer _container({
  required PaymentTransaction transaction,
  _FakeMonetizationRepository? monetization,
}) {
  final container = ProviderContainer(
    overrides: [
      paymentsRepositoryProvider.overrideWithValue(
        _FakePaymentsRepository(transaction),
      ),
      monetizationRepositoryProvider.overrideWithValue(
        monetization ?? _FakeMonetizationRepository(),
      ),
    ],
  );
  addTearDown(container.dispose);
  return container;
}

void main() {
  group('PaymentTransaction.fromJson', () {
    test('parses a receipt', () {
      final transaction = PaymentTransaction.fromJson({
        'id': 'txn-1',
        'type': 'SUBSCRIPTION',
        'referenceId': 'plan-1',
        'productName': 'Premium Monthly',
        'amount': {'code': 'INR', 'value': 499.0},
        'status': 'SUCCEEDED',
        'gatewayType': 'RAZORPAY',
        'gatewayReference': 'order_ABC123',
        'createdAt': '2026-09-02T10:00:00Z',
        'updatedAt': '2026-09-02T10:01:00Z',
      });

      expect(transaction.status, PaymentStatus.succeeded);
      expect(transaction.type, PaymentTransactionType.subscription);
      expect(transaction.gatewayType, PaymentGatewayType.razorpay);
      expect(transaction.displayName(_en), 'Premium Monthly');
      expect(transaction.amount, const Money('INR', 499));
      expect(transaction.currency, 'INR');
    });

    /// The charge happened even if the plan is gone — see PaymentInvoiceService.
    test('a receipt for a deleted product falls back to its type', () {
      final transaction = PaymentTransaction.fromJson({
        'id': 'txn-1',
        'type': 'CREDIT_PACK',
        'referenceId': 'pack-gone',
        'productName': null,
        'amount': 9,
        'currency': 'INR',
        'status': 'SUCCEEDED',
        'gatewayType': 'RAZORPAY',
        'createdAt': '2026-09-02T10:00:00Z',
        'updatedAt': '2026-09-02T10:00:00Z',
      });

      expect(transaction.displayName(_en), 'Credit pack');
      expect(transaction.gatewayReference, isNull);
      expect(
        transaction.amount,
        const Money('INR', 9),
        reason: 'legacy number + currency still read',
      );
    });

    test('an unknown status is treated as still in flight, never as paid', () {
      final transaction = PaymentTransaction.fromJson({
        'id': 'txn-1',
        'type': 'CREDIT_PACK',
        'referenceId': 'pack-1',
        'amount': 9,
        'currency': 'INR',
        'status': 'SOMETHING_NEW',
        'gatewayType': 'RAZORPAY',
        'createdAt': '2026-09-02T10:00:00Z',
        'updatedAt': '2026-09-02T10:00:00Z',
      });

      expect(transaction.status, PaymentStatus.unknown);
      expect(transaction.status.isPaid, isFalse);
      expect(transaction.status.isInFlight, isTrue);
      expect(transaction.status.isUnsuccessful, isFalse);
    });
  });

  group('PaymentOutcomeController', () {
    /// Credit packs are discontinued (confirm answers 410); an old paid pack
    /// receipt must still read as paid, without calling the confirm endpoint.
    test(
      'a paid legacy credit-pack receipt is paid with nothing to fulfil',
      () async {
        final monetization = _FakeMonetizationRepository();
        final container = _container(
          transaction: _transaction(
            status: PaymentStatus.succeeded,
            type: PaymentTransactionType.creditPack,
          ),
          monetization: monetization,
        );

        final outcome = await container.read(
          paymentOutcomeControllerProvider('txn-1').future,
        );

        expect(monetization.subscriptionConfirms, 0);
        expect(outcome.isPaid, isTrue);
        expect(outcome.grantSummary, isNull);
        expect(outcome.fulfilmentError, isNull);
      },
    );

    test('a paid subscription reports when it runs until', () async {
      final monetization = _FakeMonetizationRepository();
      final container = _container(
        transaction: _transaction(
          status: PaymentStatus.succeeded,
          type: PaymentTransactionType.subscription,
        ),
        monetization: monetization,
      );

      final outcome = await container.read(
        paymentOutcomeControllerProvider('txn-1').future,
      );

      expect(monetization.subscriptionConfirms, 1);
      final summary = formatGrantSummary(outcome.grantSummary, _en);
      expect(summary, contains('Premium Monthly'));
      expect(summary, contains('2 Oct 2026'));
    });

    /// The client must never decide a payment happened — only the server's
    /// status may trigger fulfilment.
    test('an unpaid transaction is never fulfilled', () async {
      for (final status in [
        PaymentStatus.pending,
        PaymentStatus.failed,
        PaymentStatus.cancelled,
        PaymentStatus.expired,
        PaymentStatus.unknown,
      ]) {
        final monetization = _FakeMonetizationRepository();
        final container = _container(
          transaction: _transaction(status: status),
          monetization: monetization,
        );

        final outcome = await container.read(
          paymentOutcomeControllerProvider('txn-1').future,
        );

        expect(monetization.subscriptionConfirms, 0, reason: '$status');
        expect(outcome.isFulfilled, isFalse, reason: '$status');
      }
    });

    /// Charged but not activated is the one outcome that must never be
    /// silently swallowed.
    test(
      'a paid purchase whose fulfilment fails still reports as paid',
      () async {
        final monetization = _FakeMonetizationRepository(
          onConfirm: (_) => StateError('gateway said no'),
        );
        final container = _container(
          transaction: _transaction(status: PaymentStatus.succeeded),
          monetization: monetization,
        );

        final outcome = await container.read(
          paymentOutcomeControllerProvider('txn-1').future,
        );

        expect(outcome.isPaid, isTrue);
        expect(outcome.isFulfilled, isFalse);
        expect(outcome.fulfilmentError, isA<StateError>());
      },
    );

    /// Reopening the receipt is the documented repair path for a confirm that
    /// never landed, so a recheck has to re-run fulfilment.
    test('recheck re-runs fulfilment against the server', () async {
      final monetization = _FakeMonetizationRepository();
      final container = _container(
        transaction: _transaction(status: PaymentStatus.succeeded),
        monetization: monetization,
      );

      await container.read(paymentOutcomeControllerProvider('txn-1').future);
      await container
          .read(paymentOutcomeControllerProvider('txn-1').notifier)
          .recheck();

      expect(monetization.subscriptionConfirms, 2);
    });
  });
}
