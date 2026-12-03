import 'dart:async';

import 'package:riverpod_annotation/riverpod_annotation.dart';

import '../../messaging/providers/conversation_providers.dart';
import '../data/matches_repository.dart';
import '../domain/mutual_match.dart';

part 'matches_providers.g.dart';

@riverpod
Future<List<MutualMatch>> mutualMatches(Ref ref) {
  return ref.watch(matchesRepositoryProvider).list().then((p) => p.items);
}

@riverpod
class MatchActionController extends _$MatchActionController {
  @override
  AsyncValue<void> build() => const AsyncData(null);

  Future<bool> unmatch(String matchId) async {
    state = const AsyncLoading();
    try {
      await ref.read(matchesRepositoryProvider).unmatch(matchId);
      ref
        ..invalidate(mutualMatchesProvider)
        ..invalidate(conversationsProvider);
      state = const AsyncData(null);
      return true;
    } catch (e, stackTrace) {
      state = AsyncError(e, stackTrace);
      return false;
    }
  }
}
