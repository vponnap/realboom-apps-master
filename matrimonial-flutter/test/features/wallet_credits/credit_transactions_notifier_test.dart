import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/features/wallet_credits/data/wallet_credits_repository.dart';
import 'package:pasupu_kunkuma_matrimony/features/wallet_credits/providers/wallet_credits_providers.dart';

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

/// Builds the provider for [app] against [adapter] and waits for its first
/// page (the notifier starts loading as soon as it is read).
Future<(CreditTransactionsNotifier, CreditTransactionsState Function())> _start(
  FakeHttpAdapter adapter,
  String? app,
) async {
  final container = ProviderContainer(
    overrides: [
      walletCreditsRepositoryProvider.overrideWithValue(
        WalletCreditsRepository(fakeDio(adapter)),
      ),
    ],
  );
  addTearDown(container.dispose);
  container.listen(creditTransactionsProvider(app), (_, _) {});
  final notifier = container.read(creditTransactionsProvider(app).notifier);
  await notifier.initialLoad;
  return (notifier, () => container.read(creditTransactionsProvider(app)));
}

void main() {
  test(
    'pages through history with size 20 and stops at the last page',
    () async {
      final adapter = FakeHttpAdapter((o) {
        final page = o.queryParameters['page'] as int;
        return FakeReply(200, _page(page, 2, page == 0 ? 20 : 5));
      });
      final (notifier, state) = await _start(adapter, 'PASUPU_KUMKUMA_MATRIMONY_APP');
      expect(state().items, hasLength(20));
      expect(state().hasMore, isTrue);

      await notifier.loadMore();
      expect(state().items, hasLength(25));
      expect(state().hasMore, isFalse);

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
    },
  );

  test(
    'a failed next page keeps items and waits for an explicit retry',
    () async {
      var failNext = true;
      final adapter = FakeHttpAdapter((o) {
        final page = o.queryParameters['page'] as int;
        if (page == 1 && failNext) {
          return FakeReply(503, failEnvelope('DOWNSTREAM_UNAVAILABLE'));
        }
        return FakeReply(200, _page(page, 2, 20));
      });
      final (notifier, state) = await _start(adapter, null);
      await notifier.loadMore();
      expect(state().items, hasLength(20));
      expect(state().loadMoreError, isNotNull);

      await notifier.loadMore(); // scrolling again does not re-hit the service
      expect(adapter.requests, hasLength(2));

      failNext = false;
      await notifier.loadMore(retry: true);
      expect(state().items, hasLength(40));
      expect(state().loadMoreError, isNull);
      expect(
        adapter.requests.first.queryParameters.containsKey('app'),
        isFalse,
      );
    },
  );

  test('first-page failure is exposed as error', () async {
    final adapter = FakeHttpAdapter(
      (_) => FakeReply(503, failEnvelope('DOWNSTREAM_UNAVAILABLE')),
    );
    final (notifier, state) = await _start(adapter, null);
    expect(state().error, isNotNull);
    expect(state().items, isEmpty);
  });
}
