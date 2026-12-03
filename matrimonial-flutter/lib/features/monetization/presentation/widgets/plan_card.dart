import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../../engagement/providers/engagement_providers.dart';
import '../../domain/monetization.dart';
import '../../domain/plan_helpers.dart';

/// One subscription plan with everything the member is given, as the customer
/// web app shows it: tier, tagline, price (with the discount), length, price per
/// month and the "What you get" list. [featured] is the deliberate "premium"
/// moment (deep gradient and a light-on-dark button); the rest stay quiet.
class PlanCard extends ConsumerWidget {
  const PlanCard({
    super.key,
    required this.plan,
    required this.featured,
    required this.current,
    required this.viewOnly,
    required this.disabled,
    required this.onSubscribe,
  });

  final SubscriptionPlan plan;
  final bool featured;

  /// The member's active plan.
  final bool current;

  /// Online payments are off: the plan is shown but cannot be bought here.
  final bool viewOnly;
  final bool disabled;
  final VoidCallback onSubscribe;

  String _tierLabel(AppLocalizations l10n) => switch (plan.tier) {
    'SILVER' => l10n.planTierSilver,
    'GOLD' => l10n.planTierGold,
    'PLATINUM' => l10n.planTierPlatinum,
    _ => '',
  };

  String _length(AppLocalizations l10n) {
    final months = wholeMonths(plan.durationDays);
    if (months == null) return l10n.subscriptionDurationDays(plan.durationDays);
    return months == 1
        ? l10n.planDurationMonth
        : l10n.planDurationMonths(months);
  }

  String _benefitText(AppLocalizations l10n, PlanBenefitLine line) =>
      switch (line.kind) {
        PlanBenefit.contactsUnlimited => l10n.planBenefitContactsUnlimited,
        PlanBenefit.contactsLimited => l10n.planBenefitContactsLimited(
          line.count ?? 0,
        ),
        PlanBenefit.contactsNone => l10n.planBenefitContactsNone,
        PlanBenefit.interestsUnlimited => l10n.planBenefitInterestsUnlimited,
        PlanBenefit.interestsLimited => l10n.planBenefitInterestsLimited,
        PlanBenefit.searchFilters => l10n.planBenefitSearchFilters,
        PlanBenefit.highlight => l10n.planBenefitHighlight,
        PlanBenefit.manager => l10n.planBenefitManager,
        PlanBenefit.custom => line.text ?? '',
      };

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    // Contact views are not sold when the agent handles introductions.
    final contactsAllowed = ref
        .watch(currentEngagementPolicyProvider)
        .contactDisclosureAllowed;
    final onCard = featured ? Colors.white : palette.textPrimary;
    final subdued = featured
        ? Colors.white.withValues(alpha: 0.72)
        : palette.textSecondary;
    final tier = _tierLabel(l10n);
    final monthly = pricePerMonth(plan);

