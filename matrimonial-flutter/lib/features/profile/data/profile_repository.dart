import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_call.dart';
import '../../../core/network/dio_client.dart';
import '../../../core/network/paged_result.dart';
import '../domain/profile.dart';

final profileRepositoryProvider = Provider<ProfileRepository>((ref) {
  return ProfileRepository(ref.watch(dioProvider));
});

class ProfileRepository {
  ProfileRepository(this._dio);

  final Dio _dio;

  Future<MyProfile> createProfile(ProfileInput input) {
    return guardApi(() async {
      final response = await _dio.post('/profiles', data: input.toJson());
      return MyProfile.fromJson(response.data as Map<String, dynamic>);
    });
  }

  Future<MyProfile> getMyProfile() {
    return guardApi(() async {
      final response = await _dio.get('/profiles/me');
      return MyProfile.fromJson(response.data as Map<String, dynamic>);
    });
  }

  /// Full replace — [input] must carry every field the profile should keep.
  Future<MyProfile> updateMyProfile(ProfileInput input) {
    return guardApi(() async {
      final response = await _dio.put('/profiles/me', data: input.toJson());
      return MyProfile.fromJson(response.data as Map<String, dynamic>);
    });
  }

  /// Throws `ApiException(errorCode: PROFILE_NOT_FOUND)` for a nonexistent,
  /// unapproved, or blocked-relationship profile — callers should render
  /// that as an empty/"not viewable" state, not an error toast.
  Future<OtherProfile> getOtherProfile(String profileId) {
    return guardApi(() async {
      final response = await _dio.get('/profiles/$profileId');
      return OtherProfile.fromJson(response.data as Map<String, dynamic>);
    });
  }

  Future<Preference> getPreference() {
    return guardApi(() async {
      final response = await _dio.get('/profiles/me/preference');
      return Preference.fromJson(response.data as Map<String, dynamic>);
    });
  }

  Future<Preference> updatePreference(PreferenceInput input) {
    return guardApi(() async {
      final response = await _dio.put(
        '/profiles/me/preference',
        data: input.toJson(),
      );
      return Preference.fromJson(response.data as Map<String, dynamic>);
    });
  }

  Future<PagedResult<BlockedProfile>> getBlockedProfiles({
    int? page,
    int? size,
  }) {
    return guardApi(() async {
      final response = await _dio.get(
        '/profiles/blocked',
        queryParameters: {'page': page ?? 0, 'size': size ?? 20},
      );
      return PagedResult.fromJson(
        response.data as Map<String, dynamic>,
        BlockedProfile.fromJson,
      );
    });
  }

  Future<void> blockProfile(String profileId) {
    return guardApi(() => _dio.post('/profiles/$profileId/block'));
  }

  Future<void> unblockProfile(String profileId) {
    return guardApi(() => _dio.delete('/profiles/$profileId/block'));
  }

  Future<PagedResult<ReferredUser>> getReferrals({int? page, int? size}) {
    return guardApi(() async {
      final response = await _dio.get(
        '/profiles/me/referrals',
        queryParameters: {'page': page ?? 0, 'size': size ?? 20},
      );
      return PagedResult.fromJson(
        response.data as Map<String, dynamic>,
        ReferredUser.fromJson,
      );
    });
  }

  Future<PagedResult<ProfileViewer>> getViewers({int? page, int? size}) {
    return guardApi(() async {
      final response = await _dio.get(
        '/profiles/me/viewers',
        queryParameters: {'page': page ?? 0, 'size': size ?? 20},
      );
      return PagedResult.fromJson(
        response.data as Map<String, dynamic>,
        ProfileViewer.fromJson,
      );
    });
  }
}
