import 'package:riverpod_annotation/riverpod_annotation.dart';

import '../../../core/network/api_exception.dart';
import '../data/profile_repository.dart';
import '../domain/profile.dart';

part 'other_profile_provider.g.dart';

/// Null means "not viewable" — nonexistent, unapproved, or a block exists
/// in either direction (the API deliberately can't distinguish these).
/// Render as an empty state, not an error toast.
@riverpod
Future<OtherProfile?> otherProfile(Ref ref, String profileId) async {
  try {
    return await ref
        .watch(profileRepositoryProvider)
        .getOtherProfile(profileId);
  } on ApiException catch (e) {
    if (e.errorCode == ApiErrorCodes.profileNotFound) return null;
    rethrow;
  }
}
