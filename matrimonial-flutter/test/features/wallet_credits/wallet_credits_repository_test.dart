import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/config/app_config.dart';
import 'package:pasupu_kunkuma_matrimony/core/money/money.dart';
import 'package:pasupu_kunkuma_matrimony/core/network/dio_client.dart';
import 'package:pasupu_kunkuma_matrimony/features/wallet_credits/data/wallet_credits_repository.dart';
import 'package:pasupu_kunkuma_matrimony/features/wallet_credits/domain/wallet_credits_exception.dart';

import 'fake_http_adapter.dart';

const _summary = {
  'userId': 'u-1',
  'accountId': 'a-1',
  'accountNo': 'CW-1',
  'status': 'ACTIVE',
  'balance': {'code': 'INR', 'value': 10000.0},
  'held': '0.00',
  'perApp': <Object>[],
};

Matcher _failure(WalletCreditsFailure f, {String? code}) =>
    isA<WalletCreditsException>()
        .having((e) => e.failure, 'failure', f)
        .having((e) => e.errorCode, 'errorCode', code);

void main() {
  test(
    'wallet base URL is <gateway>/api and endpoints compose to /api/v1/wallet/...',
    () {
      expect(AppConfig.walletServiceBaseUrl, '${AppConfig.gatewayOrigin}/api');
      final container = ProviderContainer();
      addTearDown(container.dispose);
      expect(
        container.read(walletServiceDioProvider).options.baseUrl,
        AppConfig.walletServiceBaseUrl,
      );
    },
  );

  group('paths and identity', () {
    test('getSummary GETs /v1/wallet/me with no user id anywhere', () async {
      final adapter = FakeHttpAdapter(
        (_) => FakeReply(200, okEnvelope(_summary)),
      );
      final repo = WalletCreditsRepository(fakeDio(adapter));

      final s = await repo.getSummary();

      expect(s.balance, const Money('INR', 10000));
      final req = adapter.requests.single;
      expect(req.method, 'GET');
      expect(req.uri.toString(), 'https://gateway.test/api/v1/wallet/me');
      expect(req.uri.toString(), isNot(contains('u-1')));
      expect(
        req.queryParameters.keys.map((k) => k.toLowerCase()),
        isNot(contains('userid')),
      );
      expect(req.data, isNull);
    });

    test('getTransactions sends filters and paging, never a user id', () async {
      final adapter = FakeHttpAdapter(
        (_) => FakeReply(
          200,
          okEnvelope({
            'content': [
              {
                'entryId': 'e1',
                'journalId': 'j1',
                'journalType': 'CONSUME',
                'direction': 'DEBIT',
                'amount': {'code': 'INR', 'value': 5.0},
                'appCode': 'BESTRIDE_RIDER_APP',
              },
            ],
            'page': 1,
            'size': 20,
            'totalElements': 21,
            'totalPages': 2,
          }),
        ),
      );
      final repo = WalletCreditsRepository(fakeDio(adapter));

      final page = await repo.getTransactions(
        app: 'PASUPU_KUMKUMA_MATRIMONY_APP',
        direction: 'DEBIT',
        page: 1,
      );

      expect(page.content.single.amount, const Money('INR', 5));
      expect(page.hasMore, isFalse);
      final req = adapter.requests.single;
      expect(req.uri.path, '/api/v1/wallet/me/transactions');
      expect(req.queryParameters, {
        'app': 'PASUPU_KUMKUMA_MATRIMONY_APP',
        'direction': 'DEBIT',
        'page': 1,
        'size': 20,
      });
    });

    test('getTransactions without filters sends only paging', () async {
      final adapter = FakeHttpAdapter(
        (_) => FakeReply(
          200,
          okEnvelope({
            'content': [],
            'page': 0,
            'size': 20,
            'totalElements': 0,
            'totalPages': 0,
          }),
        ),
      );
      await WalletCreditsRepository(fakeDio(adapter)).getTransactions();
      expect(adapter.requests.single.queryParameters, {'page': 0, 'size': 20});
    });

    test(
      'getTransaction GETs /v1/wallet/me/transactions/{journalId} (encoded)',
      () async {
        final adapter = FakeHttpAdapter(
          (_) => FakeReply(
            200,
            okEnvelope({
              'journalId': 'j/1',
              'journalType': 'AGENT_LOAD',
              'status': 'POSTED',
              'appCode': 'PASUPU_KUMKUMA_MATRIMONY_APP',
              'totalAmount': '100.00',
              'lots': [],
              'allocations': [],
              'entries': [],
            }),
          ),
        );
        final j = await WalletCreditsRepository(
          fakeDio(adapter),
        ).getTransaction('j/1');
        expect(j.totalAmount, const Money('INR', 100), reason: 'legacy string amount still read');
        expect(
          adapter.requests.single.uri.path,
          '/api/v1/wallet/me/transactions/j%2F1',
        );
      },
    );
  });

  group('envelope and errors', () {
    test(
      'success=false in a 200 envelope throws with its error code',
      () async {
        final adapter = FakeHttpAdapter(
          (_) => FakeReply(200, failEnvelope('ACCOUNT_FROZEN')),
        );
        await expectLater(
          WalletCreditsRepository(fakeDio(adapter)).getSummary(),
          throwsA(_failure(WalletCreditsFailure.other, code: 'ACCOUNT_FROZEN')),
        );
      },
    );

    test('503 DOWNSTREAM_UNAVAILABLE maps to unavailable', () async {
      final adapter = FakeHttpAdapter(
        (_) => FakeReply(503, failEnvelope('DOWNSTREAM_UNAVAILABLE')),
      );
      await expectLater(
        WalletCreditsRepository(fakeDio(adapter)).getSummary(),
        throwsA(
          _failure(
            WalletCreditsFailure.unavailable,
            code: 'DOWNSTREAM_UNAVAILABLE',
          ),
        ),
      );
    });

    test(
      'gateway 503 fallback body (no envelope) maps to unavailable',
      () async {
        final adapter = FakeHttpAdapter(
          (_) =>
              FakeReply(503, {'status': 503, 'error': 'Service Unavailable'}),
        );
        await expectLater(
          WalletCreditsRepository(fakeDio(adapter)).getSummary(),
          throwsA(_failure(WalletCreditsFailure.unavailable)),
        );
      },
    );

    test('connection error maps to unavailable', () async {
      final adapter = FakeHttpAdapter(
        (o) => throw DioException(
          requestOptions: o,
          type: DioExceptionType.connectionError,
        ),
      );
      await expectLater(
        WalletCreditsRepository(fakeDio(adapter)).getSummary(),
        throwsA(_failure(WalletCreditsFailure.unavailable)),
      );
    });

    test('404 NOT_FOUND maps to notFound', () async {
      final adapter = FakeHttpAdapter(
        (_) => FakeReply(404, failEnvelope('NOT_FOUND')),
      );
      await expectLater(
        WalletCreditsRepository(fakeDio(adapter)).getTransaction('j'),
        throwsA(_failure(WalletCreditsFailure.notFound, code: 'NOT_FOUND')),
      );
    });

    test('403 maps to forbidden, 400 to other', () async {
      await expectLater(
        WalletCreditsRepository(
          fakeDio(
            FakeHttpAdapter((_) => FakeReply(403, failEnvelope('FORBIDDEN'))),
          ),
        ).getSummary(),
        throwsA(_failure(WalletCreditsFailure.forbidden, code: 'FORBIDDEN')),
      );
      await expectLater(
        WalletCreditsRepository(
          fakeDio(
            FakeHttpAdapter(
              (_) => FakeReply(400, failEnvelope('VALIDATION_ERROR')),
            ),
          ),
        ).getTransactions(),
        throwsA(_failure(WalletCreditsFailure.other, code: 'VALIDATION_ERROR')),
      );
    });

    test('a body without responseObject is an invalid response', () async {
      final adapter = FakeHttpAdapter(
        (_) => FakeReply(200, {'success': true, 'message': 'Success'}),
      );
      await expectLater(
        WalletCreditsRepository(fakeDio(adapter)).getSummary(),
        throwsA(_failure(WalletCreditsFailure.invalidResponse)),
      );
    });
  });
}
