import 'dart:async';

import 'package:riverpod_annotation/riverpod_annotation.dart';

import '../../../core/network/api_exception.dart';
import '../data/search_repository.dart';
import '../domain/search_models.dart';

part 'search_controller.g.dart';

const _pageSize = 20;

class SearchState {
  const SearchState({
    this.filters = const SearchFilters(),
    this.results = const [],
    this.page = 0,
    this.loading = false,
    this.loadingMore = false,
    this.errorMessage,
    this.hasSearched = false,
    this.last = false,
  });

  final SearchFilters filters;
  final List<SearchResult> results;
  final int page;
  final bool loading;
  final bool loadingMore;
  final String? errorMessage;
  final bool hasSearched;
  final bool last;

  /// Backed by the server's real `last` flag from the Page envelope.
  bool get canLoadMore => hasSearched && !last && !loading;

  SearchState copyWith({
    SearchFilters? filters,
    List<SearchResult>? results,
    int? page,
    bool? loading,
    bool? loadingMore,
    String? errorMessage,
    bool clearError = false,
    bool? hasSearched,
    bool? last,
  }) {
    return SearchState(
      filters: filters ?? this.filters,
      results: results ?? this.results,
      page: page ?? this.page,
      loading: loading ?? this.loading,
      loadingMore: loadingMore ?? this.loadingMore,
      errorMessage: clearError ? null : (errorMessage ?? this.errorMessage),
      hasSearched: hasSearched ?? this.hasSearched,
      last: last ?? this.last,
    );
  }
}

@riverpod
class SearchController extends _$SearchController {
  @override
  SearchState build() => const SearchState();

  Future<void> search(SearchFilters filters) async {
    state = SearchState(filters: filters, loading: true, hasSearched: true);
    try {
      final result = await ref
          .read(searchRepositoryProvider)
          .search(filters, page: 0, size: _pageSize);
      state = state.copyWith(
        results: result.items,
        page: 0,
        loading: false,
        last: result.last,
      );
    } on ApiException catch (e) {
      state = state.copyWith(loading: false, errorMessage: e.message);
    }
  }

  Future<void> loadMore() async {
    if (!state.canLoadMore || state.loadingMore) return;
    state = state.copyWith(loadingMore: true, clearError: true);
    try {
      final nextPage = state.page + 1;
      final result = await ref
          .read(searchRepositoryProvider)
          .search(state.filters, page: nextPage, size: _pageSize);
      state = state.copyWith(
        results: [...state.results, ...result.items],
        page: nextPage,
        loadingMore: false,
        last: result.last,
      );
    } on ApiException catch (e) {
      state = state.copyWith(loadingMore: false, errorMessage: e.message);
    }
  }
}

/// A notifier rather than a plain future provider so a dismissed card can be
/// taken out of the list in place — see [SuggestionDismissal].
@riverpod
class SuggestedMatches extends _$SuggestedMatches {
  @override
  Future<List<MatchResult>> build() {
    return ref.watch(searchRepositoryProvider).getMatches();
  }

  /// Drops one card without refetching. The server has already been told, so
  /// this only keeps the visible list honest until the next natural reload.
  void removeLocally(String profileId) {
    final current = state.value;
    if (current == null) return;
    state = AsyncData([
      for (final match in current)
        if (match.profileId != profileId) match,
    ]);
  }
}

/// Dismissing a suggestion, with the list updated in place rather than
/// re-fetched: the card disappears the instant it is tapped, and an Undo has
/// something to put back. A refetch would also work but would reshuffle the
/// whole grid under the user's finger, and would race the Undo.
/// Kept alive deliberately. This notifier outlives the widget that triggers it:
/// its confirmation snackbar (with the Undo) is owned by the app-level
/// ScaffoldMessenger and survives popping the matches screen, so an autoDispose
/// instance would be gone by the time Undo is tapped - and every `ref` use in
/// `undo` after the await would throw instead of restoring anything.
@Riverpod(keepAlive: true)
class SuggestionDismissal extends _$SuggestionDismissal {
  @override
  AsyncValue<void> build() => const AsyncData(null);

  /// Returns the removed match so the caller can offer an Undo without having
  /// to hold a copy of it. Null when the call failed and nothing was removed.
  Future<MatchResult?> dismiss(String profileId) async {
    final current = ref.read(suggestedMatchesProvider).value;
    final removed = current?.where((m) => m.profileId == profileId).firstOrNull;
    state = const AsyncLoading();
    try {
      await ref.read(searchRepositoryProvider).dismissSuggestion(profileId);
      ref.read(suggestedMatchesProvider.notifier).removeLocally(profileId);
      state = const AsyncData(null);
      return removed;
    } catch (e, stackTrace) {
      state = AsyncError(e, stackTrace);
      return null;
    }
  }

  Future<void> undo(String profileId) async {
    try {
      await ref.read(searchRepositoryProvider).restoreSuggestion(profileId);
    } finally {
      // Refetched rather than re-inserted locally: the restored profile belongs
      // back at its own ranked position, which only the server knows.
      ref.invalidate(suggestedMatchesProvider);
    }
  }
}
