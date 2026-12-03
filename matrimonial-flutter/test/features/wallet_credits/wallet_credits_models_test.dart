import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/analytics/screen_key_resolver.dart';
import 'package:pasupu_kunkuma_matrimony/core/money/money.dart';
import 'package:pasupu_kunkuma_matrimony/features/wallet_credits/domain/credit_amount.dart';
import 'package:pasupu_kunkuma_matrimony/features/wallet_credits/domain/wallet_credits_models.dart';
import 'package:pasupu_kunkuma_matrimony/features/wallet_credits/wallet_credits_constants.dart';

void main() {
  group('WalletSummary', () {
    test('reads legacy string amounts and parses per-app totals', () {
      final s = WalletSummary.fromJson({
        'userId': 'u-1',
        'accountId': 'a-1',
        'accountNo': 'CW-0001',
        'status': 'ACTIVE',
        'balance': '10000.10',
        'held': '0.00',
        'perApp': [
          {
            'appCode': 'PASUPU_KUMKUMA_MATRIMONY_APP',
            'totalCredit': '12000.00',
            'totalDebit': '1999.90',
            'lastEntryAt': '2026-10-01T08:00:00Z',
          },
          {
            'appCode': 'BESTRIDE_RIDER_APP',
            'totalCredit': '0.00',
            'totalDebit': '0.00',
            'lastEntryAt': null,
          },
        ],
      });
      expect(s.balance, const Money('INR', 10000.10));
      expect(s.held.isZero, isTrue);
      expect(s.hasHeld, isFalse);
      expect(s.isFrozen, isFalse);
      expect(s.perApp, hasLength(2));
      expect(s.perApp.first.totalDebit, const Money('INR', 1999.90));
      expect(s.perApp.first.lastEntryAt, DateTime.utc(2026, 10, 1, 8));
      expect(s.perApp.last.lastEntryAt, isNull);
    });

    test('no account yet: nullable ids, zero balances, empty breakdown', () {
      final s = WalletSummary.fromJson({
        'userId': 'u-2',
        'accountId': null,
        'accountNo': null,
        'status': 'ACTIVE',
        'balance': '0.00',
        'held': '0.00',
        'perApp': [],
      });
      expect(s.accountId, isNull);
      expect(s.accountNo, isNull);
      expect(s.isEmpty, isTrue);
    });

    test('reads the {code, value} amount shape', () {
      final s = WalletSummary.fromJson({
        'userId': 'u',
        'status': 'ACTIVE',
        'balance': {'code': 'INR', 'value': 10000.1},
        'held': {'code': 'INR', 'value': 0.5},
        'perApp': [
          {
            'appCode': 'BESTRIDE_RIDER_APP',
            'totalCredit': {'code': 'INR', 'value': 12000},
            'totalDebit': {'code': 'INR', 'value': 1999.9},
          },
        ],
      });
      expect(s.balance, const Money('INR', 10000.1));
      expect(s.hasHeld, isTrue);
      expect(s.perApp.single.totalCredit.value, 12000);
      expect(CreditAmount.formatMoney(s.balance), '10,000.10');
    });

    test('frozen status and positive held', () {
      final s = WalletSummary.fromJson({
        'userId': 'u',
        'status': 'FROZEN',
        'balance': '5.00',
        'held': '0.50',
      });
      expect(s.isFrozen, isTrue);
      expect(s.hasHeld, isTrue);
      expect(s.perApp, isEmpty);
    });
  });

  test('EntryView parses amounts, nullables and direction', () {
    final e = EntryView.fromJson({
      'entryId': 'e1',
      'journalId': 'j1',
      'journalType': 'AGENT_LOAD',
      'direction': 'CREDIT',
      'amount': '250.00',
      'appCode': 'PASUPU_KUMKUMA_MATRIMONY_APP',
      'balanceAfter': '10250.00',
      'postedAt': '2026-10-12T09:30:00Z',
      'description': null,
      'referenceType': null,
      'referenceId': null,
      'counterpartyUserId': 'agent-9',
      'journalStatus': 'POSTED',
    });
    expect(e.amount, const Money('INR', 250));
    expect(e.balanceAfter, const Money('INR', 10250));
    expect(e.isCredit, isTrue);
    expect(e.isReversed, isFalse);
    expect(e.description, isNull);
    expect(e.counterpartyUserId, 'agent-9');
    expect(e.postedAt, DateTime.utc(2026, 10, 12, 9, 30));
  });

  test('JournalDetail parses lots and allocations', () {
    final j = JournalDetail.fromJson({
      'journalId': 'j2',
      'journalType': 'CONSUME',
      'status': 'REVERSED',
      'appCode': 'BESTRIDE_RIDER_APP',
      'idempotencyKey': 'k',
      'initiatedByUserId': 'svc',
      'initiatedByRole': 'SERVICE',
      'subjectUserId': 'u',
      'referenceType': 'RIDE',
      'referenceId': 'r-1',
      'reversalOfJournalId': null,
      'description': null,
      'correlationId': null,
      'postedAt': '2026-10-12T10:00:00Z',
      'totalAmount': '120.50',
      'replayed': false,
      'entries': [
        {
          'accountId': 'a',
          'accountNo': 'n',
          'accountType': 'CUSTOMER_WALLET',
          'ownerType': 'CUSTOMER',
          'ownerId': 'u',
          'direction': 'DEBIT',
          'amount': '120.50',
          'appCode': 'BESTRIDE_RIDER_APP',
          'balanceAfter': '0.00',
        },
      ],
      'lots': [
        {
          'lotId': 'l1',
          'sourceAppCode': 'PASUPU_KUMKUMA_MATRIMONY_APP',
          'sourceType': 'AGENT_LOAD',
          'sourceAgentId': 'agent-123456',
          'originalAmount': '100.00',
          'remainingAmount': '0.00',
          'createdAt': '2026-10-01T00:00:00Z',
        },
      ],
      'allocations': [
        {
          'lotId': 'l1',
          'sourceAppCode': 'PASUPU_KUMKUMA_MATRIMONY_APP',
          'sourceAgentId': null,
          'amount': '100.00',
          'consumingAppCode': 'BESTRIDE_RIDER_APP',
        },
        {
          'lotId': 'l2',
          'sourceAppCode': 'BESTRIDE_RIDER_APP',
          'sourceAgentId': 'x',
          'amount': '20.50',
          'consumingAppCode': 'BESTRIDE_RIDER_APP',
        },
      ],
    });
    expect(j.isReversed, isTrue);
    expect(j.totalAmount, const Money('INR', 120.5));
    expect(j.entries.single.accountType, 'CUSTOMER_WALLET');
    expect(j.lots.single.sourceAgentId, 'agent-123456');
    expect(j.lots.single.remainingAmount.isZero, isTrue);
    expect(j.allocations, hasLength(2));
    expect(j.allocations.first.sourceAgentId, isNull);
    expect(j.allocations.last.amount, const Money('INR', 20.5));
    expect(j.reversalOfJournalId, isNull);
  });

  test('JournalDetail tolerates missing lists', () {
    final j = JournalDetail.fromJson({
      'journalId': 'j',
      'journalType': 'ADMIN_GRANT',
      'status': 'POSTED',
      'appCode': 'FOOD_DELIVER_APP',
      'totalAmount': '1.00',
    });
    expect(j.entries, isEmpty);
    expect(j.lots, isEmpty);
    expect(j.allocations, isEmpty);
    expect(j.postedAt, isNull);
  });

  test('PageResult parses paging and hasMore', () {
    final p = PageResult.fromJson({
      'content': [
        {'entryId': 'e', 'amount': '1.00'},
      ],
      'page': 0,
      'size': 20,
      'totalElements': 21,
      'totalPages': 2,
    }, EntryView.fromJson);
    expect(p.content.single.amount, const Money('INR', 1));
    expect(p.hasMore, isTrue);
    final last = PageResult.fromJson({
      'content': [],
      'page': 1,
      'size': 20,
      'totalElements': 21,
      'totalPages': 2,
    }, EntryView.fromJson);
    expect(last.hasMore, isFalse);
  });

  group('CreditAmount', () {
    test('formats with Indian grouping without rounding or float drift', () {
      expect(CreditAmount.format('10000.00'), '10,000.00');
      expect(CreditAmount.format('100000.5'), '1,00,000.50');
      expect(CreditAmount.format('12345678.90'), '1,23,45,678.90');
      expect(CreditAmount.format('0.1'), '0.10');
      expect(CreditAmount.format('999.999'), '999.999');
      // beyond double precision: a double would print ...992 or ...994
      expect(
        CreditAmount.format('9007199254740993.01'),
        '9,00,71,99,25,47,40,993.01',
      );
      expect(CreditAmount.format('-5.00'), '-5.00');
      expect(CreditAmount.format('-5.00', unsigned: true), '5.00');
      expect(CreditAmount.format('7'), '7.00');
      expect(CreditAmount.format('abc'), 'abc');
    });

    test('positive / zero checks work on the string', () {
      expect(CreditAmount.isPositive('0.00'), isFalse);
      expect(CreditAmount.isPositive('0.01'), isTrue);
      expect(CreditAmount.isPositive('-1.00'), isFalse);
      expect(CreditAmount.isZero('0.00'), isTrue);
      expect(CreditAmount.isZero('0.10'), isFalse);
    });

    test('formatMoney uses the currency decimals and Indian grouping', () {
      expect(CreditAmount.formatMoney(const Money('INR', 100000.5)), '1,00,000.50');
      expect(CreditAmount.formatMoney(const Money('INR', 7)), '7.00');
      expect(CreditAmount.formatMoney(const Money('JPY', 1500)), '1,500');
      expect(CreditAmount.formatMoney(const Money('KWD', 1.5)), '1.500');
      expect(CreditAmount.formatMoney(const Money('INR', -5), unsigned: true), '5.00');
    });

    test('fromJson keeps strings verbatim, defaults null', () {
      expect(CreditAmount.fromJson('10000.00'), '10000.00');
      expect(CreditAmount.fromJson(null), '0.00');
      expect(CreditAmount.fromJsonOrNull(null), isNull);
    });
  });

  test('label maps fall back to the raw code', () {
    expect(walletAppName('PASUPU_KUMKUMA_MATRIMONY_APP'), 'Matrimony');
    expect(walletAppName('BESTRIDE_RIDER_APP'), 'BestRide');
    expect(walletAppName('NEWAPP'), 'NEWAPP');
    expect(walletAppName('FOOD_DELIVER_APP'), 'Food');
    expect(walletAppName('ECOMMERCE_APP'), 'E-commerce');
    expect(walletAppName('CENTRALISED_WALLET_APP'), 'Wallet');
    // Retired codes have no label any more: they show raw.
    expect(walletAppName('MATRIMONY'), 'MATRIMONY');
    expect(journalTypeLabel('AGENT_LOAD'), 'Credits loaded by agent');
    expect(journalTypeLabel('SOMETHING_NEW'), 'SOMETHING_NEW');
    expect(lotSourceLabel('PROMO'), 'Promotion');
    expect(lotSourceLabel('X'), 'X');
  });

  test('history filters offer the catalogue codes of BestRide, Matrimony and Food', () {
    expect(kWalletFilterApps, [
      'BESTRIDE_RIDER_APP',
      'PASUPU_KUMKUMA_MATRIMONY_APP',
      'FOOD_DELIVER_APP',
    ]);
  });

  test('credits route reports the stable audit key wallet.credits', () {
    expect(
      ScreenKeyResolver.resolve(
        routeTemplate: WalletCreditsRoutes.credits,
        path: WalletCreditsRoutes.credits,
      ),
      'wallet.credits',
    );
  });
}
