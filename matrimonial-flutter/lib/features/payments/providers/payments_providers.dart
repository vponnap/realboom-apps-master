import 'package:riverpod_annotation/riverpod_annotation.dart';

import '../../../l10n/generated/app_localizations.dart';
import '../../monetization/data/monetization_repository.dart';
import '../../monetization/providers/monetization_providers.dart';
import '../data/payments_repository.dart';
import '../domain/payment_transaction.dart';
import '../../../core/timezone/app_date_time.dart';

part 'payments_providers.g.dart';

/// What a purchase unlocked, in raw (locale-independent) form — rendered into
/// a sentence by the UI layer (which has an [AppLocalizations]), not here:
/// this notifier has no BuildContext to localize with.
sealed class PaymentGrant {
  const PaymentGrant();
}

class SubscriptionGrant extends PaymentGrant {
  const SubscriptionGrant({required this.planName, required this.expiresAt});
  final String planName;
  final DateTime expiresAt;
}

/// Renders a [PaymentGrant] into the sentence shown on the result screen and
/// the invoice PDF — kept in one place so both always agree.
String? formatGrantSummary(PaymentGrant? grant, AppLocalizations l10n) =>
    switch (grant) {
      null => null,
      SubscriptionGrant(:final planName, :final expiresAt) =>
        l10n.paymentGrantSubscription(planName, _formatGrantDate(expiresAt)),
    };

String _formatGrantDate(DateTime value) {
  final date = displayDateTime(value) ?? value;
  const months = [
    'Jan',
    'Feb',
    'Mar',
    'Apr',
    'May',
    'Jun',
    'Jul',
    'Aug',
    'Sep',
    'Oct',
    'Nov',
    'Dec',
  ];
  return '${date.day} ${months[date.month - 1]} ${date.year}';
}

/// A settled view of one purchase: the receipt, plus — when it was paid for —
/// what the payment actually unlocked.
class PaymentOutcome {
  const PaymentOutcome({
    required this.transaction,
    this.grantSummary,
    this.fulfilmentError,
  });

  final PaymentTransaction transaction;

  /// What the customer got. Null while unpaid, when fulfilment itself
  /// failed, or for a legacy credit-pack receipt (nothing left to fulfil).
  final PaymentGrant? grantSummary;

  /// Set only for the narrow, important case of a payment the gateway
  /// confirms but that this app could not turn into an entitlement — the
  /// customer has been charged, so this must be surfaced, never swallowed.
  final Object? fulfilmentError;

  bool get isPaid => transaction.status.isPaid;
  bool get isFulfilled => grantSummary != null;
}

/// Drives one transaction's lifecycle to its end state.
///
/// Deliberately keyed only by transaction id, so the outcome screen is
/// reachable from a cold start: everything it needs is re-derivable from the
/// server. That's what makes an interrupted checkout — app backgrounded, the
/// gateway tab closed mid-confirm — recoverable instead of lost.
///
/// Order matters. The receipt is read first (which re-asks the gateway
/// server-side), and only a transaction the *server* calls paid is fulfilled;
/// the client never decides that a payment happened. Fulfilment is safe to
/// repeat because both confirm endpoints are idempotent, which is also why
/// simply reopening this screen repairs a purchase whose confirm never landed.
@riverpod
class PaymentOutcomeController extends _$PaymentOutcomeController {
  @override
  Future<PaymentOutcome> build(String transactionId) => _resolve();

  Future<PaymentOutcome> _resolve() async {
    final transaction = await ref
        .read(paymentsRepositoryProvider)
        .getPayment(transactionId);

    if (!transaction.status.isPaid) {
      return PaymentOutcome(transaction: transaction);
    }

    try {
      return PaymentOutcome(
        transaction: transaction,
        grantSummary: await _fulfil(transaction),
      );
    } catch (error) {
      return PaymentOutcome(transaction: transaction, fulfilmentError: error);
    }
  }

  Future<PaymentGrant?> _fulfil(PaymentTransaction transaction) async {
    final repository = ref.read(monetizationRepositoryProvider);

    switch (transaction.type) {
      case PaymentTransactionType.subscription:
        final subscription = await repository.confirmSubscriptionPurchase(
          transaction.id,
        );
        ref.invalidate(mySubscriptionProvider);
        return SubscriptionGrant(
          planName: subscription.planName,
          expiresAt: subscription.expiresAt,
        );

      case PaymentTransactionType.creditPack:
        // Credit packs are discontinued (confirm now answers 410) and every
        // credit lives in the shared RealBoom wallet. An old pack receipt is
        // shown as paid, with nothing left to fulfil.
        return null;

      case PaymentTransactionType.unknown:
        // A purchase kind this build has no fulfilment path for. The payment
        // is real, so say nothing about entitlements rather than guessing.
        throw StateError('Unsupported purchase type');
    }
  }

  /// For a payment still in flight — re-asks the server rather than polling on
  /// a timer, since the customer knows better than we do when they're done.
  Future<void> recheck() async {
    state = const AsyncLoading();
    state = await AsyncValue.guard(_resolve);
  }
}

/// The customer's receipts, newest first. Paged on demand — unlike the outcome
/// controller, this never triggers a gateway status check per row.
@riverpod
class PaymentHistoryController extends _$PaymentHistoryController {
  static const _pageSize = 20;

  int _page = 0;
  bool _last = true;

  @override
  Future<List<PaymentTransaction>> build() async {
    _page = 0;
    final result = await ref
        .read(paymentsRepositoryProvider)
        .getMyPayments(page: 0, size: _pageSize);
    _last = result.last;
    return result.items;
  }

  bool get canLoadMore => !_last;

  Future<void> loadMore() async {
    if (_last || state.isLoading) return;
    final current = state.value ?? const <PaymentTransaction>[];
    final result = await ref
        .read(paymentsRepositoryProvider)
        .getMyPayments(page: _page + 1, size: _pageSize);
    _page += 1;
    _last = result.last;
    state = AsyncData([...current, ...result.items]);
  }
}
