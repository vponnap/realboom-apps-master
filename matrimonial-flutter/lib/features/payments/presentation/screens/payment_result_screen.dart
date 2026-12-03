import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import '../../../../core/timezone/app_date_time.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/router/route_names.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/util/error_message.dart';
import '../../../../core/widgets/empty_state.dart';
import '../../../../core/widgets/gradient_app_bar.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../../monetization/domain/monetization.dart';
import '../../domain/payment_transaction.dart';
import '../../providers/payments_providers.dart';
import '../../services/invoice_pdf_service.dart';

/// Where every purchase ends up, whichever gateway ran it and however it went.
///
/// Reachable by transaction id alone, so it doubles as the recovery path: a
/// checkout interrupted before its confirm landed is repaired simply by
/// opening this screen again (see [PaymentOutcomeController]).
class PaymentResultScreen extends ConsumerWidget {
  const PaymentResultScreen({super.key, required this.transactionId});

  final String transactionId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final outcomeAsync = ref.watch(
      paymentOutcomeControllerProvider(transactionId),
    );

    return Scaffold(
      backgroundColor: palette.background,
      appBar: GradientAppBar(title: l10n.paymentResultTitle, showBackButton: true),
      body: outcomeAsync.when(
        loading: () => const _ConfirmingState(),
        error: (error, _) => AppErrorState(
          message: friendlyErrorMessage(error),
          onRetry: () => ref
              .read(paymentOutcomeControllerProvider(transactionId).notifier)
              .recheck(),
        ),
        data: (outcome) => _OutcomeView(outcome: outcome),
      ),
    );
  }
}

/// Confirming can take a beat — the server re-asks the gateway — so this says
/// what is happening rather than showing a bare spinner over a paid purchase.
class _ConfirmingState extends StatelessWidget {
  const _ConfirmingState();

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    return Center(
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          const CircularProgressIndicator(),
          const SizedBox(height: 20),
          Text(
            l10n.paymentConfirming,
            style: Theme.of(context).textTheme.titleMedium
                ?.copyWith(fontWeight: FontWeight.w700),
          ),
          const SizedBox(height: 6),
          Text(
            l10n.paymentDontCloseApp,
            style: TextStyle(color: palette.textSecondary),
          ),
        ],
      ),
    );
  }
}

class _OutcomeView extends ConsumerWidget {
  const _OutcomeView({required this.outcome});

  final PaymentOutcome outcome;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final transaction = outcome.transaction;
    final status = transaction.status;

    final (IconData icon, Color tone, String title, String message) = switch ((
      status,
      outcome.fulfilmentError,
    )) {
      // Paid, but this app couldn't turn it into an entitlement. The customer
      // has been charged, so this reads as a support case, never as a failure
      // they should pay for again.
      (PaymentStatus.succeeded, final Object error?) => (
        PhosphorIconsFill.warningCircle,
        context.palette.error,
        l10n.paymentReceivedTitle,
        l10n.paymentReceivedMessage(friendlyErrorMessage(error)),
      ),
      (PaymentStatus.succeeded, _) => (
        PhosphorIconsFill.checkCircle,
        const Color(0xFF0A7A42),
        l10n.paymentSuccessfulTitle,
        formatGrantSummary(outcome.grantSummary, l10n) ??
            l10n.paymentPurchaseActive,
      ),
      (PaymentStatus.failed, _) => (
        PhosphorIconsFill.xCircle,
        context.palette.error,
        l10n.paymentFailedTitle,
        l10n.paymentFailedMessage,
      ),
      (PaymentStatus.cancelled, _) => (
        PhosphorIconsFill.xCircle,
        context.palette.textSecondary,
        l10n.paymentCancelledTitle,
        l10n.paymentCancelledMessage,
      ),
      (PaymentStatus.expired, _) => (
        PhosphorIconsFill.clockCounterClockwise,
        context.palette.textSecondary,
        l10n.paymentExpiredTitle,
        l10n.paymentExpiredMessage,
      ),
      _ => (
        PhosphorIconsFill.clock,
        context.palette.pasupu,
        l10n.paymentPendingTitle,
        l10n.paymentPendingMessage,
      ),
    };

