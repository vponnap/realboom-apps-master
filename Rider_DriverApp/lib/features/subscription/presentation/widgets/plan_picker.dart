import 'package:flutter/material.dart';

import '../../../../core/theme/app_theme.dart';
import '../../domain/subscription_models.dart';
import '../../subscription_constants.dart';

/// The plans open to the driver, each with its price per period and its next-day cashback. Tapping one asks for
/// confirmation and then calls [onChosen].
class PlanPicker extends StatelessWidget {
  const PlanPicker({
    super.key,
    required this.plans,
    required this.onChosen,
    this.currentPlanId,
    this.changesAtRenewal = false,
    this.enabled = true,
  });

  final List<SubscriptionPlan> plans;
  final String? currentPlanId;

  /// The driver has an active subscription: a new plan starts at the next renewal.
  final bool changesAtRenewal;
  final bool enabled;
  final ValueChanged<SubscriptionPlan> onChosen;

  static const _order = [SubscriptionCodes.daily, SubscriptionCodes.weekly, SubscriptionCodes.monthly];

  @override
  Widget build(BuildContext context) {
    if (plans.isEmpty) {
      return Padding(
        padding: const EdgeInsets.symmetric(vertical: 8),
        child: Text(SubscriptionStrings.noPlans, style: Theme.of(context).textTheme.bodyMedium),
      );
    }
    final sorted = [...plans]..sort((a, b) => _rank(a.period).compareTo(_rank(b.period)));
    return Column(
      children: [
        for (final plan in sorted)
          _PlanTile(
            plan: plan,
            current: plan.id == currentPlanId,
            enabled: enabled && plan.id != currentPlanId,
            onTap: () => _confirm(context, plan),
          ),
      ],
    );
  }

  static int _rank(String period) {
    final index = _order.indexOf(period);
    return index < 0 ? _order.length : index;
  }

  Future<void> _confirm(BuildContext context, SubscriptionPlan plan) async {
    final price = '${plan.price.format()} ${SubscriptionStrings.perPeriod(plan.period)}'.trim();
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        title: const Text(SubscriptionStrings.confirmTitle),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(SubscriptionStrings.confirmBody(plan.name, price)),
            const SizedBox(height: 8),
            Text(SubscriptionStrings.cashbackNextDay(plan.cashbackPercent)),
            const SizedBox(height: 8),
            Text(changesAtRenewal ? SubscriptionStrings.changeAtRenewal : SubscriptionStrings.paidFromEarnings),
          ],
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(dialogContext).pop(false),
            child: const Text(SubscriptionStrings.cancel),
          ),
          FilledButton(
            onPressed: () => Navigator.of(dialogContext).pop(true),
            child: Text(changesAtRenewal ? SubscriptionStrings.changePlan : SubscriptionStrings.subscribe),
          ),
        ],
      ),
    );
    if (confirmed == true) {
      onChosen(plan);
    }
  }
}

class _PlanTile extends StatelessWidget {
  const _PlanTile({required this.plan, required this.current, required this.enabled, required this.onTap});

  final SubscriptionPlan plan;
  final bool current;
  final bool enabled;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Card(
      margin: const EdgeInsets.symmetric(vertical: 6),
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(12),
        side: BorderSide(color: current ? palette.primary : palette.border),
      ),
      child: ListTile(
        key: ValueKey('plan-${plan.id}'),
        enabled: enabled,
        onTap: enabled ? onTap : null,
        title: Text('${SubscriptionStrings.period(plan.period)} · ${plan.name}'),
        subtitle: Text(SubscriptionStrings.cashbackNextDay(plan.cashbackPercent),
            style: TextStyle(color: palette.success, fontWeight: FontWeight.w600)),
        trailing: Column(
          mainAxisAlignment: MainAxisAlignment.center,
          crossAxisAlignment: CrossAxisAlignment.end,
          children: [
            Text(plan.price.format(), style: Theme.of(context).textTheme.titleMedium),
            Text(SubscriptionStrings.perPeriod(plan.period), style: Theme.of(context).textTheme.bodySmall),
          ],
        ),
      ),
    );
  }
}
