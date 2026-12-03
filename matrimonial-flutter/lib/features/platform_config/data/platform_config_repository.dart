import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_call.dart';
import '../../../core/network/dio_client.dart';
import '../../../core/network/paged_result.dart';
import '../domain/platform_config_option.dart';

final platformConfigRepositoryProvider = Provider<PlatformConfigRepository>((
  ref,
) {
  return PlatformConfigRepository(ref.watch(dioProvider));
});

class PlatformConfigRepository {
  PlatformConfigRepository(this._dio);

  final Dio _dio;

  /// The gateway's public reference-list endpoint. The registration wizard reads
  /// these lists before any session exists, so the signed-in `/config/options`
  /// (401 without a token) cannot be used; this one serves the same pages and
  /// is read-only, so every screen uses it.
  static const String optionsPath = '/config/public-options';

  /// Defaults to a large page size since callers use this to populate a
  /// selection dropdown and need every active option, not just the first page.
  Future<PagedResult<PlatformConfigOption>> getOptions(
    PlatformConfigCategory category, {
    int page = 0,
    int size = 200,
  }) {
    return guardApi(() async {
      final response = await _dio.get(
        optionsPath,
        queryParameters: {
          'category': category.apiValue,
          'page': page,
          'size': size,
        },
      );
      return PagedResult.fromJson(
        response.data as Map<String, dynamic>,
        PlatformConfigOption.fromJson,
      );
    });
  }
}
