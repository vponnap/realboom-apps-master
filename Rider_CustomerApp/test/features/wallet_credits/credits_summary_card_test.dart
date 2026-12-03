import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_customerapp/core/theme/app_theme.dart';
import 'package:rider_customerapp/features/wallet_credits/domain/wallet_credits_exception.dart';
import 'package:rider_customerapp/features/wallet_credits/domain/wallet_credits_models.dart';
import 'package:rider_customerapp/features/wallet_credits/presentation/widgets/credits_summary_card.dart';
import 'package:rider_customerapp/features/wallet_credits/providers/wallet_credits_providers.dart';
import 'package:rider_customerapp/features/wallet_credits/wallet_credits_constants.dart';

WalletSummary _summary({
  String status = 'ACTIVE',
  num balance = 10000,
  num held = 0,
  bool apps = true,
}) =>
    WalletSummary.fromJson({
      'userId': 'u',
      'accountId': 'a',
      'status': status,
      'balance': {'code': 'INR', 'value': balance},
      'held': {'code': 'INR', 'value': held},
      'perApp': apps
          ? [
              {
                'appCode': 'PASUPU_KUMKUMA_MATRIMONY_APP',
                'totalCredit': {'code': 'INR', 'value': balance},
                'totalDebit': {'code': 'INR', 'value': 0},
              },
            ]
          : [],
    });

Widget _host(Future<WalletSummary> Function() load, {VoidCallback? onOpen}) =>
    ProviderScope(
      overrides: [walletSummaryProvider.overrideWith((ref) => load())],
      child: MaterialApp(
        theme: ThemeData(
          extensions: [
            AppTheme.paletteFor(AppThemeStyle.railConnect, Brightness.light),
          ],
        ),
        home: Scaffold(body: CreditsSummaryCard(onOpen: onOpen ?? () {})),
      ),
    );

void main() {
  testWidgets('loading state', (tester) async {
    final pending = Completer<WalletSummary>();
    await tester.pumpWidget(_host(() => pending.future));
    expect(find.text(WalletCreditsStrings.cardTitle), findsOneWidget);
    expect(find.text(WalletCreditsStrings.loading), findsOneWidget);
    expect(find.byType(CircularProgressIndicator), findsOneWidget);
  });

  testWidgets('data: balance, usable everywhere, no held line, tap opens', (
    tester,
  ) async {
    var opened = 0;
    await tester.pumpWidget(
      _host(() async => _summary(), onOpen: () => opened++),
    );
    await tester.pumpAndSettle();
    expect(find.text('10,000.00'), findsOneWidget);
    expect(find.text(WalletCreditsStrings.usableEverywhere), findsOneWidget);
    expect(find.byKey(const Key('creditsCardHeld')), findsNothing);
    expect(find.byKey(const Key('creditsStatusNotice')), findsNothing);
    await tester.tap(find.byType(CreditsSummaryCard));
    expect(opened, 1);
  });

  testWidgets('held shown when > 0', (tester) async {
    await tester.pumpWidget(_host(() async => _summary(held: 250.5)));
    await tester.pumpAndSettle();
    expect(find.text('${WalletCreditsStrings.held}: 250.50'), findsOneWidget);
  });

  testWidgets('empty: no account yet', (tester) async {
    await tester.pumpWidget(
      _host(() async => _summary(balance: 0, apps: false)),
    );
    await tester.pumpAndSettle();
    expect(find.text('0.00'), findsOneWidget);
    expect(find.text(WalletCreditsStrings.noCreditsYet), findsOneWidget);
  });

  testWidgets('frozen notice', (tester) async {
    await tester.pumpWidget(_host(() async => _summary(status: 'FROZEN')));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('creditsStatusNotice')), findsOneWidget);
    expect(find.text(WalletCreditsStrings.frozenTitle), findsOneWidget);
  });

  testWidgets('unavailable error is retryable and recovers', (tester) async {
    var calls = 0;
    await tester.pumpWidget(
      _host(() async {
        calls++;
        if (calls == 1)
          throw const WalletCreditsException(
            WalletCreditsFailure.unavailable,
            statusCode: 503,
          );
        return _summary();
      }),
    );
    await tester.pumpAndSettle();
    expect(find.text(WalletCreditsStrings.unavailable), findsOneWidget);

    await tester.tap(find.text(WalletCreditsStrings.retry));
    await tester.pumpAndSettle();
    expect(calls, 2);
    expect(find.text('10,000.00'), findsOneWidget);
  });

  testWidgets('other error shows generic message', (tester) async {
    await tester.pumpWidget(
      _host(
        () async =>
            throw const WalletCreditsException(WalletCreditsFailure.forbidden),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text(WalletCreditsStrings.loadFailed), findsOneWidget);
    expect(find.text(WalletCreditsStrings.retry), findsOneWidget);
  });
}
