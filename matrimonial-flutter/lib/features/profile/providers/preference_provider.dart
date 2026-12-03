import 'dart:async';

import 'package:riverpod_annotation/riverpod_annotation.dart';

import '../../../core/network/api_exception.dart';
import '../data/profile_repository.dart';
import '../domain/profile.dart';

part 'preference_provider.g.dart';

const _defaultPreference = Preference(
  input: PreferenceInput(minAge: 21, maxAge: 40),
);

@riverpod
class PreferenceController extends _$PreferenceController {
  @override
  Future<Preference> build() async {
    try {
      return await ref.watch(profileRepositoryProvider).getPreference();
    } on ApiException catch (e) {
      // No Preference row saved yet — a sensible default to prefill the
      // form with, not an error state.
      if (e.errorCode == ApiErrorCodes.profileNotFound)
        return _defaultPreference;
      rethrow;
    }
  }

  /// Full replace — [input] must carry every field to keep.
  Future<void> updatePreference(PreferenceInput input) async {
    state = const AsyncLoading();
    state = await AsyncValue.guard(
      () => ref.read(profileRepositoryProvider).updatePreference(input),
    );
  }
}
