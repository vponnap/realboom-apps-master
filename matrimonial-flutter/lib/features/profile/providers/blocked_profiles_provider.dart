import 'dart:async';

import 'package:riverpod_annotation/riverpod_annotation.dart';

import '../data/profile_repository.dart';
import '../domain/profile.dart';

part 'blocked_profiles_provider.g.dart';

@riverpod
class BlockedProfilesController extends _$BlockedProfilesController {
  @override
  Future<List<BlockedProfile>> build() {
    return ref
        .watch(profileRepositoryProvider)
        .getBlockedProfiles()
        .then((p) => p.items);
  }

  Future<void> unblock(String profileId) async {
    await ref.read(profileRepositoryProvider).unblockProfile(profileId);
    ref.invalidateSelf();
    await future;
  }
}

@riverpod
Future<List<ReferredUser>> myReferrals(Ref ref) {
  return ref
      .watch(profileRepositoryProvider)
      .getReferrals()
      .then((p) => p.items);
}

@riverpod
Future<List<ProfileViewer>> myViewers(Ref ref) {
  return ref.watch(profileRepositoryProvider).getViewers().then((p) => p.items);
}
