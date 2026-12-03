import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_call.dart';
import '../../../core/network/dio_client.dart';
import '../../../core/network/paged_result.dart';
import '../domain/mutual_match.dart';

final matchesRepositoryProvider = Provider<MatchesRepository>((ref) {
  return MatchesRepository(ref.watch(dioProvider));
});

class MatchesRepository {
  MatchesRepository(this._dio);

  final Dio _dio;

  Future<PagedResult<MutualMatch>> list({int? page, int? size}) {
    return guardApi(() async {
      final response = await _dio.get(
        '/matches',
        queryParameters: {'page': page ?? 0, 'size': size ?? 20},
      );
      return PagedResult.fromJson(
        response.data as Map<String, dynamic>,
        MutualMatch.fromJson,
      );
    });
  }

  Future<void> unmatch(String matchId) {
    return guardApi(() => _dio.post('/matches/$matchId/unmatch'));
  }
}
