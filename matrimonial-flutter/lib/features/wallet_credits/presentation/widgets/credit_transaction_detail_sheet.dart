import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../l10n/generated/app_localizations.dart';
import '../../../../core/theme/app_theme.dart';
import '../../domain/credit_amount.dart';
import '../../domain/wallet_credits_exception.dart';
import '../../domain/wallet_credits_models.dart';
import '../../providers/wallet_credits_providers.dart';
import '../../wallet_credits_constants.dart';
import 'credit_transaction_tile.dart';

/// Opens the detail sheet for [entry] (loads `/me/transactions/{journalId}`).
Future<void> showCreditTransactionDetail(
  BuildContext context,
  EntryView entry,
) {
  return showModalBottomSheet<void>(
    context: context,
    showDragHandle: true,
    isScrollControlled: true,
    builder: (_) => CreditTransactionDetailSheet(entry: entry),
  );
}

/// One credit transaction: what it was and which app/agent the credits came
/// from (lots it created) or were paid from (allocations it consumed).
class CreditTransactionDetailSheet extends ConsumerWidget {
  const CreditTransactionDetailSheet({super.key, required this.entry});

  final EntryView entry;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    final detail = ref.watch(creditJournalDetailProvider(entry.journalId));
    return SafeArea(
      child: ConstrainedBox(
        constraints: BoxConstraints(
          maxHeight: MediaQuery.sizeOf(context).height * 0.8,
        ),
        child: SingleChildScrollView(
          padding: const EdgeInsets.fromLTRB(20, 0, 20, 24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                AppLocalizations.of(context).walletCreditsDetailTitle,
                style: Theme.of(context).textTheme.titleLarge,
              ),
              const SizedBox(height: 12),
              Text(
                journalTypeLabel(entry.journalType),
                style: TextStyle(
                  fontWeight: FontWeight.w800,
                  fontSize: 15,
                  color: palette.textPrimary,
                ),
              ),
              const SizedBox(height: 4),
              Text(
                signedCreditAmount(entry.amount, isCredit: entry.isCredit),
                style: TextStyle(
                  fontSize: 26,
                  fontWeight: FontWeight.w900,
                  color: entry.isCredit ? palette.success : palette.textPrimary,
                ),
              ),
              const SizedBox(height: 12),
              _Row(
                label: AppLocalizations.of(context).walletCreditsApp,
                value: walletAppName(entry.appCode),
              ),
              _Row(
                label: AppLocalizations.of(context).walletCreditsDate,
                value: formatCreditDate(entry.postedAt),
              ),
              if (entry.description != null)
                _Row(
                  label: AppLocalizations.of(context).walletCreditsNote,
                  value: entry.description!,
                ),
              const SizedBox(height: 8),
              detail.when(
                loading: () => const Padding(
                  padding: EdgeInsets.symmetric(vertical: 24),
                  child: Center(child: CircularProgressIndicator()),
                ),
                error: (error, _) => _DetailError(
                  error: error,
                  onRetry: () => ref.invalidate(
                    creditJournalDetailProvider(entry.journalId),
                  ),
                ),
                data: (journal) => _JournalSources(journal: journal),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _JournalSources extends StatelessWidget {
  const _JournalSources({required this.journal});

  final JournalDetail journal;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        if (journal.isReversed)
          _Row(
            label: AppLocalizations.of(context).walletCreditsStatus,
            value: AppLocalizations.of(context).walletCreditsReversed,
          ),
        if (journal.referenceId != null)
          _Row(
            label: AppLocalizations.of(context).walletCreditsReference,
            value: [
              journal.referenceType,
              journal.referenceId,
            ].whereType<String>().join(' '),
          ),
        if (journal.lots.isNotEmpty) ...[
          const SizedBox(height: 12),
          _SectionTitle(
            AppLocalizations.of(context).walletCreditsCreditsCameFrom,
          ),
          for (final lot in journal.lots)
            _SourceCard(
              title: lotSourceLabel(lot.sourceType),
              lines: [
                '${AppLocalizations.of(context).walletCreditsApp}: ${walletAppName(lot.sourceAppCode)}',
                if (lot.sourceAgentId != null)
                  '${AppLocalizations.of(context).walletCreditsAgent}: ${_shortId(lot.sourceAgentId!)}',
                '${AppLocalizations.of(context).walletCreditsRemaining}: ${CreditAmount.formatMoney(lot.remainingAmount)}',
              ],
              amount: CreditAmount.formatMoney(lot.originalAmount),
            ),
        ],
        if (journal.allocations.isNotEmpty) ...[
          const SizedBox(height: 12),
          _SectionTitle(AppLocalizations.of(context).walletCreditsPaidFrom),
          for (final a in journal.allocations)
            _SourceCard(
              title: walletAppName(a.sourceAppCode),
              lines: [
                if (a.sourceAgentId != null)
                  '${AppLocalizations.of(context).walletCreditsAgent}: ${_shortId(a.sourceAgentId!)}',
                '${AppLocalizations.of(context).walletCreditsUsedIn}: ${walletAppName(a.consumingAppCode)}',
              ],
              amount: CreditAmount.formatMoney(a.amount),
            ),
        ],
        if (journal.lots.isEmpty && journal.allocations.isEmpty)
          Padding(
            padding: const EdgeInsets.only(top: 12),
            child: Text(
              AppLocalizations.of(context).walletCreditsNoSourceDetails,
              style: TextStyle(fontSize: 12, color: palette.textMuted),
            ),
          ),
      ],
    );
  }

  /// Last 6 characters of an id: enough to tell agents apart without
  /// printing the full internal user id.
  static String _shortId(String id) =>
      id.length <= 6 ? id : '…${id.substring(id.length - 6)}';
}

class _SectionTitle extends StatelessWidget {
  const _SectionTitle(this.text);

  final String text;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.only(bottom: 8),
    child: Text(
      text,
      style: TextStyle(
        fontWeight: FontWeight.w800,
        fontSize: 13,
        color: context.palette.textSecondary,
      ),
    ),
  );
}

class _SourceCard extends StatelessWidget {
  const _SourceCard({
    required this.title,
    required this.lines,
    required this.amount,
  });

