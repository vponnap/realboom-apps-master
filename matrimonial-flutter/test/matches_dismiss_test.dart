import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/l10n/generated/app_localizations.dart';
import 'package:pasupu_kunkuma_matrimony/core/network/paged_result.dart';
import 'package:pasupu_kunkuma_matrimony/core/theme/app_theme.dart';
import 'package:pasupu_kunkuma_matrimony/features/matches/presentation/screens/matches_screen.dart';
import 'package:pasupu_kunkuma_matrimony/features/profile/domain/profile_enums.dart';
import 'package:pasupu_kunkuma_matrimony/features/search/data/search_repository.dart';
import 'package:pasupu_kunkuma_matrimony/features/search/domain/search_models.dart';

/// Stands in for the real HTTP repository. `dismissSuggestion` succeeds the way
/// the server actually does (the reported bug had a 204 on the wire), so what is
/// under test is purely what the UI does afterwards.
class _FakeSearchRepository implements SearchRepository {
  _FakeSearchRepository(this._matches);

  final List<MatchResult> _matches;
  final List<String> dismissed = [];

  @override
  Future<List<MatchResult>> getMatches() async => List.of(_matches);

  @override
  Future<void> dismissSuggestion(String profileId) async {
    dismissed.add(profileId);
  }

  final List<String> restored = [];

  @override
  Future<void> restoreSuggestion(String profileId) async {
    restored.add(profileId);
  }

  @override
  Future<PagedResult<SearchResult>> search(
    SearchFilters filters, {
    required int page,
    required int size,
  }) => throw UnimplementedError();
}

MatchResult _match(String id, String name) => MatchResult(
  profileId: id,
  fullName: name,
  gender: Gender.female,
  age: 29,
  score: 0.8,
  city: 'Hyderabad',
  state: 'Telangana',
  community: 'Reddy',
);

void main() {
  testWidgets('dismissing a match removes its card from the grid', (
    tester,
  ) async {
    final repository = _FakeSearchRepository([
      _match('p1', 'Keerthi Agarwal'),
      _match('p2', 'Swathi Chowdary'),
    ]);

    await tester.pumpWidget(
      ProviderScope(
        overrides: [searchRepositoryProvider.overrideWithValue(repository)],
        child: MaterialApp(
          theme: AppTheme.light(),
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          home: const MatchesScreen(),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('Keerthi Agarwal, 29'), findsOneWidget);
    expect(find.text('Swathi Chowdary, 29'), findsOneWidget);

    // The dismiss button on the first card.
    await tester.tap(find.byType(InkWell).first);
    await tester.pumpAndSettle();

    expect(repository.dismissed, ['p1']);
    expect(find.text('Keerthi Agarwal, 29'), findsNothing);
    expect(find.text('Swathi Chowdary, 29'), findsOneWidget);
    // The failure branch must not have been taken - a disposed notifier used to
    // make this throw before either snackbar was reached.
    expect(find.textContaining('Could not remove'), findsNothing);
    expect(find.textContaining('removed from your matches'), findsOneWidget);
  });

  testWidgets('the confirmation snackbar times out and can be closed', (
    tester,
  ) async {
    final repository = _FakeSearchRepository([_match('p1', 'Keerthi Agarwal')]);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [searchRepositoryProvider.overrideWithValue(repository)],
        child: MaterialApp(
          theme: AppTheme.light(),
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          home: const MatchesScreen(),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byType(InkWell).first);
    await tester.pumpAndSettle();

    final snackBar = find.textContaining('removed from your matches');
    expect(snackBar, findsOneWidget);

    // A SnackBar defaults `persist` to `action != null`, so an Undo action alone
    // used to pin this on screen forever with no way off it but Undo itself.
    await tester.pump(const Duration(seconds: 10));
    await tester.pump(const Duration(seconds: 1));
    expect(
      snackBar,
      findsNothing,
      reason: 'snackbar must time out despite having an Undo action',
    );
  });

  testWidgets('the close icon dismisses the confirmation immediately', (
    tester,
  ) async {
    final repository = _FakeSearchRepository([_match('p1', 'Keerthi Agarwal')]);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [searchRepositoryProvider.overrideWithValue(repository)],
        child: MaterialApp(
          theme: AppTheme.light(),
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          home: const MatchesScreen(),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byType(InkWell).first);
    await tester.pumpAndSettle();

    // Closing must not be the same gesture as undoing - both affordances exist.
    expect(find.text('Undo'), findsOneWidget);
    await tester.tap(find.byIcon(Icons.close));
    await tester.pumpAndSettle();

    expect(find.textContaining('removed from your matches'), findsNothing);
    // Closing the confirmation must not resurrect the card.
    expect(find.text('Keerthi Agarwal, 29'), findsNothing);
    expect(repository.restored, isEmpty);
  });

  testWidgets('Undo still works after leaving the matches screen', (
    tester,
  ) async {
    final repository = _FakeSearchRepository([_match('p1', 'Keerthi Agarwal')]);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [searchRepositoryProvider.overrideWithValue(repository)],
        child: MaterialApp(
          theme: AppTheme.light(),
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          home: Builder(
            builder: (context) => Scaffold(
              body: Center(
                child: ElevatedButton(
                  onPressed: () => Navigator.of(context).push(
                    MaterialPageRoute(builder: (_) => const MatchesScreen()),
                  ),
                  child: const Text('open'),
                ),
              ),
            ),
          ),
        ),
      ),
    );
    await tester.tap(find.text('open'));
    await tester.pumpAndSettle();
    await tester.tap(find.byType(InkWell).first);
    await tester.pumpAndSettle();

    // The snackbar is owned by the app-level ScaffoldMessenger, so it outlives
    // this route - which is exactly the state a customer lands in by tapping
    // back straight after dismissing. Undo has to still reach the server; it
    // used to throw on the unmounted widget's ref and do nothing at all.
    Navigator.of(tester.element(find.text('Undo'))).pop();
    await tester.pumpAndSettle();
    expect(find.text('Undo'), findsOneWidget);

    await tester.tap(find.text('Undo'));
    await tester.pumpAndSettle();
    expect(repository.restored, ['p1']);
  });
}
