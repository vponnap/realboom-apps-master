import 'dart:async';

import 'package:riverpod_annotation/riverpod_annotation.dart';

import '../data/favorites_repository.dart';
import '../../profile/domain/profile.dart';

part 'favorites_providers.g.dart';

@riverpod
Future<List<FavoriteProfile>> favorites(Ref ref) {
  return ref.watch(favoritesRepositoryProvider).list().then((p) => p.items);
}

/// No per-profile "is this favorited" endpoint exists — derived from the
/// full list, same approach `blockedProfiles` uses for the analogous check.
@riverpod
Future<bool> isFavorited(Ref ref, String profileId) async {
  final list = await ref.watch(favoritesProvider.future);
  return list.any((f) => f.profileId == profileId);
}

@riverpod
class FavoriteActionController extends _$FavoriteActionController {
  @override
  AsyncValue<void> build() => const AsyncData(null);

  Future<bool> toggle(
    String profileId, {
    required bool currentlyFavorited,
  }) async {
    state = const AsyncLoading();
    try {
      if (currentlyFavorited) {
        await ref.read(favoritesRepositoryProvider).unfavorite(profileId);
      } else {
        await ref.read(favoritesRepositoryProvider).favorite(profileId);
      }
      ref
        ..invalidate(favoritesProvider)
        ..invalidate(isFavoritedProvider(profileId));
      state = const AsyncData(null);
      return true;
    } catch (e, stackTrace) {
      state = AsyncError(e, stackTrace);
      return false;
    }
  }
}
