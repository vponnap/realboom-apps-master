import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/l10n/generated/app_localizations.dart';
import 'package:pasupu_kunkuma_matrimony/core/theme/app_theme.dart';
import 'package:pasupu_kunkuma_matrimony/features/home/domain/journey_step.dart';
import 'package:pasupu_kunkuma_matrimony/features/home/presentation/widgets/journey_card.dart';

/// The eyebrow only exists on the full-height variant, so it is the cleanest
/// way to tell the two apart without asserting on pixel heights.
const _eyebrow = 'YOUR NEXT STEP';

/// Scrollable, not a bare Scaffold body: the card lives in a sliver list in the
/// real app, so it must be measured with unbounded height. A tight-height
/// parent makes its Column fill the screen and every variant measure the same.
Future<void> _pump(WidgetTester tester, JourneyStep step) => tester.pumpWidget(
  MaterialApp(
    theme: AppTheme.light(),
    localizationsDelegates: AppLocalizations.localizationsDelegates,
    supportedLocales: AppLocalizations.supportedLocales,
    home: Scaffold(
      body: SingleChildScrollView(child: JourneyCard(step: step)),
    ),
  ),
);

JourneyStep _step(JourneyStage stage) => JourneyStep(
  stage: stage,
  title: 'Title here',
  message: 'A message that explains the step.',
  actionLabel: 'Do the thing',
  route: '/search',
);

void main() {
  /// Nothing to do should not occupy the same space as something to do.
  testWidgets('the idle state renders the compact variant', (tester) async {
    await _pump(tester, _step(JourneyStage.browsing));

    expect(find.text(_eyebrow), findsNothing);
    expect(find.text('Title here'), findsOneWidget);
    // The body copy is dropped in the compact variant — the title carries it.
    expect(find.text('A message that explains the step.'), findsNothing);
  });

  testWidgets('an actionable state keeps the full card', (tester) async {
    await _pump(tester, _step(JourneyStage.replyToInterests));

    expect(find.text(_eyebrow), findsOneWidget);
    expect(find.text('A message that explains the step.'), findsOneWidget);
    expect(find.text('Do the thing'), findsOneWidget);
  });

  testWidgets('the compact variant is materially shorter', (tester) async {
    await _pump(tester, _step(JourneyStage.browsing));
    final compact = tester.getSize(find.byType(JourneyCard)).height;

    await _pump(tester, _step(JourneyStage.replyToInterests));
    final full = tester.getSize(find.byType(JourneyCard)).height;

    expect(compact, lessThan(full * 0.7));
  });

  /// Every stage must render — a missing icon mapping would throw here.
  testWidgets('every stage renders', (tester) async {
    for (final stage in JourneyStage.values) {
      await _pump(tester, _step(stage));
      expect(find.text('Title here'), findsOneWidget);
    }
  });
}
