import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../data/wallet_credits_repository.dart';
import '../domain/wallet_credits_models.dart';
import '../wallet_credits_constants.dart';

/// The caller's credit wallet summary. `ref.invalidate` it to refresh.
final walletSummaryProvider = FutureProvider.autoDispose<WalletSummary>((ref) {
  return ref.watch(walletCreditsRepositoryProvider).getSummary();
});

/// One transaction with its lots and allocations, by journal id.
final creditJournalDetailProvider = FutureProvider.autoDispose
    .family<JournalDetail, String>((ref, journalId) {
      return ref
          .watch(walletCreditsRepositoryProvider)
          .getTransaction(journalId);
    });

/// Paged credit history, one instance per app filter (null = every app).
final creditTransactionsProvider = NotifierProvider.autoDispose
    .family<CreditTransactionsNotifier, CreditTransactionsState, String?>(
      CreditTransactionsNotifier.new,
    );

/// State of the paged credit history.
class CreditTransactionsState {
  const CreditTransactionsState({
    this.items = const [],
    this.nextPage = 0,
    this.hasMore = true,
    this.isLoading = false,
    this.isLoadingMore = false,
    this.error,
    this.loadMoreError,
  });

  final List<EntryView> items;
  final int nextPage;
  final bool hasMore;

  /// First page in flight.
  final bool isLoading;

  /// A further page in flight.
  final bool isLoadingMore;

  /// First page failed (the list is empty).
  final Object? error;

  /// A further page failed (the loaded items stay).
  final Object? loadMoreError;

  CreditTransactionsState copyWith({
    List<EntryView>? items,
    int? nextPage,
    bool? hasMore,
    bool? isLoading,
    bool? isLoadingMore,
    Object? error,
    Object? loadMoreError,
  }) => CreditTransactionsState(
    items: items ?? this.items,
    nextPage: nextPage ?? this.nextPage,
    hasMore: hasMore ?? this.hasMore,
    isLoading: isLoading ?? this.isLoading,
    isLoadingMore: isLoadingMore ?? this.isLoadingMore,
    error: error,
    loadMoreError: loadMoreError,
  );
}

/// Loads the credit history page by page ([WalletCreditsCodes.pageSize]).
class CreditTransactionsNotifier extends Notifier<CreditTransactionsState> {
  CreditTransactionsNotifier(this._app);

  final String? _app;

  WalletCreditsRepository get _repository =>
      ref.read(walletCreditsRepositoryProvider);

  /// The first-page load started when the provider is first read.
  Future<void> get initialLoad => _initialLoad;
  Future<void> _initialLoad = Future<void>.value();

  @override
  CreditTransactionsState build() {
    _initialLoad = Future.microtask(loadFirst);
    return const CreditTransactionsState(isLoading: true);
  }

  /// Counts reloads so a stale page from before a refresh is dropped.
  int _generation = 0;

  /// Loads (or reloads) the first page, replacing what is shown.
  Future<void> loadFirst() async {
    final generation = ++_generation;
    state = state.copyWith(isLoading: true, isLoadingMore: false);
    try {
      final page = await _repository.getTransactions(app: _app, page: 0);
      if (!ref.mounted || generation != _generation) return;
      state = CreditTransactionsState(
        items: page.content,
        nextPage: page.page + 1,
        hasMore: page.hasMore,
      );
    } catch (e) {
      if (!ref.mounted || generation != _generation) return;
      state = CreditTransactionsState(error: e, hasMore: false);
    }
  }

  /// Appends the next page; no-op while loading or when nothing is left.
  /// After a failed page it waits for an explicit [retry] (so scrolling does
  /// not hammer a service that is down).
  Future<void> loadMore({bool retry = false}) async {
    if (state.isLoading ||
        state.isLoadingMore ||
        !state.hasMore ||
        state.error != null) {
      return;
    }
    if (state.loadMoreError != null && !retry) return;
    final generation = _generation;
    state = state.copyWith(isLoadingMore: true);
    try {
      final page = await _repository.getTransactions(
        app: _app,
        page: state.nextPage,
      );
      if (!ref.mounted || generation != _generation) return;
      state = state.copyWith(
        items: [...state.items, ...page.content],
        nextPage: page.page + 1,
        hasMore: page.hasMore && page.content.isNotEmpty,
        isLoadingMore: false,
      );
    } catch (e) {
      if (!ref.mounted || generation != _generation) return;
      state = state.copyWith(isLoadingMore: false, loadMoreError: e);
    }
  }
}
