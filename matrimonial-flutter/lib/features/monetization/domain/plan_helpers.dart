import '../../../core/money/money.dart';
import 'monetization.dart';

/// Days a plan counts as one month when it is shown as "3 months" (the customer
/// web app uses the same 30).
const int kPlanDaysPerMonth = 30;

/// One thing a plan includes.
enum PlanBenefit {
  contactsUnlimited,
  contactsLimited,
  contactsNone,
  interestsUnlimited,
  interestsLimited,
  searchFilters,
  highlight,
  manager,

  /// A line the operations team wrote for this plan; shown as written.
  custom,
}

/// A line of "What you get": [included] false draws it muted, as something this
/// plan does not give.
class PlanBenefitLine {
  const PlanBenefitLine(
    this.kind, {
    required this.included,
    this.count,
    this.text,
  });

  final PlanBenefit kind;
  final bool included;

  /// Contact views for [PlanBenefit.contactsLimited].
  final int? count;

  /// The operations team's wording for [PlanBenefit.custom].
  final String? text;
}

/// What a plan includes: each entitlement first, then the team's own lines. The
/// same order and rules as the customer web app.
List<PlanBenefitLine> planBenefitLines(SubscriptionPlan plan) {
  return [
    if (plan.contactViews < 0)
      const PlanBenefitLine(PlanBenefit.contactsUnlimited, included: true)
    else if (plan.contactViews > 0)
      PlanBenefitLine(
        PlanBenefit.contactsLimited,
        included: true,
        count: plan.contactViews,
      )
    else
      const PlanBenefitLine(PlanBenefit.contactsNone, included: false),
    PlanBenefitLine(
      plan.unlimitedInterests
          ? PlanBenefit.interestsUnlimited
          : PlanBenefit.interestsLimited,
      included: plan.unlimitedInterests,
    ),
    PlanBenefitLine(
      PlanBenefit.searchFilters,
      included: plan.premiumSearchFilters,
    ),
    PlanBenefitLine(PlanBenefit.highlight, included: plan.profileHighlight),
    PlanBenefitLine(PlanBenefit.manager, included: plan.relationshipManager),
    for (final text in plan.benefits)
      if (text.trim().isNotEmpty)
        PlanBenefitLine(PlanBenefit.custom, included: true, text: text.trim()),
  ];
}

/// The plan length in whole months when it is one, else null (shown in days).
int? wholeMonths(int durationDays) {
  if (durationDays < kPlanDaysPerMonth ||
      durationDays % kPlanDaysPerMonth != 0) {
    return null;
  }
  return durationDays ~/ kPlanDaysPerMonth;
}

/// What the plan costs per month, to compare plans of different lengths; null
/// for a plan of a month or less.
Money? pricePerMonth(SubscriptionPlan plan) {
  final months = plan.durationDays / kPlanDaysPerMonth;
  return months > 1 ? Money.of(plan.price.value / months, plan.price.code) : null;
}

/// "INR 3500" / "INR 99.50": no decimals for a whole amount, otherwise the
/// currency's own decimal places (JPY 0, KWD 3).
String formatPlanMoney(Money amount) => amount.value == amount.value.roundToDouble()
    ? '${amount.code} ${amount.value.toStringAsFixed(0)}'
    : '${amount.code} ${amount.value.toStringAsFixed(Money.decimalsFor(amount.code))}';