    return ListView(
      padding: const EdgeInsets.fromLTRB(20, 24, 20, 32),
      children: [
        _StatusHeader(icon: icon, tone: tone, title: title, message: message),
        const SizedBox(height: 24),
        _InvoiceCard(transaction: transaction),
        const SizedBox(height: 24),
        ..._actions(context, ref),
      ],
    );
  }

  List<Widget> _actions(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final transaction = outcome.transaction;
    final controller = ref.read(
      paymentOutcomeControllerProvider(transaction.id).notifier,
    );

    return [
      if (transaction.status.isInFlight)
        FilledButton.icon(
          onPressed: controller.recheck,
          icon: const Icon(PhosphorIconsBold.arrowsClockwise, size: 18),
          label: Text(l10n.paymentCheckAgain),
        ),

      // Paid-but-unfulfilled gets the same retry affordance, because rerunning
      // the (idempotent) confirm is exactly what fixes it.
      if (outcome.isPaid && outcome.fulfilmentError != null)
        FilledButton.icon(
          onPressed: controller.recheck,
          icon: const Icon(PhosphorIconsBold.arrowsClockwise, size: 18),
          label: Text(l10n.paymentTryActivatingAgain),
        ),

      // Only subscriptions can be bought again; credit packs are discontinued
      // (credits come from the shared RealBoom wallet).
      if (transaction.status.isUnsuccessful &&
          transaction.type == PaymentTransactionType.subscription)
        FilledButton.icon(
          // The store is usually the screen underneath, so step back to it;
          // only a cold-start deep link needs to navigate there outright.
          onPressed: () {
            if (context.canPop()) {
              context.pop();
              return;
            }
            context.go(RouteNames.subscription);
          },
          icon: const Icon(PhosphorIconsBold.arrowCounterClockwise, size: 18),
          label: Text(l10n.paymentTryAgain),
        ),

      const SizedBox(height: 10),
      OutlinedButton.icon(
        onPressed: () => InvoicePdfService(l10n).shareInvoice(
          transaction,
          grant: outcome.grantSummary,
        ),
        icon: const Icon(PhosphorIconsBold.downloadSimple, size: 18),
        label: Text(l10n.paymentDownloadInvoice),
      ),
      const SizedBox(height: 10),
      TextButton(
        // push, not go — going would flatten the stack and leave the history
        // screen's back arrow with nothing to return to.
        onPressed: () => context.push('/payments'),
        child: Text(l10n.paymentViewAllPayments),
      ),
    ];
  }
}

class _StatusHeader extends StatelessWidget {
  const _StatusHeader({
    required this.icon,
    required this.tone,
    required this.title,
    required this.message,
  });

  final IconData icon;
  final Color tone;
  final String title;
  final String message;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Column(
      children: [
        Container(
          width: 84,
          height: 84,
          decoration: BoxDecoration(
            color: tone.withValues(alpha: 0.12),
            shape: BoxShape.circle,
          ),
          child: Icon(icon, size: 44, color: tone),
        ),
        const SizedBox(height: 18),
        Text(
          title,
          textAlign: TextAlign.center,
          style: Theme.of(context).textTheme.headlineSmall
              ?.copyWith(fontWeight: FontWeight.w800),
        ),
        const SizedBox(height: 10),
        Text(
          message,
          textAlign: TextAlign.center,
          style: TextStyle(color: palette.textSecondary, height: 1.45),
        ),
      ],
    );
  }
}

/// The receipt itself — every field the customer or support would need,
/// straight from the server's transaction record.
class _InvoiceCard extends StatelessWidget {
  const _InvoiceCard({required this.transaction});

  final PaymentTransaction transaction;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    const datePattern = 'd MMM yyyy, h:mm a';

    return Container(
      padding: const EdgeInsets.all(20),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(22),
        border: Border.all(color: palette.border),
        boxShadow: AppElevation.card(palette.textPrimary),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      transaction.type.label(l10n).toUpperCase(),
                      style: TextStyle(
                        fontSize: 10,
                        fontWeight: FontWeight.w800,
                        letterSpacing: AppTypography.eyebrowLetterSpacing,
                        color: palette.textSecondary,
                      ),
                    ),
                    const SizedBox(height: 6),
                    Text(
                      transaction.displayName(l10n),
                      style: Theme.of(context).textTheme.titleMedium
                          ?.copyWith(fontWeight: FontWeight.w800),
                    ),
                  ],
                ),
              ),
              Text(
                transaction.amount.codeText,
                style: Theme.of(context).textTheme.titleLarge?.copyWith(
                  fontWeight: FontWeight.w800,
                  color: palette.kumkum,
                ),
              ),
            ],
          ),
          const SizedBox(height: 18),
          Divider(color: palette.border, height: 1),
          const SizedBox(height: 14),
          _InvoiceRow(label: l10n.paymentFieldStatus, value: transaction.status.label(l10n)),
          _InvoiceRow(label: l10n.paymentFieldTransactionId, value: transaction.id),
          if (transaction.gatewayReference != null)
            _InvoiceRow(
              label: l10n.paymentFieldGatewayReference,
              value: transaction.gatewayReference!,
            ),
          _InvoiceRow(
            label: l10n.paymentFieldPaidVia,
            value: transaction.gatewayType.label(l10n),
          ),
          _InvoiceRow(
            label: l10n.paymentFieldStarted,
            value: formatInZone(transaction.createdAt, datePattern),
          ),
          _InvoiceRow(
            label: l10n.paymentFieldLastUpdated,
            value: formatInZone(transaction.updatedAt, datePattern),
          ),
        ],
      ),
    );
  }
}

class _InvoiceRow extends StatelessWidget {
  const _InvoiceRow({required this.label, required this.value});

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 5),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          SizedBox(
            width: 128,
            child: Text(
              label,
              style: TextStyle(color: palette.textSecondary, fontSize: 13),
            ),
          ),
          Expanded(
            child: Text(
              value,
              style: const TextStyle(fontSize: 13, fontWeight: FontWeight.w600),
            ),
          ),
        ],
      ),
    );
  }
}
