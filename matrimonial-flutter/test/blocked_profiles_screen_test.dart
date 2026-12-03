import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:pasupu_kunkuma_matrimony/l10n/generated/app_localizations.dart';
import 'package:pasupu_kunkuma_matrimony/core/theme/app_theme.dart';
import 'package:pasupu_kunkuma_matrimony/features/profile/domain/profile.dart';
import 'package:pasupu_kunkuma_matrimony/features/profile/presentation/screens/blocked_profiles_screen.dart';
import 'package:pasupu_kunkuma_matrimony/features/profile/providers/blocked_profiles_provider.dart';

class _FakeBlockedProfilesController extends BlockedProfilesController {
  @override
  Future<List<BlockedProfile>> build() async {
    // Exact payload reported by the user from GET /api/profiles/blocked.
    return [
      BlockedProfile.fromJson({
        'profileId': '6a93fdbdf45cb7470f7546e1',
        'fullName': 'Ananya Sharma',
        'blockedAt': '2026-08-30T10:20:43.222Z',
      }),
    ];
  }
}

void main() {
  testWidgets('BlockedProfilesScreen renders a blocked profile row', (
    tester,
  ) async {
    await initializeDateFormatting();

    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          blockedProfilesControllerProvider.overrideWith(
            _FakeBlockedProfilesController.new,
          ),
        ],
        child: MaterialApp(
          theme: AppTheme.light(),
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          home: const BlockedProfilesScreen(),
        ),
      ),
    );

    await tester.pumpAndSettle();

    expect(find.text('Ananya Sharma'), findsOneWidget);
    expect(find.text('No blocked profiles'), findsNothing);
  });
}
