import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../../account/providers/account_controller.dart';

/// Shown at the top of Home until Ops activates the account.
///
/// There is no payment gateway in this phase: the customer pays the team
/// directly and Ops flips the account to active, so this is purely an
/// explanation of what to do - it carries no button of its own. Renders
/// nothing while the account call is loading or if it fails, so a flaky
/// request never tells an active customer they are locked out.
class ActivationPendingBanner extends ConsumerWidget {
  const ActivationPendingBanner({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final pending =
        ref.watch(accountSelfProvider).value?.isPendingActivation ?? false;
    if (!pending) return const SizedBox.shrink();

    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final accent = palette.warning;

    return Padding(
      padding: const EdgeInsets.only(bottom: 16),
      child: Container(
        padding: const EdgeInsets.all(16),
        decoration: BoxDecoration(
          color: accent.withValues(alpha: 0.10),
          borderRadius: BorderRadius.circular(20),
          border: Border.all(color: accent.withValues(alpha: 0.35)),
        ),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Icon(PhosphorIconsBold.lockKey, color: accent, size: 22),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    l10n.activationPendingTitle,
                    style: TextStyle(
                      fontSize: 14,
                      fontWeight: FontWeight.w700,
                      color: palette.textPrimary,
                    ),
                  ),
                  const SizedBox(height: 4),
                  Text(
                    l10n.activationPendingBody,
                    style: TextStyle(
                      fontSize: 12.5,
                      height: 1.45,
                      color: palette.textSecondary,
                    ),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}
