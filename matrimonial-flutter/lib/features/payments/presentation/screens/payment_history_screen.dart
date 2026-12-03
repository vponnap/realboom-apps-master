import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import '../../../../core/timezone/app_date_time.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/money/money.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/util/error_message.dart';
import '../../../../core/widgets/empty_state.dart';
import '../../../../core/widgets/gradient_app_bar.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../../monetization/domain/plan_helpers.dart';
import '../../domain/payment_transaction.dart';
import '../../providers/payments_providers.dart';

/// Every payment the customer has ever started, settled or not — the
/// inspectable end of the lifecycle. Tapping a row opens its receipt, which
/// is also what re-checks an unsettled one against the gateway.
class PaymentHistoryScreen extends ConsumerStatefulWidget {
  const PaymentHistoryScreen({super.key});

  @override
  ConsumerState<PaymentHistoryScreen> createState() =>
      _PaymentHistoryScreenState();
}

class _PaymentHistoryScreenState extends ConsumerState<PaymentHistoryScreen> {
  final _scrollController = ScrollController();

  @override
  void initState() {
    super.initState();
    _scrollController.addListener(_onScroll);
  }

  @override
  void dispose() {
    _scrollController.dispose();
    super.dispose();
  }

  void _onScroll() {
    if (_scrollController.position.pixels >=
        _scrollController.position.maxScrollExtent - 240) {
      ref.read(paymentHistoryControllerProvider.notifier).loadMore();
    }
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final historyAsync = ref.watch(paymentHistoryControllerProvider);

    return Scaffold(
      backgroundColor: palette.background,
      appBar: GradientAppBar(
        title: l10n.settingsPaymentsInvoices,
        showBackButton: true,
      ),
      body: historyAsync.when(
        loading: () => const AppLoading(),
        error: (error, _) => AppErrorState(
          message: friendlyErrorMessage(error),
          onRetry: () => ref.invalidate(paymentHistoryControllerProvider),
        ),
        data: (payments) {
          if (payments.isEmpty) {
            return AppEmptyState(
              icon: PhosphorIconsBold.receipt,
              title: l10n.paymentHistoryEmptyTitle,
              subtitle: l10n.paymentHistoryEmptySubtitle,
            );
          }
          // A flat run of near-identical rows is unreadable once a customer
          // has retried a purchase a few times, so the list leads with what
          // they actually came to check — what they've spent — and breaks the
          // rows up by month to give the scroll some structure.
          final rows = _buildRows(payments);
          return RefreshIndicator(
            onRefresh: () async =>
                ref.invalidate(paymentHistoryControllerProvider),
            child: ListView.builder(
              controller: _scrollController,
              padding: const EdgeInsets.fromLTRB(20, 20, 20, 32),
              itemCount: rows.length + 1,
              itemBuilder: (context, index) => index == 0
                  ? _SpendSummary(payments: payments)
                  : rows[index - 1],
            ),
          );
        },
      ),
    );
  }
}

/// Month headers interleaved with the rows, so a long history reads as
/// "September, then August" rather than one undifferentiated column.
List<Widget> _buildRows(List<PaymentTransaction> payments) {
  final rows = <Widget>[];
  String? currentMonth;
  for (final payment in payments) {
    final month = formatInZone(payment.createdAt, 'MMMM yyyy');
    if (month != currentMonth) {
      currentMonth = month;
      rows.add(_MonthHeader(label: month));
    }
    rows.add(_PaymentRow(transaction: payment));
  }
  return rows;
}

class _MonthHeader extends StatelessWidget {
  const _MonthHeader({required this.label});

  final String label;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(top: 8, bottom: 10, left: 4),
      child: Text(
        label.toUpperCase(),
        style: TextStyle(
          fontSize: 11,
          fontWeight: FontWeight.w800,
          letterSpacing: AppTypography.eyebrowLetterSpacing,
          color: context.palette.textSecondary,
        ),
      ),
    );
  }
}

/// What the customer actually opens this screen to check. Only settled,
/// successful payments count towards the total — showing pending or failed
/// attempts as "spent" would misstate what they've been charged.
class _SpendSummary extends StatelessWidget {
  const _SpendSummary({required this.payments});

