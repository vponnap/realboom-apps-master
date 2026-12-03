import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_call.dart';
import '../../../core/network/dio_client.dart';
import '../../../core/network/paged_result.dart';
import '../../profile/domain/profile.dart';

final favoritesRepositoryProvider = Provider<FavoritesRepository>((ref) {
  return FavoritesRepository(ref.watch(dioProvider));
});

/// Shortlisting is deliberately separate from Interest — a lightweight
/// bookmark with no notification to the other profile, unlike sending
/// interest.
class FavoritesRepository {
  FavoritesRepository(this._dio);

  final Dio _dio;

  Future<PagedResult<FavoriteProfile>> list({int? page, int? size}) {
    return guardApi(() async {
      final response = await _dio.get(
        '/profiles/favorites',
        queryParameters: {'page': page ?? 0, 'size': size ?? 20},
      );
      return PagedResult.fromJson(
        response.data as Map<String, dynamic>,
        FavoriteProfile.fromJson,
      );
    });
  }

  Future<void> favorite(String profileId) {
    return guardApi(() => _dio.post('/profiles/$profileId/favorite'));
  }

  Future<void> unfavorite(String profileId) {
    return guardApi(() => _dio.delete('/profiles/$profileId/favorite'));
  }
}
