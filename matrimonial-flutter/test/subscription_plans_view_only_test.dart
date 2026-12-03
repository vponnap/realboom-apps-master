import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/money/money.dart';
import 'package:pasupu_kunkuma_matrimony/core/theme/app_theme.dart';
import 'package:pasupu_kunkuma_matrimony/features/monetization/domain/monetization.dart';
import 'package:pasupu_kunkuma_matrimony/features/monetization/presentation/screens/subscription_plans_screen.dart';
import 'package:pasupu_kunkuma_matrimony/features/monetization/providers/feature_flags_provider.dart';
import 'package:pasupu_kunkuma_matrimony/features/monetization/providers/monetization_providers.dart';
import 'package:pasupu_kunkuma_matrimony/l10n/generated/app_localizations.dart';

const _gold = SubscriptionPlan(
  id: 'p1',
  name: 'Gold',
  durationDays: 90,
  price: Money('INR', 999),
  active: true,
);

Widget _screen({required bool onlinePayments}) => ProviderScope(
  overrides: [
    onlinePaymentsEnabledProvider.overrideWith((ref) async => onlinePayments),
    subscriptionPlansProvider.overrideWith((ref) async => [_gold]),
    mySubscriptionProvider.overrideWith((ref) async => null),
    planHistoryProvider.overrideWith((ref) async => const []),
  ],
  child: MaterialApp(
    theme: AppTheme.light(),
    localizationsDelegates: AppLocalizations.localizationsDelegates,
    supportedLocales: AppLocalizations.supportedLocales,
    home: const SubscriptionPlansScreen(),
  ),
);

void main() {
  testWidgets('online payments off: the plans are listed without buy buttons', (
    tester,
  ) async {
    await tester.pumpWidget(_screen(onlinePayments: false));
    await tester.pumpAndSettle();
    final l10n = AppLocalizations.of(
      tester.element(find.byType(SubscriptionPlansScreen)),
    );

    expect(find.text('Gold'), findsOneWidget);
    expect(find.text(l10n.onlinePaymentsOffTitle), findsOneWidget);
    expect(find.text(l10n.subscriptionSubscribe), findsNothing);
    expect(find.text(l10n.subscriptionChoosePlan), findsNothing);
  });

  testWidgets('online payments on: the plan can be bought', (tester) async {
    await tester.pumpWidget(_screen(onlinePayments: true));
    await tester.pumpAndSettle();
    final l10n = AppLocalizations.of(
      tester.element(find.byType(SubscriptionPlansScreen)),
    );

    expect(find.text('Gold'), findsOneWidget);
    expect(find.text(l10n.onlinePaymentsOffTitle), findsNothing);
    expect(find.text(l10n.subscriptionSubscribe), findsOneWidget);
  });
}
