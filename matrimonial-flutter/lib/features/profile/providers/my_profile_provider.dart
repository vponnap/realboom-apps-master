import 'dart:async';

import 'package:riverpod_annotation/riverpod_annotation.dart';

import '../../../core/network/api_exception.dart';
import '../data/profile_repository.dart';
import '../domain/profile.dart';

part 'my_profile_provider.g.dart';

/// Null state means "no profile created yet" (registration only creates a
/// User) — screens should route to the create-profile flow, not treat it
/// as an error.
@riverpod
class MyProfileController extends _$MyProfileController {
  @override
  Future<MyProfile?> build() async {
    try {
      return await ref.watch(profileRepositoryProvider).getMyProfile();
    } on ApiException catch (e) {
      if (e.errorCode == ApiErrorCodes.profileNotFound) return null;
      rethrow;
    }
  }

  Future<void> create(ProfileInput input) async {
    state = const AsyncLoading();
    state = await AsyncValue.guard(
      () => ref.read(profileRepositoryProvider).createProfile(input),
    );
  }

  /// Full replace — [input] must carry every field to keep.
  Future<void> updateProfile(ProfileInput input) async {
    state = const AsyncLoading();
    state = await AsyncValue.guard(
      () => ref.read(profileRepositoryProvider).updateMyProfile(input),
    );
  }

  Future<void> refresh() async {
    ref.invalidateSelf();
    await future;
  }
}
