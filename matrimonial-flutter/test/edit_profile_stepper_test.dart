import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/l10n/generated/app_localizations.dart';
import 'package:pasupu_kunkuma_matrimony/core/theme/app_theme.dart';
import 'package:pasupu_kunkuma_matrimony/features/profile/domain/profile.dart';
import 'package:pasupu_kunkuma_matrimony/features/profile/domain/profile_enums.dart';
import 'package:pasupu_kunkuma_matrimony/features/profile/presentation/screens/edit_profile_screen.dart';
import 'package:pasupu_kunkuma_matrimony/features/profile/providers/my_profile_provider.dart';

final _profile = MyProfile(
  id: 'p1',
  fullName: 'Alice',
  gender: Gender.female,
  dateOfBirth: DateTime.utc(1996, 5, 20),
  maritalStatus: MaritalStatus.neverMarried,
  photoIds: const [],
  reviewStatus: ReviewStatus.approved,
  referralCode: 'ABC',
  completionPercentage: 50,
);

class _Fake extends MyProfileController {
  @override
  Future<MyProfile?> build() async => _profile;
}

Future<void> _pump(WidgetTester tester, {int step = 0}) async {
  await tester.pumpWidget(
    ProviderScope(
      overrides: [myProfileControllerProvider.overrideWith(_Fake.new)],
      child: MaterialApp(
        theme: AppTheme.light(),
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        supportedLocales: AppLocalizations.supportedLocales,
        home: EditProfileScreen(existing: _profile, initialStep: step),
      ),
    ),
  );
  await tester.pump();
}

void main() {
  /// This screen once threw during layout and rendered nothing at all: a
  /// height-only SizedBox handed OutlinedButton w=Infinity. A blank screen is
  /// indistinguishable from a broken route, so the plain "does it lay out"
  /// case earns a test of its own.
  testWidgets('lays out without a constraints violation', (tester) async {
    await _pump(tester);
    expect(tester.takeException(), isNull);
    expect(find.text('STEP 1 OF 6'), findsOneWidget);
  });

  testWidgets('opens on the step it was asked for', (tester) async {
    await _pump(tester, step: 3);
    expect(tester.takeException(), isNull);
    expect(find.text('STEP 4 OF 6'), findsOneWidget);
  });

  /// A section pencil can pass any index; an out-of-range one must clamp
  /// rather than crash the PageView.
  testWidgets('clamps an out-of-range starting step', (tester) async {
    await _pump(tester, step: 99);
    expect(tester.takeException(), isNull);
    expect(find.text('STEP 6 OF 6'), findsOneWidget);
  });

  // Each of these pumps once: re-pumping the same widget type updates it in
  // place, and initialStep is read in a `late` initialiser that does not re-run
  // — so a second pump would silently keep the first step.
  testWidgets('an earlier step offers Continue', (tester) async {
    await _pump(tester);
    expect(find.text('Continue'), findsOneWidget);
    expect(find.text('Save Changes'), findsNothing);
  });

  testWidgets('the last step offers Save Changes', (tester) async {
    await _pump(tester, step: 5);
    expect(find.text('Save Changes'), findsOneWidget);
    expect(find.text('Continue'), findsNothing);
  });

  testWidgets('the first step offers Cancel rather than Back', (tester) async {
    await _pump(tester);
    expect(find.text('Cancel'), findsOneWidget);
    expect(find.text('Back'), findsNothing);
  });

  testWidgets('a later step offers Back', (tester) async {
    await _pump(tester, step: 2);
    expect(find.text('Back'), findsOneWidget);
    expect(find.text('Cancel'), findsNothing);
  });
}
