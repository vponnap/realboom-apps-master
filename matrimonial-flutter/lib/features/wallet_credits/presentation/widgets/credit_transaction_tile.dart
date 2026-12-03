import 'package:flutter/material.dart';
import '../../../../core/timezone/app_date_time.dart';

import '../../../../l10n/generated/app_localizations.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/money/money.dart';
import '../../domain/credit_amount.dart';
import '../../domain/wallet_credits_models.dart';
import '../../wallet_credits_constants.dart';

/// Local date/time for a ledger timestamp, or a dash when missing.
String formatCreditDate(DateTime? at) =>
    formatInZone(at, 'd MMM yyyy, h:mm a', fallback: '—');

/// `+1,000.00` for a credit, `−1,000.00` for a debit.
String signedCreditAmount(Money amount, {required bool isCredit}) =>
    '${isCredit ? '+' : '−'}${CreditAmount.formatMoney(amount, unsigned: true)}';

/// One row of the credit history: type, app, date and signed amount.
class CreditTransactionTile extends StatelessWidget {
  const CreditTransactionTile({super.key, required this.entry, this.onTap});

  final EntryView entry;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final color = entry.isCredit ? palette.success : palette.textPrimary;
    return ListTile(
      onTap: onTap,
      contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 4),
      leading: Container(
        width: 38,
        height: 38,
        decoration: BoxDecoration(
          color: (entry.isCredit ? palette.success : palette.kumkum).withValues(
            alpha: 0.10,
          ),
          borderRadius: BorderRadius.circular(10),
        ),
        child: Icon(
          entry.isCredit ? Icons.south_west_rounded : Icons.north_east_rounded,
          color: entry.isCredit ? palette.success : palette.kumkum,
          size: 18,
        ),
      ),
      title: Row(
        children: [
          Expanded(
            child: Text(
              journalTypeLabel(entry.journalType),
              overflow: TextOverflow.ellipsis,
              style: TextStyle(
                fontWeight: FontWeight.w700,
                fontSize: 13,
                color: palette.textPrimary,
              ),
            ),
          ),
          Text(
            signedCreditAmount(entry.amount, isCredit: entry.isCredit),
            style: TextStyle(
              fontWeight: FontWeight.w900,
              color: color,
              decoration: entry.isReversed ? TextDecoration.lineThrough : null,
            ),
          ),
        ],
      ),
      subtitle: Text(
        [
          walletAppName(entry.appCode),
          formatCreditDate(entry.postedAt),
          if (entry.isReversed)
            AppLocalizations.of(context).walletCreditsReversed,
        ].join(' · '),
        maxLines: 1,
        overflow: TextOverflow.ellipsis,
        style: TextStyle(fontSize: 11, color: palette.textMuted),
      ),
    );
  }
}