  final List<PaymentTransaction> payments;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final paid = payments.where((p) => p.status.isPaid).toList();
    final pending = payments.where((p) => p.status.isInFlight).length;

    // Mixed currencies can't be summed into one figure, so the total is only
    // claimed when every paid receipt agrees on one.
    final currencies = paid.map((p) => p.currency).toSet();
    final total = paid.fold<num>(0, (sum, p) => sum + p.amount.value);
    final showTotal = currencies.length == 1;

    return Container(
      margin: const EdgeInsets.only(bottom: 22),
      padding: const EdgeInsets.all(20),
      decoration: BoxDecoration(
        gradient: LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          colors: [AppColors.kumkumDark, palette.kumkum, AppColors.pasupuDark],
          stops: const [0, 0.55, 1],
        ),
        borderRadius: BorderRadius.circular(22),
        boxShadow: AppElevation.soft(palette.kumkum),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            l10n.paymentHistoryTotalSpent,
            style: TextStyle(
              color: Colors.white.withValues(alpha: 0.75),
              fontSize: 10,
              fontWeight: FontWeight.w800,
              letterSpacing: AppTypography.eyebrowLetterSpacing,
            ),
          ),
          const SizedBox(height: 8),
          Text(
            showTotal
                ? Money.of(total, currencies.first).codeText
                : l10n.paymentHistoryPaidCount(paid.length),
            style: Theme.of(context).textTheme.headlineMedium
                ?.copyWith(color: Colors.white, fontWeight: FontWeight.w800),
          ),
          const SizedBox(height: 10),
          Text(
            [
              l10n.paymentHistorySuccessfulCount(paid.length),
              if (pending > 0) l10n.paymentHistoryPendingCount(pending),
            ].join('  ·  '),
            style: TextStyle(color: Colors.white.withValues(alpha: 0.85)),
          ),
        ],
      ),
    );
  }
}

class _PaymentRow extends StatelessWidget {
  const _PaymentRow({required this.transaction});

  final PaymentTransaction transaction;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final status = transaction.status;

    final tone = status.isPaid
        ? const Color(0xFF0A7A42)
        : status.isUnsuccessful
        ? palette.error
        : palette.pasupu;

    return Container(
      margin: const EdgeInsets.only(bottom: 12),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(color: palette.border),
      ),
      child: Material(
        color: Colors.transparent,
        child: InkWell(
          borderRadius: BorderRadius.circular(18),
          onTap: () => context.push('/payments/${transaction.id}'),
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Row(
              children: [
                Container(
                  width: 42,
                  height: 42,
                  decoration: BoxDecoration(
                    color: tone.withValues(alpha: 0.12),
                    borderRadius: BorderRadius.circular(14),
                  ),
                  alignment: Alignment.center,
                  child: Icon(
                    transaction.type == PaymentTransactionType.subscription
                        ? PhosphorIconsFill.crown
                        : PhosphorIconsFill.coins,
                    size: 20,
                    color: tone,
                  ),
                ),
                const SizedBox(width: 14),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        transaction.displayName(l10n),
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: const TextStyle(fontWeight: FontWeight.w700),
                      ),
                      const SizedBox(height: 3),
                      Text(
                        formatInZone(transaction.createdAt, 'd MMM yyyy'),
                        style: TextStyle(
                          color: palette.textSecondary,
                          fontSize: 12,
                        ),
                      ),
                    ],
                  ),
                ),
                Column(
                  crossAxisAlignment: CrossAxisAlignment.end,
                  children: [
                    Text(
                      formatPlanMoney(transaction.amount),
                      style: const TextStyle(fontWeight: FontWeight.w800),
                    ),
                    const SizedBox(height: 4),
                    Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 8,
                        vertical: 2,
                      ),
                      decoration: BoxDecoration(
                        color: tone.withValues(alpha: 0.12),
                        borderRadius: BorderRadius.circular(999),
                      ),
                      child: Text(
                        status.label(l10n),
                        style: TextStyle(
                          color: tone,
                          fontSize: 11,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ),
                  ],
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
