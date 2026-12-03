import 'dart:async';

import 'package:riverpod_annotation/riverpod_annotation.dart';

import '../data/success_story_repository.dart';
import '../domain/success_story.dart';

part 'success_story_controller.g.dart';

const _pageSize = 20;

@riverpod
Future<List<SuccessStory>> mySuccessStories(Ref ref) {
  return ref.watch(successStoryRepositoryProvider).mine().then((p) => p.items);
}

class SuccessStoryListState {
  const SuccessStoryListState({
    this.stories = const [],
    this.page = 0,
    this.loading = false,
    this.loadingMore = false,
    this.errorMessage,
    this.last = false,
  });

  final List<SuccessStory> stories;
  final int page;
  final bool loading;
  final bool loadingMore;
  final String? errorMessage;
  final bool last;

  bool get canLoadMore => !last && !loading;

  SuccessStoryListState copyWith({
    List<SuccessStory>? stories,
    int? page,
    bool? loading,
    bool? loadingMore,
    String? errorMessage,
    bool clearError = false,
    bool? last,
  }) {
    return SuccessStoryListState(
      stories: stories ?? this.stories,
      page: page ?? this.page,
      loading: loading ?? this.loading,
      loadingMore: loadingMore ?? this.loadingMore,
      errorMessage: clearError ? null : (errorMessage ?? this.errorMessage),
      last: last ?? this.last,
    );
  }
}

@riverpod
class SuccessStoryList extends _$SuccessStoryList {
  @override
  Future<SuccessStoryListState> build() async {
    final page = await ref
        .watch(successStoryRepositoryProvider)
        .list(page: 0, size: _pageSize);
    return SuccessStoryListState(stories: page.items, last: page.last);
  }

  Future<void> loadMore() async {
    final current = state.value;
    if (current == null || !current.canLoadMore || current.loadingMore) {
      return;
    }
    state = AsyncData(current.copyWith(loadingMore: true));
    try {
      final nextPage = current.page + 1;
      final page = await ref
          .read(successStoryRepositoryProvider)
          .list(page: nextPage, size: _pageSize);
      state = AsyncData(
        current.copyWith(
          stories: [...current.stories, ...page.items],
          page: nextPage,
          loadingMore: false,
          last: page.last,
        ),
      );
    } catch (_) {
      state = AsyncData(current.copyWith(loadingMore: false));
    }
  }
}

@riverpod
class SubmitSuccessStoryController extends _$SubmitSuccessStoryController {
  @override
  AsyncValue<void> build() => const AsyncData(null);

  Future<bool> submit({
    required String partnerProfileId,
    required String title,
    required String story,
  }) async {
    state = const AsyncLoading();
    try {
      await ref
          .read(successStoryRepositoryProvider)
          .submit(
            partnerProfileId: partnerProfileId,
            title: title,
            story: story,
          );
      state = const AsyncData(null);
      ref
        ..invalidate(successStoryListProvider)
        ..invalidate(mySuccessStoriesProvider);
      return true;
    } catch (e, stackTrace) {
      state = AsyncError(e, stackTrace);
      return false;
    }
  }
}