    return Container(
      margin: const EdgeInsets.only(bottom: 14),
      padding: const EdgeInsets.all(20),
      decoration: BoxDecoration(
        gradient: featured
            ? LinearGradient(
                begin: Alignment.topLeft,
                end: Alignment.bottomRight,
                colors: [
                  AppColors.kumkumDark,
                  palette.kumkum,
                  AppColors.pasupuDark,
                ],
                stops: const [0, 0.55, 1],
              )
            : null,
        color: featured ? null : palette.card,
        borderRadius: BorderRadius.circular(22),
        border: featured
            ? null
            : Border.all(
                color: current ? palette.kumkum : palette.border,
                width: current ? 1.6 : 1,
              ),
        boxShadow: featured
            ? AppElevation.soft(palette.kumkum)
            : AppElevation.card(palette.textPrimary),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              if (featured)
                Padding(
                  padding: const EdgeInsets.only(right: 8),
                  child: Icon(
                    PhosphorIconsFill.crown,
                    size: 20,
                    color: palette.pasupu,
                  ),
                ),
              Expanded(
                child: Text(
                  plan.name,
                  style: Theme.of(context).textTheme.titleMedium
                      ?.copyWith(color: onCard, fontWeight: FontWeight.w800),
                ),
              ),
              if (plan.recommended)
                _Pill(
                  label: l10n.planRecommended,
                  background: featured
                      ? Colors.white.withValues(alpha: 0.2)
                      : palette.pasupuSoft,
                  foreground: featured ? Colors.white : palette.kumkum,
                ),
            ],
          ),
          if (tier.isNotEmpty) ...[
            const SizedBox(height: 6),
            Text(
              tier.toUpperCase(),
              style: TextStyle(
                color: subdued,
                fontSize: 11,
                fontWeight: FontWeight.w800,
                letterSpacing: AppTypography.eyebrowLetterSpacing,
              ),
            ),
          ],
          if ((plan.tagline ?? '').trim().isNotEmpty) ...[
            const SizedBox(height: 6),
            Text(plan.tagline!.trim(), style: TextStyle(color: subdued)),
          ],
          const SizedBox(height: 14),
          Wrap(
            crossAxisAlignment: WrapCrossAlignment.end,
            spacing: 10,
            children: [
              Text(
                formatPlanMoney(plan.price),
                style: Theme.of(context).textTheme.headlineMedium
                    ?.copyWith(color: onCard, fontWeight: FontWeight.w800),
              ),
              if (plan.hasDiscount)
                Padding(
                  padding: const EdgeInsets.only(bottom: 4),
                  child: Text(
                    formatPlanMoney(plan.listPrice!),
                    style: TextStyle(
                      color: subdued,
                      decoration: TextDecoration.lineThrough,
                    ),
                  ),
                ),
            ],
          ),
          if (plan.hasDiscount) ...[
            const SizedBox(height: 4),
            Text(
              l10n.planDiscount('${plan.discountPercent}'),
              style: TextStyle(
                color: featured ? palette.pasupu : palette.success,
                fontWeight: FontWeight.w700,
              ),
            ),
          ],
          const SizedBox(height: 4),
          Text(_length(l10n), style: TextStyle(color: subdued)),
          if (monthly != null)
            Text(
              l10n.planPerMonth(formatPlanMoney(monthly)),
              style: TextStyle(color: subdued, fontSize: 12.5),
            ),
          const SizedBox(height: 16),
          Text(
            l10n.planIncludes,
            style: TextStyle(
              color: onCard,
              fontWeight: FontWeight.w700,
              fontSize: 14,
            ),
          ),
          const SizedBox(height: 8),
          for (final line in planBenefitLines(plan).where(
            (l) =>
                contactsAllowed ||
                (l.kind != PlanBenefit.contactsUnlimited &&
                    l.kind != PlanBenefit.contactsLimited &&
                    l.kind != PlanBenefit.contactsNone),
          ))
            Padding(
              padding: const EdgeInsets.only(bottom: 6),
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Icon(
                    line.included
                        ? PhosphorIconsFill.checkCircle
                        : PhosphorIconsBold.minusCircle,
                    size: 18,
                    color: line.included
                        ? (featured ? palette.pasupu : palette.success)
                        : subdued.withValues(alpha: 0.6),
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Text(
                      _benefitText(l10n, line),
                      style: TextStyle(
                        color: line.included ? onCard : subdued,
                        height: 1.25,
                      ),
                    ),
                  ),
                ],
              ),
            ),
          if (current) ...[
            const SizedBox(height: 6),
            Row(
              children: [
                Icon(
                  PhosphorIconsFill.sealCheck,
                  size: 18,
                  color: featured ? palette.pasupu : palette.kumkum,
                ),
                const SizedBox(width: 6),
                Text(
                  l10n.planCurrent,
                  style: TextStyle(color: onCard, fontWeight: FontWeight.w700),
                ),
              ],
            ),
          ],
          if (!viewOnly) ...[
            const SizedBox(height: 16),
            if (featured)
              FilledButton(
                style: FilledButton.styleFrom(
                  backgroundColor: Colors.white,
                  foregroundColor: AppColors.kumkumDark,
                ),
                onPressed: disabled ? null : onSubscribe,
                child: Text(l10n.subscriptionSubscribe),
              )
            else
              OutlinedButton(
                onPressed: disabled ? null : onSubscribe,
                child: Text(l10n.subscriptionChoosePlan),
              ),
          ],
        ],
      ),
    );
  }
}

class _Pill extends StatelessWidget {
  const _Pill({
    required this.label,
    required this.background,
    required this.foreground,
  });

  final String label;
  final Color background;
  final Color foreground;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(
        color: background,
        borderRadius: BorderRadius.circular(999),
      ),
      child: Text(
        label.toUpperCase(),
        style: TextStyle(
          color: foreground,
          fontSize: 10,
          fontWeight: FontWeight.w800,
          letterSpacing: AppTypography.eyebrowLetterSpacing,
        ),
      ),
    );
  }
}
