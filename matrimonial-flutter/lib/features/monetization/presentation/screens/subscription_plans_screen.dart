import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/timezone/app_date_time.dart';

import '../../../../core/payment/checkout_service.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/util/error_message.dart';
import '../../../../core/widgets/empty_state.dart';
import '../../../../core/widgets/gradient_app_bar.dart';
import '../../../../core/widgets/premium_dialog.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../domain/monetization.dart';
import '../../providers/feature_flags_provider.dart';
import '../../providers/monetization_providers.dart';
import '../widgets/online_payments_off_notice.dart';
import '../widgets/plan_card.dart';
import '../widgets/plan_history_section.dart';

class SubscriptionPlansScreen extends ConsumerWidget {
  const SubscriptionPlansScreen({super.key});

  Future<void> _subscribe(
    BuildContext context,
    WidgetRef ref,
    SubscriptionPlan plan,
  ) async {
    final controller = ref.read(
      subscriptionPurchaseControllerProvider.notifier,
    );
    final messenger = ScaffoldMessenger.of(context);
    final l10n = AppLocalizations.of(context);

    final checkout = await controller.purchase(plan.id);
    if (!context.mounted) return;
    if (checkout == null) {
      final error = ref.read(subscriptionPurchaseControllerProvider).error;
      messenger.showSnackBar(
        SnackBar(
          content: Text(
            error != null
                ? friendlyErrorMessage(error)
                : l10n.creditsPurchaseFailed,
          ),
        ),
      );
      return;
    }

    // Same shared checkout path and same receipt-driven ending as the
    // credit-pack screen — see CheckoutService and PaymentResultScreen.
    final result = await ref
        .read(checkoutServiceProvider)
        .run(context, checkout: checkout, description: plan.name);
    if (!context.mounted) return;

    if (result.outcome == CheckoutOutcome.completed ||
        result.outcome == CheckoutOutcome.failed) {
      context.push('/payments/${checkout.transactionId}');
      return;
    }

    final message = result.message;
    if (message != null) {
      messenger.showSnackBar(SnackBar(content: Text(message)));
    }
  }

  Future<void> _cancel(BuildContext context, WidgetRef ref) async {
    final l10n = AppLocalizations.of(context);
    final confirmed = await showPremiumConfirmDialog(
      context,
      icon: PhosphorIconsBold.xCircle,
      title: l10n.subscriptionCancelTitle,
      message: l10n.subscriptionCancelMessage,
      confirmLabel: l10n.subscriptionCancelConfirm,
      destructive: true,
    );
    if (confirmed != true) return;
    final ok = await ref
        .read(subscriptionPurchaseControllerProvider.notifier)
        .cancel();
    if (!context.mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(
          ok ? l10n.subscriptionCancelled : l10n.subscriptionCancelFailed,
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final plansAsync = ref.watch(subscriptionPlansProvider);
    // Off by default (and while loading): the store only appears once the server says so.
    final paymentsEnabled =
        ref.watch(onlinePaymentsEnabledProvider).value ?? false;
    final mySubAsync = ref.watch(mySubscriptionProvider);
    final busy = ref.watch(subscriptionPurchaseControllerProvider).isLoading;

    return Scaffold(
      backgroundColor: palette.background,
      appBar: GradientAppBar(
        title: l10n.settingsSubscriptionPlans,
        showBackButton: true,
      ),
      body: ListView(
        padding: const EdgeInsets.all(20),
        children: [
          mySubAsync.when(
            loading: () => const SizedBox.shrink(),
            error: (_, _) => const SizedBox.shrink(),
            data: (sub) {
              if (sub == null || sub.status != SubscriptionStatus.active) {
                return const SizedBox.shrink();
              }
              return Container(
                margin: const EdgeInsets.only(bottom: 20),
                padding: const EdgeInsets.all(16),
                decoration: BoxDecoration(
                  gradient: LinearGradient(
                    colors: [palette.kumkum, palette.pasupu],
                  ),
                  borderRadius: BorderRadius.circular(20),
                ),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      l10n.subscriptionActivePlan(sub.planName),
                      style: const TextStyle(
                        color: Colors.white,
                        fontWeight: FontWeight.w700,
                        fontSize: 16,
                      ),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      l10n.subscriptionRenewsOn(
                        formatInZone(sub.expiresAt, 'yMMMd'),
                      ),
                      style: const TextStyle(color: Colors.white),
                    ),
                    const SizedBox(height: 12),
                    OutlinedButton(
                      style: OutlinedButton.styleFrom(
                        foregroundColor: Colors.white,
                        side: const BorderSide(color: Colors.white),
                      ),
                      onPressed: busy ? null : () => _cancel(context, ref),
                      child: Text(l10n.subscriptionCancelConfirm),
                    ),
                  ],
                ),
              );
            },
          ),
          // Plans are always shown, like the customer web app; with online
          // payments off they are view-only, under the note on how to pay.
          if (!paymentsEnabled) ...[
            const OnlinePaymentsOffNotice(),
            const SizedBox(height: 16),
          ],
          plansAsync.when(
            loading: () => const AppLoading(),
            error: (e, _) => AppErrorState(
              message: friendlyErrorMessage(e),
              onRetry: () => ref.invalidate(subscriptionPlansProvider),
            ),
            data: (plans) {
              if (plans.isEmpty) {
                return AppEmptyState(
                  icon: PhosphorIconsBold.crown,
                  title: l10n.subscriptionNoPlansAvailable,
                );
              }
              final hasActive =
                  mySubAsync.value?.status == SubscriptionStatus.active;
              // Tier cards with everything each plan gives. The plan the team
              // recommends is the featured one (dark gradient, crown); with none
              // recommended it is the longest plan. The hero stays featured even
              // as the only plan, so a one-plan catalog never renders as a single
              // unstyled white card.
              final sorted = [...plans]
                ..sort((a, b) => b.durationDays.compareTo(a.durationDays));
              final heroId =
                  (plans.where((p) => p.recommended).firstOrNull ??
                          sorted.firstOrNull)
                      ?.id;
              final currentPlanId = hasActive ? mySubAsync.value?.planId : null;
              return Column(
                children: [
                  for (final plan in sorted)
                    PlanCard(
                      plan: plan,
                      featured: plan.id == heroId,
                      current: plan.id == currentPlanId,
                      viewOnly: !paymentsEnabled,
                      disabled: busy || hasActive,
                      onSubscribe: () => _subscribe(context, ref, plan),
                    ),
                ],
              );
            },
          ),
          const PlanHistorySection(),
        ],
      ),
    );
  }
}
