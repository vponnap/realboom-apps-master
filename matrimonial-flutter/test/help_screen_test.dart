import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/theme/app_theme.dart';
import 'package:pasupu_kunkuma_matrimony/features/help/presentation/screens/help.helpers.dart';
import 'package:pasupu_kunkuma_matrimony/features/help/presentation/screens/help_screen.dart';
import 'package:pasupu_kunkuma_matrimony/l10n/generated/app_localizations.dart';

Widget _app(Widget home, {Locale locale = const Locale('en')}) => ProviderScope(
  child: MaterialApp(
    theme: AppTheme.light(),
    locale: locale,
    localizationsDelegates: AppLocalizations.localizationsDelegates,
    supportedLocales: AppLocalizations.supportedLocales,
    home: home,
  ),
);

void main() {
  testWidgets('lists the seven common questions and opens an answer', (
    tester,
  ) async {
    await tester.pumpWidget(_app(const HelpScreen()));
    final l10n = AppLocalizations.of(tester.element(find.byType(HelpScreen)));

    expect(faqItems(l10n), hasLength(7));
    expect(find.text(l10n.helpFaqInterestQuestion), findsOneWidget);
    expect(find.text(l10n.helpFaqInterestAnswer), findsNothing);

    await tester.tap(find.text(l10n.helpFaqInterestQuestion));
    await tester.pumpAndSettle();
    expect(find.text(l10n.helpFaqInterestAnswer), findsOneWidget);
  });

  testWidgets('without a configured web address the policy links are replaced '
      'by a note', (tester) async {
    await tester.pumpWidget(_app(const HelpScreen()));
    final l10n = AppLocalizations.of(tester.element(find.byType(HelpScreen)));
    await tester.drag(find.byType(ListView), const Offset(0, -2000));
    await tester.pumpAndSettle();

    expect(find.text(l10n.helpPoliciesUnavailable), findsOneWidget);
    expect(find.text(l10n.helpTermsLink), findsNothing);
  });

  testWidgets('shows the Hindi text when the app is in Hindi', (tester) async {
    await tester.pumpWidget(
      _app(const HelpScreen(), locale: const Locale('hi')),
    );
    final l10n = AppLocalizations.of(tester.element(find.byType(HelpScreen)));
    expect(l10n.helpTitle, isNot('Help & support'));
    expect(find.text(l10n.helpTitle), findsWidgets);
  });
}
