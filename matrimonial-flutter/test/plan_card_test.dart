import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/money/money.dart';
import 'package:pasupu_kunkuma_matrimony/core/theme/app_theme.dart';
import 'package:pasupu_kunkuma_matrimony/features/monetization/domain/monetization.dart';
import 'package:pasupu_kunkuma_matrimony/features/monetization/domain/plan_helpers.dart';
import 'package:pasupu_kunkuma_matrimony/features/monetization/presentation/widgets/plan_card.dart';
import 'package:pasupu_kunkuma_matrimony/l10n/generated/app_localizations.dart';

SubscriptionPlan _plan({
  int days = 90,
  double price = 3500,
  int contactViews = 35,
  bool unlimitedInterests = true,
  bool filters = true,
  bool highlight = false,
  bool manager = false,
  List<String> benefits = const [],
  double? listPrice = 5000,
  int? discount = 30,
  String? tier = 'SILVER',
  String? tagline = 'Best for seekers',
  bool recommended = true,
}) => SubscriptionPlan(
  id: 'p1',
  name: 'Beginner',
  durationDays: days,
  price: Money('INR', price),
  active: true,
  tier: tier,
  tagline: tagline,
  benefits: benefits,
  contactViews: contactViews,
  unlimitedInterests: unlimitedInterests,
  premiumSearchFilters: filters,
  profileHighlight: highlight,
  relationshipManager: manager,
  recommended: recommended,
  listPrice: listPrice == null ? null : Money('INR', listPrice),
  discountPercent: discount,
);

Widget _card(
  SubscriptionPlan plan, {
  bool featured = false,
  bool current = false,
  bool viewOnly = false,
}) => ProviderScope(
  child: MaterialApp(
  theme: AppTheme.light(),
  localizationsDelegates: AppLocalizations.localizationsDelegates,
  supportedLocales: AppLocalizations.supportedLocales,
  home: Scaffold(
    body: SingleChildScrollView(
      child: PlanCard(
        plan: plan,
        featured: featured,
        current: current,
        viewOnly: viewOnly,
        disabled: false,
        onSubscribe: () {},
      ),
    ),
  ),
  ),
);

AppLocalizations _l10n(WidgetTester tester) =>
    AppLocalizations.of(tester.element(find.byType(PlanCard)));

