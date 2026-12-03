import 'package:flutter_test/flutter_test.dart';
import 'package:rider_customerapp/features/wallet_credits/data/wallet_credits_repository.dart';
import 'package:rider_customerapp/features/wallet_credits/providers/wallet_credits_providers.dart';

import 'fake_http_adapter.dart';

Map<String, Object?> _page(int page, int totalPages, int count) => okEnvelope({
      'content': [
        for (var i = 0; i < count; i++)
          {
            'entryId': 'p$page-$i',
            'journalId': 'j',
            'journalType': 'CONSUME',
            'direction': 'DEBIT',
            'amount': '1.00',
            'appCode': 'BESTRIDE_RIDER_APP',
          },
      ],
      'page': page,
      'size': 20,
      'totalElements': (totalPages - 1) * 20 + count,
      'totalPages': totalPages,
    });

void main() {
  test(
    'pages through history with size 20 and stops at the last page',
    () async {
      final adapter = FakeHttpAdapter((o) {
        final page = o.queryParameters['page'] as int;
        return FakeReply(200, _page(page, 2, page == 0 ? 20 : 5));
      });
      final notifier = CreditTransactionsNotifier(
        WalletCreditsRepository(fakeDio(adapter)),
        'PASUPU_KUMKUMA_MATRIMONY_APP',
      );

      await notifier.loadFirst();
      expect(notifier.state.items, hasLength(20));
      expect(notifier.state.hasMore, isTrue);

      await notifier.loadMore();
      expect(notifier.state.items, hasLength(25));
      expect(notifier.state.hasMore, isFalse);

      await notifier.loadMore();
      expect(adapter.requests, hasLength(2));
      expect(
        adapter.requests.map((r) => r.queryParameters['size']),
        everyElement(20),
      );
      expect(
        adapter.requests.map((r) => r.queryParameters['app']),
        everyElement('PASUPU_KUMKUMA_MATRIMONY_APP'),
      );
      notifier.dispose();
    },
  );

  test(
    'a failed next page keeps items and waits for an explicit retry',
    () async {
      var failNext = true;
      final adapter = FakeHttpAdapter((o) {
        final page = o.queryParameters['page'] as int;
        if (page == 1 && failNext)
          return FakeReply(503, failEnvelope('DOWNSTREAM_UNAVAILABLE'));
        return FakeReply(200, _page(page, 2, 20));
      });
      final notifier = CreditTransactionsNotifier(
        WalletCreditsRepository(fakeDio(adapter)),
        null,
      );

      await notifier.loadFirst();
      await notifier.loadMore();
      expect(notifier.state.items, hasLength(20));
      expect(notifier.state.loadMoreError, isNotNull);

      await notifier.loadMore(); // scrolling again does not re-hit the service
      expect(adapter.requests, hasLength(2));

      failNext = false;
      await notifier.loadMore(retry: true);
      expect(notifier.state.items, hasLength(40));
      expect(notifier.state.loadMoreError, isNull);
      expect(
        adapter.requests.first.queryParameters.containsKey('app'),
        isFalse,
      );
      notifier.dispose();
    },
  );

  test('first-page failure is exposed as error', () async {
    final adapter = FakeHttpAdapter(
      (_) => FakeReply(503, failEnvelope('DOWNSTREAM_UNAVAILABLE')),
    );
    final notifier = CreditTransactionsNotifier(
      WalletCreditsRepository(fakeDio(adapter)),
      null,
    );
    await notifier.loadFirst();
    expect(notifier.state.error, isNotNull);
    expect(notifier.state.items, isEmpty);
    notifier.dispose();
  });
}
