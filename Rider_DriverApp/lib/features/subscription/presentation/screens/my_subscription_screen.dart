import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/timezone/app_date_time.dart';
import '../../../../core/widgets/app_ui.dart';
import '../../domain/subscription_models.dart';
import '../../providers/subscription_provider.dart';
import '../../subscription_constants.dart';
import '../widgets/plan_picker.dart';

const _datePattern = 'dd MMM yyyy';
const _dateTimePattern = 'dd MMM yyyy, hh:mm a';

String _date(String? value) => formatInZone(value, _datePattern, fallback: '-');

/// "My subscription": the current plan, its status and validity, auto-renew, the last charge's cashback, the plans
/// to choose from and the charge history.
class MySubscriptionScreen extends ConsumerStatefulWidget {
  const MySubscriptionScreen({super.key});

  @override
  ConsumerState<MySubscriptionScreen> createState() => _MySubscriptionScreenState();
}

class _MySubscriptionScreenState extends ConsumerState<MySubscriptionScreen> {
  @override
  void initState() {
    super.initState();
    Future.microtask(() => ref.read(subscriptionProvider.notifier).load());
  }

  @override
  Widget build(BuildContext context) {
    final state = ref.watch(subscriptionProvider);
    final notifier = ref.read(subscriptionProvider.notifier);
    ref.listen<SubscriptionState>(subscriptionProvider, (previous, next) {
      final notice = next.notice;
      if (notice != null && notice != previous?.notice) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(notice)));
      }
    });
    final overview = state.overview;
    final subscription = overview?.subscription;
    return Scaffold(
      appBar: AppBar(title: const Text(SubscriptionStrings.title)),
      body: RefreshIndicator(
        onRefresh: notifier.load,
        child: ListView(
          physics: const AlwaysScrollableScrollPhysics(),
          padding: const EdgeInsets.all(16),
          children: [
            if (state.loading && overview == null) const Center(child: CircularProgressIndicator()),
            if (state.error != null)
              Padding(
                padding: const EdgeInsets.only(bottom: 12),
                child: AppErrorBanner(message: state.error!),
              ),
            if (overview != null) ...[
              _SummaryCard(
                overview: overview,
                busy: state.busy,
                onAutoRenew: notifier.setAutoRenew,
              ),
              const SizedBox(height: 16),
              AppSectionLabel(subscription?.isActive == true ? SubscriptionStrings.changePlan : SubscriptionStrings.choosePlan),
              PlanPicker(
                plans: state.plans,
                currentPlanId: subscription?.isActive == true ? subscription?.planId : null,
                changesAtRenewal: subscription?.isActive == true,
                enabled: !state.busy,
                onChosen: notifier.subscribe,
              ),
              const SizedBox(height: 16),
              const AppSectionLabel(SubscriptionStrings.history),
              if (state.history.isEmpty) const Text(SubscriptionStrings.noHistory),
              for (final charge in state.history) _ChargeTile(charge: charge),
              if (state.hasMoreHistory)
                TextButton(
                  onPressed: state.busy ? null : notifier.loadMoreHistory,
                  child: const Text(SubscriptionStrings.loadMore),
                ),
            ],
          ],
        ),
      ),
    );
  }
}

class _SummaryCard extends StatelessWidget {
  const _SummaryCard({required this.overview, required this.busy, required this.onAutoRenew});

  final SubscriptionOverview overview;
  final bool busy;
  final ValueChanged<bool> onAutoRenew;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final subscription = overview.subscription;
    final plan = overview.plan;
    final reason = SubscriptionStrings.blockedReason(overview.blockedReason ?? subscription?.blockedReason);
    final lastCharge = overview.lastCharge;
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            if (!overview.required && subscription == null)
              const Text(SubscriptionStrings.notRequired)
            else if (subscription == null)
              const Text(SubscriptionStrings.noSubscription)
            else ...[
              _Row(
                label: SubscriptionStrings.currentPlan,
                value: plan != null
                    ? '${plan.name} · ${plan.price.format()} ${SubscriptionStrings.perPeriod(plan.period)}'
                    : (subscription.planName ?? SubscriptionStrings.period(subscription.period)),
              ),
              _Row(
                label: SubscriptionStrings.status,
                value: SubscriptionStrings.statusLabel(subscription.status),
                color: subscription.isActive ? palette.success : palette.error,
              ),
              _Row(
                label: SubscriptionStrings.validUntil,
                value: formatInZone(overview.validUntil ?? subscription.validUntil, _dateTimePattern, fallback: '-'),
              ),
              if (overview.nextPlan != null)
                _Row(label: SubscriptionStrings.nextPlan, value: overview.nextPlan!.name),
              SwitchListTile(
                key: const ValueKey('auto-renew'),
                contentPadding: EdgeInsets.zero,
                title: const Text(SubscriptionStrings.autoRenew),
                subtitle: const Text(SubscriptionStrings.autoRenewHint),
                value: subscription.autoRenew,
                onChanged: busy ? null : onAutoRenew,
              ),
            ],
            if (reason.isNotEmpty && overview.active != true)
              Padding(
                padding: const EdgeInsets.only(top: 8),
                child: Text(reason, style: TextStyle(color: palette.error)),
              ),
            if (lastCharge != null && lastCharge.cashbackAmount != null) ...[
              const Divider(height: 24),
              _Row(
                label: SubscriptionStrings.lastCashback,
                value: '${lastCharge.cashbackAmount!.format()} · '
                    '${SubscriptionStrings.cashbackStatus(lastCharge.cashbackStatus)}',
                color: lastCharge.cashbackStatus == SubscriptionCodes.credited ? palette.success : palette.warning,
              ),
            ],
          ],
        ),
      ),
    );
  }
}

class _Row extends StatelessWidget {
  const _Row({required this.label, required this.value, this.color});

  final String label;
  final String value;
  final Color? color;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 4),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Expanded(child: Text(label, style: Theme.of(context).textTheme.bodySmall)),
          Expanded(
            flex: 2,
            child: Text(value,
                textAlign: TextAlign.end,
                style: Theme.of(context).textTheme.bodyMedium?.copyWith(color: color, fontWeight: FontWeight.w600)),
          ),
        ],
      ),
    );
  }
}

class _ChargeTile extends StatelessWidget {
  const _ChargeTile({required this.charge});

  final SubscriptionCharge charge;

  @override
  Widget build(BuildContext context) {
    final cashback = charge.cashbackAmount;
    return ListTile(
      contentPadding: EdgeInsets.zero,
      title: Text(SubscriptionStrings.periodRange(_date(charge.periodStart), _date(charge.periodEnd))),
      subtitle: Text(cashback == null
          ? SubscriptionStrings.chargeStatus(charge.status)
          : '${SubscriptionStrings.chargeStatus(charge.status)} · ${SubscriptionStrings.cashbackAmount(cashback.format())} '
              '(${SubscriptionStrings.cashbackStatus(charge.cashbackStatus)})'),
      trailing: Text(charge.amount.format(), style: Theme.of(context).textTheme.titleSmall),
    );
  }
}
