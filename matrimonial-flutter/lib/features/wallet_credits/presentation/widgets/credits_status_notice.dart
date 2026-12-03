import 'package:flutter/material.dart';

import '../../../../l10n/generated/app_localizations.dart';
import '../../../../core/theme/app_theme.dart';
import '../../domain/wallet_credits_models.dart';

/// Notice shown when the credits account is FROZEN or CLOSED; empty otherwise.
class CreditsStatusNotice extends StatelessWidget {
  const CreditsStatusNotice({
    super.key,
    required this.summary,
    this.compact = false,
  });

  final WalletSummary summary;
  final bool compact;

  @override
  Widget build(BuildContext context) {
    if (!summary.isFrozen && !summary.isClosed) return const SizedBox.shrink();
    final palette = context.palette;
    final color = summary.isFrozen ? palette.warning : palette.error;
    final title = summary.isFrozen
        ? AppLocalizations.of(context).walletCreditsFrozenTitle
        : AppLocalizations.of(context).walletCreditsClosedTitle;
    final body = summary.isFrozen
        ? AppLocalizations.of(context).walletCreditsFrozenBody
        : AppLocalizations.of(context).walletCreditsClosedBody;
    return Container(
      key: const Key('creditsStatusNotice'),
      width: double.infinity,
      padding: EdgeInsets.all(compact ? 10 : 14),
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.10),
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: color.withValues(alpha: 0.30)),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(Icons.ac_unit_rounded, color: color, size: compact ? 16 : 20),
          const SizedBox(width: 10),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  title,
                  style: TextStyle(
                    fontWeight: FontWeight.w800,
                    fontSize: compact ? 12 : 14,
                    color: palette.textPrimary,
                  ),
                ),
                if (!compact) ...[
                  const SizedBox(height: 2),
                  Text(
                    body,
                    style: TextStyle(
                      fontSize: 12,
                      color: palette.textSecondary,
                    ),
                  ),
                ],
              ],
            ),
          ),
        ],
      ),
    );
  }
}
