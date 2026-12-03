import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/storage/bank_details_store.dart';
import 'package:rider_driverapp/core/theme/app_theme.dart';
import 'package:rider_driverapp/features/profile/data/payout_account_repository.dart';
import 'package:rider_driverapp/features/profile/presentation/upi_id_constants.dart';
import 'package:rider_driverapp/features/profile/presentation/widgets/upi_id_card.dart';

class _Repo extends Fake implements PayoutAccountRepository {
  _Repo(this.account);

  PayoutAccount? account;
  final List<(String?, PayoutAccount?, BankDetails?)> saves = [];

  @override
  Future<PayoutAccount?> fetch(String driverId) async => account;

  @override
  Future<PayoutAccount?> saveUpiId(String driverId,
      {required String? upiId, PayoutAccount? current, BankDetails? device}) async {
    saves.add((upiId, current, device));
    if (current == null && (device == null || device.accountNumber.isEmpty)) {
      throw StateError('no account');
    }
    return account = PayoutAccount(
        accountHolderName: 'Ravi Kumar', accountNumberMasked: 'XXXXX6789', ifscCode: 'HDFC0001234', upiId: upiId);
  }
}

class _Store extends Fake implements BankDetailsStore {
  _Store([this.details = const BankDetails()]);

  final BankDetails details;

  @override
  Future<BankDetails> load() async => details;
}

const _account = PayoutAccount(
    accountHolderName: 'Ravi Kumar', accountNumberMasked: 'XXXXX6789', ifscCode: 'HDFC0001234', upiId: 'ravi@okhdfc');

Future<void> _pump(WidgetTester tester, _Repo repo, [_Store? store]) async {
  await tester.pumpWidget(ProviderScope(
    overrides: [
      payoutAccountRepositoryProvider.overrideWithValue(repo),
      bankDetailsStoreProvider.overrideWithValue(store ?? _Store()),
    ],
    child: MaterialApp(theme: AppTheme.light(), home: const Scaffold(body: UpiIdCard(driverId: 'd1'))),
  ));
  await tester.pumpAndSettle();
}

Future<void> _type(WidgetTester tester, String value) async {
  await tester.tap(find.byKey(const ValueKey(UpiIdKeys.edit)));
  await tester.pumpAndSettle();
  await tester.enterText(find.byKey(const ValueKey(UpiIdKeys.field)), value);
  await tester.tap(find.byKey(const ValueKey(UpiIdKeys.save)));
  await tester.pumpAndSettle();
}

void main() {
  testWidgets('shows the saved UPI ID', (tester) async {
    await _pump(tester, _Repo(_account));
    expect(find.text('ravi@okhdfc'), findsOneWidget);
    expect(find.text(UpiIdStrings.edit), findsOneWidget);
  });

  testWidgets('a malformed UPI ID is refused in the form and nothing is saved', (tester) async {
    final repo = _Repo(_account);
    await _pump(tester, repo);

    await _type(tester, 'ravi@');

    expect(find.text(UpiIdStrings.invalid), findsOneWidget);
    expect(repo.saves, isEmpty);
  });

  testWidgets('a valid UPI ID is saved lower-cased onto the existing account (no account number sent)',
      (tester) async {
    final repo = _Repo(_account);
    await _pump(tester, repo);

    await _type(tester, '  Ravi.K@OkAxis ');

    expect(repo.saves.single.$1, 'ravi.k@okaxis');
    expect(repo.saves.single.$2, isNotNull);
    expect(find.text('ravi.k@okaxis'), findsOneWidget);
    expect(find.text(UpiIdStrings.saved), findsOneWidget);
  });

  testWidgets('an empty value clears the UPI ID', (tester) async {
    final repo = _Repo(_account);
    await _pump(tester, repo);

    await _type(tester, '');

    expect(repo.saves.single.$1, isNull);
    expect(find.text(UpiIdStrings.notSet), findsOneWidget);
  });

  testWidgets('without any bank account the driver is told to add one first', (tester) async {
    final repo = _Repo(null);
    await _pump(tester, repo);
    expect(find.text(UpiIdStrings.notSet), findsOneWidget);

    await _type(tester, 'ravi@okaxis');

    expect(find.text(UpiIdStrings.needsBankAccount), findsOneWidget);
  });

  testWidgets('without a profile account the device copy of the bank details creates it', (tester) async {
    final repo = _Repo(null);
    await _pump(
        tester,
        repo,
        _Store(const BankDetails(
            accountHolderName: 'Ravi Kumar', accountNumber: '123456789', ifscCode: 'HDFC0001234', bankName: 'HDFC')));

    await _type(tester, 'ravi@okaxis');

    expect(repo.saves.single.$3?.accountNumber, '123456789');
    expect(find.text('ravi@okaxis'), findsOneWidget);
  });
}