  final String title;
  final List<String> lines;
  final String amount;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      margin: const EdgeInsets.only(bottom: 8),
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: palette.border),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  title,
                  style: TextStyle(
                    fontWeight: FontWeight.w700,
                    color: palette.textPrimary,
                  ),
                ),
                for (final line in lines)
                  Padding(
                    padding: const EdgeInsets.only(top: 2),
                    child: Text(
                      line,
                      style: TextStyle(fontSize: 12, color: palette.textMuted),
                    ),
                  ),
              ],
            ),
          ),
          Text(
            amount,
            style: TextStyle(
              fontWeight: FontWeight.w800,
              color: palette.textPrimary,
            ),
          ),
        ],
      ),
    );
  }
}

class _Row extends StatelessWidget {
  const _Row({required this.label, required this.value});

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 3),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          SizedBox(
            width: 90,
            child: Text(
              label,
              style: TextStyle(fontSize: 12, color: palette.textMuted),
            ),
          ),
          Expanded(
            child: Text(
              value,
              style: TextStyle(fontSize: 13, color: palette.textPrimary),
            ),
          ),
        ],
      ),
    );
  }
}

class _DetailError extends StatelessWidget {
  const _DetailError({required this.error, required this.onRetry});

  final Object error;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    final failure = error is WalletCreditsException
        ? (error as WalletCreditsException).failure
        : null;
    final message = switch (failure) {
      WalletCreditsFailure.unavailable => AppLocalizations.of(
        context,
      ).walletCreditsUnavailable,
      WalletCreditsFailure.notFound => AppLocalizations.of(
        context,
      ).walletCreditsDetailNotFound,
      _ => AppLocalizations.of(context).walletCreditsDetailFailed,
    };
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 12),
      child: Row(
        children: [
          Expanded(
            child: Text(
              message,
              style: TextStyle(color: context.palette.textSecondary),
            ),
          ),
          if (failure != WalletCreditsFailure.notFound)
            TextButton(
              onPressed: onRetry,
              child: Text(AppLocalizations.of(context).walletCreditsRetry),
            ),
        ],
      ),
    );
  }
}
