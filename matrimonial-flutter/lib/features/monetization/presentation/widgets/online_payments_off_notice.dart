import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../l10n/generated/app_localizations.dart';

/// Replaces the plan/credit-pack store while online payments are off: payment is
/// made to the team directly and Ops activates the account or adds the credits,
/// so there is nothing for the customer to tap here - only something to do.
class OnlinePaymentsOffNotice extends StatelessWidget {
  const OnlinePaymentsOffNotice({super.key});

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);

    return Container(
      padding: const EdgeInsets.all(20),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(22),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        children: [
          Icon(PhosphorIconsBold.coins, color: palette.kumkum, size: 36),
          const SizedBox(height: 12),
          Text(
            l10n.onlinePaymentsOffTitle,
            textAlign: TextAlign.center,
            style: TextStyle(
              fontSize: 16,
              fontWeight: FontWeight.w700,
              color: palette.textPrimary,
            ),
          ),
          const SizedBox(height: 8),
          Text(
            l10n.onlinePaymentsOffBody,
            textAlign: TextAlign.center,
            style: TextStyle(
              fontSize: 13,
              height: 1.5,
              color: palette.textSecondary,
            ),
          ),
        ],
      ),
    );
  }
}
