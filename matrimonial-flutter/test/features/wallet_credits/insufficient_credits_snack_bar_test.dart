import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:pasupu_kunkuma_matrimony/core/network/api_exception.dart';
import 'package:pasupu_kunkuma_matrimony/core/router/route_names.dart';
import 'package:pasupu_kunkuma_matrimony/features/wallet_credits/presentation/widgets/insufficient_credits_snack_bar.dart';
import 'package:pasupu_kunkuma_matrimony/l10n/generated/app_localizations.dart';

final AppLocalizations _en = lookupAppLocalizations(const Locale('en'));

const _insufficient = ApiException(
  status: 402,
  errorCode: ApiErrorCodes.insufficientCredits,
  message: 'Insufficient credits',
);

Widget _host(Object error) {
  final router = GoRouter(
    routes: [
      GoRoute(
        path: '/',
        builder: (context, _) => Scaffold(
          body: Builder(
            builder: (context) => TextButton(
              onPressed: () {
                if (isInsufficientCredits(error)) {
                  showInsufficientCreditsSnackBar(context);
                }
              },
              child: const Text('act'),
            ),
          ),
        ),
      ),
      GoRoute(
        path: RouteNames.walletCredits,
        builder: (_, _) => const Scaffold(body: Text('wallet screen')),
      ),
    ],
  );
  return MaterialApp.router(
    routerConfig: router,
    localizationsDelegates: AppLocalizations.localizationsDelegates,
    supportedLocales: AppLocalizations.supportedLocales,
  );
}

void main() {
  test('only INSUFFICIENT_CREDITS counts as a short wallet', () {
    expect(isInsufficientCredits(_insufficient), isTrue);
    expect(
      isInsufficientCredits(
        const ApiException(status: 400, errorCode: 'OTHER', message: 'x'),
      ),
      isFalse,
    );
    expect(isInsufficientCredits(StateError('x')), isFalse);
    expect(isInsufficientCredits(null), isFalse);
  });

  testWidgets('a short wallet explains itself and opens the credits screen', (
    tester,
  ) async {
    await tester.pumpWidget(_host(_insufficient));
    await tester.tap(find.text('act'));
    await tester.pump(); // schedule the snack bar
    await tester.pump(const Duration(milliseconds: 750)); // let it slide in

    expect(find.text(_en.insufficientCreditsMessage), findsOneWidget);
    expect(
      _en.insufficientCreditsMessage,
      'Not enough RealBoom credits. Contact your agent to add credits.',
    );

    await tester.tap(find.text(_en.walletCreditsViewDetails));
    await tester.pumpAndSettle();

    expect(find.text('wallet screen'), findsOneWidget);
  });
}
