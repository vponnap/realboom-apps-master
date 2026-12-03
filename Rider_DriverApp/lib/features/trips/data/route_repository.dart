import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:latlong2/latlong.dart';

import '../../../core/api/api_endpoints.dart';
import '../../../core/network/dio_client.dart';
import '../domain/route_info.dart';

final routeRepositoryProvider = Provider<RouteRepository>((ref) {
  return RouteRepository(dio: ref.watch(locationServiceDioProvider));
});

/// Asks Rider_LocationService (through the gateway) for the driving route between two points. The backend decides
/// whether OSRM or Google computes it, per its profile, so the app never talks to a routing provider itself.
class RouteRepository {
  RouteRepository({required Dio dio}) : _dio = dio;

  final Dio _dio;

  /// The route from [from] to [to], or null when the backend returned no usable path. A network or server failure is
  /// thrown as a [DioException]; callers that must not break on it (the live trip screen) catch it and keep the last
  /// route.
  Future<RouteInfo?> fetchRoute({required LatLng from, required LatLng to}) async {
    final response = await _dio.post<Map<String, dynamic>>(
      LocationServiceEndpoints.route(),
      data: {
        'pickupLat': from.latitude,
        'pickupLng': from.longitude,
        'dropLat': to.latitude,
        'dropLng': to.longitude,
      },
    );
    final body = response.data;
    if (body == null || body['status'] != true) return null;
    return RouteInfo.fromJson(body['object']);
  }
}
