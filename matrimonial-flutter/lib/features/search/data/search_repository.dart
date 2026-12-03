import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_call.dart';
import '../../../core/network/dio_client.dart';
import '../../../core/network/paged_result.dart';
import '../domain/search_models.dart';

final searchRepositoryProvider = Provider<SearchRepository>((ref) {
  return SearchRepository(ref.watch(dioProvider));
});

class SearchRepository {
  SearchRepository(this._dio);

  final Dio _dio;

  Future<PagedResult<SearchResult>> search(
    SearchFilters filters, {
    required int page,
    required int size,
  }) {
    return guardApi(() async {
      final response = await _dio.get(
        '/profiles/search',
        queryParameters: filters.toQueryParameters(page: page, size: size),
      );
      return PagedResult.fromJson(
        response.data as Map<String, dynamic>,
        SearchResult.fromJson,
      );
    });
  }

  Future<List<MatchResult>> getMatches() {
    return guardApi(() async {
      final response = await _dio.get('/profiles/matches');
      final list = response.data as List;
      return list
          .map((e) => MatchResult.fromJson(e as Map<String, dynamic>))
          .toList();
    });
  }

  /// "Not interested" — drops this profile out of your suggestions for good.
  /// Private and one-directional: the other person is never told, still sees
  /// you in their own suggestions, and can still send an interest. Someone
  /// wanting a real mutual cut-off wants Block instead.
  Future<void> dismissSuggestion(String profileId) {
    return guardApi(
      () => _dio.post('/profiles/matches/$profileId/dismiss'),
    );
  }

  Future<void> restoreSuggestion(String profileId) {
    return guardApi(
      () => _dio.delete('/profiles/matches/$profileId/dismiss'),
    );
  }
}
