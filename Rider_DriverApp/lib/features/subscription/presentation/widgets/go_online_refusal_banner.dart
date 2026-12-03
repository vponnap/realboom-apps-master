import 'package:flutter/material.dart';

import '../../../../core/theme/app_theme.dart';
import '../../domain/subscription_models.dart';
import '../../subscription_constants.dart';

/// Shown on the dashboard when Dispatch refused to put the driver online because of the subscription: the reason and
/// the way out (open the subscription screen, or try again when the check itself failed).
class GoOnlineRefusalBanner extends StatelessWidget {
  const GoOnlineRefusalBanner({
    super.key,
    required this.refusal,
    required this.onOpenSubscription,
    required this.onRetry,
  });

  final GoOnlineRefusal refusal;
  final VoidCallback onOpenSubscription;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final color = refusal.retryable ? palette.warning : palette.error;
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.10),
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: color.withValues(alpha: 0.4)),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Icon(refusal.retryable ? Icons.wifi_off_rounded : Icons.card_membership_rounded, color: color),
              const SizedBox(width: 10),
              Expanded(child: Text(refusal.message, style: Theme.of(context).textTheme.bodyMedium)),
            ],
          ),
          const SizedBox(height: 10),
          Align(
            alignment: Alignment.centerRight,
            child: refusal.retryable
                ? OutlinedButton(onPressed: onRetry, child: const Text(SubscriptionStrings.retry))
                : FilledButton(onPressed: onOpenSubscription, child: const Text(SubscriptionStrings.openSubscription)),
          ),
        ],
      ),
    );
  }
}
