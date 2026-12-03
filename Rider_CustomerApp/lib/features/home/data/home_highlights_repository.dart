import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/api/api_endpoints.dart';
import '../../../core/network/dio_client.dart';
import '../../support/data/helpdesk_repository.dart' show unwrapResponse;
import '../home_constants.dart';

final homeHighlightsRepositoryProvider =
    Provider<HomeHighlightsRepository>((ref) => HomeHighlightsRepository(ref.watch(configServiceDioProvider)));

/// The home highlights strip: Rider_ConfigService's active banners for customers, or the built-in cards when there are
/// none or the call fails (the strip is never empty and never shows an error).
final homeHighlightsProvider = FutureProvider.autoDispose<List<HomeHighlight>>((ref) async {
  try {
    final banners = await ref.read(homeHighlightsRepositoryProvider).fetchBanners();
    if (banners.isNotEmpty) return banners;
  } catch (_) {
    // Promotions are optional: the built-in cards stand in.
  }
  return kHomeBuiltInHighlights;
});

/// Reads the public banners (`GET /api/v1/config/public/banners`, no token needed).
class HomeHighlightsRepository {
  HomeHighlightsRepository(this._dio);

  final Dio _dio;

  /// The active banners in display order; entries without a title are left out.
  Future<List<HomeHighlight>> fetchBanners() async {
    final response = await _dio.get(
      ConfigServiceEndpoints.banners(),
      queryParameters: {'audience': HomeHighlightConfig.bannerAudience},
    );
    return bannersFromJson(unwrapResponse(response.data));
  }

  /// Maps the `PublicBanner` list; `linkUrl` becomes a route only when it is a known in-app screen.
  static List<HomeHighlight> bannersFromJson(Object? data) {
    if (data is! List) return const [];
    final rows = data.whereType<Map>().toList()
      ..sort((a, b) => ((a['displayOrder'] as num?) ?? 0).compareTo((b['displayOrder'] as num?) ?? 0));
    return [
      for (final row in rows)
        if ((row['title']?.toString().trim() ?? '').isNotEmpty)
          HomeHighlight(
            title: row['title'].toString().trim(),
            imageUrl: _httpUrl(row['imageUrl']),
            route: HomeHighlightRoutes.resolve(row['linkUrl']?.toString()),
          ),
    ];
  }

  /// Only absolute http(s) image links are shown; anything else falls back to the card's icon.
  static String? _httpUrl(Object? value) {
    final text = value?.toString().trim() ?? '';
    final uri = Uri.tryParse(text);
    return uri != null && (uri.scheme == 'https' || uri.scheme == 'http') && uri.host.isNotEmpty ? text : null;
  }
}