void main() {
  group('plan helpers', () {
    test('lists each entitlement, then the own lines of the team', () {
      final lines = planBenefitLines(
        _plan(highlight: true, benefits: ['Free photo shoot', '  ']),
      );
      expect(lines.map((l) => l.kind), [
        PlanBenefit.contactsLimited,
        PlanBenefit.interestsUnlimited,
        PlanBenefit.searchFilters,
        PlanBenefit.highlight,
        PlanBenefit.manager,
        PlanBenefit.custom,
      ]);
      expect(lines.first.count, 35);
      expect(lines.last.text, 'Free photo shoot');
      expect(lines[4].included, isFalse);
    });

    test('contact views: unlimited, none, or a cap', () {
      expect(
        planBenefitLines(_plan(contactViews: -1)).first.kind,
        PlanBenefit.contactsUnlimited,
      );
      final none = planBenefitLines(_plan(contactViews: 0)).first;
      expect(none.kind, PlanBenefit.contactsNone);
      expect(none.included, isFalse);
    });

    test('limited interests are shown as not included', () {
      final line = planBenefitLines(_plan(unlimitedInterests: false))[1];
      expect(line.kind, PlanBenefit.interestsLimited);
      expect(line.included, isFalse);
    });

    test('a length is months only when it is a whole number of them', () {
      expect(wholeMonths(30), 1);
      expect(wholeMonths(90), 3);
      expect(wholeMonths(45), isNull);
      expect(wholeMonths(10), isNull);
    });

    test('price per month only for a plan longer than a month', () {
      expect(pricePerMonth(_plan(days: 90, price: 3000)), const Money('INR', 1000));
      expect(pricePerMonth(_plan(days: 90)), const Money('INR', 1166.67));
      expect(pricePerMonth(_plan(days: 30)), isNull);
    });

    test('money drops decimals for a whole amount', () {
      expect(formatPlanMoney(const Money('INR', 3500)), 'INR 3500');
      expect(formatPlanMoney(const Money('INR', 99.5)), 'INR 99.50');
      expect(formatPlanMoney(const Money('KWD', 1.5)), 'KWD 1.500');
    });
  });

  group('SubscriptionPlan.fromJson', () {
    test('reads everything the server sends', () {
      final plan = SubscriptionPlan.fromJson({
        'id': 'x',
        'name': 'Gold',
        'durationDays': 180,
        'price': {'code': 'INR', 'value': 7000},
        'active': true,
        'tier': 'GOLD',
        'tagline': 'Popular',
        'benefits': ['A', null, 'B'],
        'contactViews': -1,
        'unlimitedInterests': true,
        'premiumSearchFilters': true,
        'profileHighlight': true,
        'relationshipManager': true,
        'recommended': true,
        'listPrice': {'code': 'INR', 'value': 9000},
        'discountPercent': 22,
      });
      expect(plan.tier, 'GOLD');
      expect(plan.benefits, ['A', 'B']);
      expect(plan.contactViews, -1);
      expect(plan.relationshipManager, isTrue);
      expect(plan.recommended, isTrue);
      expect(plan.hasDiscount, isTrue);
      expect(plan.price, const Money('INR', 7000));
      expect(plan.listPrice, const Money('INR', 9000));
      expect(plan.currency, 'INR');
    });

    test('an older answer with only the basics still parses', () {
      final plan = SubscriptionPlan.fromJson({
        'id': 'x',
        'name': 'Basic',
        'durationDays': 30,
        'price': 100,
      });
      expect(plan.price, const Money('INR', 100), reason: 'legacy number');
      expect(plan.benefits, isEmpty);
      expect(plan.contactViews, 0);
      expect(plan.recommended, isFalse);
      expect(plan.hasDiscount, isFalse);
    });

    test('a list price that is not higher is not a discount', () {
      expect(_plan(listPrice: 3500, discount: 30).hasDiscount, isFalse);
      expect(_plan(listPrice: 5000, discount: 0).hasDiscount, isFalse);
    });
  });

  group('PlanCard', () {
    testWidgets(
      'shows the tier, tagline, price, discount, length and benefits',
      (tester) async {
        await tester.pumpWidget(_card(_plan(highlight: true)));
        final l10n = _l10n(tester);

        expect(find.text('Beginner'), findsOneWidget);
        expect(find.text(l10n.planTierSilver.toUpperCase()), findsOneWidget);
        expect(find.text('Best for seekers'), findsOneWidget);
        expect(find.text('INR 3500'), findsOneWidget);
        expect(find.text('INR 5000'), findsOneWidget);
        expect(find.text(l10n.planDiscount('30')), findsOneWidget);
        expect(find.text(l10n.planDurationMonths(3)), findsOneWidget);
        expect(find.text(l10n.planPerMonth('INR 1166.67')), findsOneWidget);
        expect(find.text(l10n.planIncludes), findsOneWidget);
        expect(find.text(l10n.planBenefitContactsLimited(35)), findsOneWidget);
        expect(find.text(l10n.planBenefitInterestsUnlimited), findsOneWidget);
        expect(find.text(l10n.planBenefitSearchFilters), findsOneWidget);
        expect(find.text(l10n.planBenefitHighlight), findsOneWidget);
        expect(find.text(l10n.planBenefitManager), findsOneWidget);
        expect(find.text(l10n.planRecommended.toUpperCase()), findsOneWidget);
      },
    );

    testWidgets('a plan with nothing optional shows only what it has', (
      tester,
    ) async {
      await tester.pumpWidget(
        _card(
          _plan(
            tier: null,
            tagline: null,
            listPrice: null,
            discount: null,
            recommended: false,
          ),
        ),
      );
      final l10n = _l10n(tester);

      expect(find.text(l10n.planRecommended.toUpperCase()), findsNothing);
      expect(find.text(l10n.planDiscount('30')), findsNothing);
      expect(find.text('INR 5000'), findsNothing);
    });

    testWidgets('marks the plan the member has', (tester) async {
      await tester.pumpWidget(_card(_plan(), current: true));
      expect(find.text(_l10n(tester).planCurrent), findsOneWidget);
    });

    testWidgets('has a buy button unless the plans are view-only', (
      tester,
    ) async {
      await tester.pumpWidget(_card(_plan()));
      final l10n = _l10n(tester);
      expect(find.text(l10n.subscriptionChoosePlan), findsOneWidget);

      await tester.pumpWidget(_card(_plan(), viewOnly: true));
      expect(find.text(l10n.subscriptionChoosePlan), findsNothing);
      expect(find.text(l10n.subscriptionSubscribe), findsNothing);
    });

    testWidgets('the featured card has the light call to action', (
      tester,
    ) async {
      await tester.pumpWidget(_card(_plan(), featured: true));
      expect(find.text(_l10n(tester).subscriptionSubscribe), findsOneWidget);
    });
  });
}
