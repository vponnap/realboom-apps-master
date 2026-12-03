import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:latlong2/latlong.dart';
import 'package:rider_driverapp/core/api/api_endpoints.dart';
import 'package:rider_driverapp/features/trips/data/route_repository.dart';
import 'package:rider_driverapp/features/trips/domain/route_info.dart';

/// Answers every request with the next prepared response and remembers what was asked.
class _FakeAdapter implements HttpClientAdapter {
  _FakeAdapter(this.statusCode, this.body);

  final int statusCode;
  final String body;
  final List<RequestOptions> requests = [];

  @override
  Future<ResponseBody> fetch(RequestOptions options, Stream<Uint8List>? requestStream, Future<void>? cancelFuture) async {
    requests.add(options);
    return ResponseBody.fromString(body, statusCode, headers: {
      Headers.contentTypeHeader: [Headers.jsonContentType],
    });
  }

  @override
  void close({bool force = false}) {}
}

const _ok = '''
{"status":true,"object":{"distanceKm":3.2,"durationMinutes":7.5,
 "geometry":[{"latitude":12.97,"longitude":77.59},{"latitude":12.98,"longitude":77.60},{"latitude":12.99,"longitude":77.61}]},
 "errorMsg":null}
''';

RouteRepository _repo(_FakeAdapter adapter) {
  final dio = Dio(BaseOptions(baseUrl: 'https://gateway.example/api'))..httpClientAdapter = adapter;
  return RouteRepository(dio: dio);
}

void main() {
  const from = LatLng(12.9, 77.5);
  const to = LatLng(13.0, 77.7);

  test('posts the two points to the backend route endpoint through the gateway', () async {
    final adapter = _FakeAdapter(200, _ok);

    await _repo(adapter).fetchRoute(from: from, to: to);

    final request = adapter.requests.single;
    expect(request.method, 'POST');
    expect(request.path, LocationServiceEndpoints.route());
    expect(request.uri.toString(), 'https://gateway.example/api/v1/location/route');
    expect(request.data, {'pickupLat': 12.9, 'pickupLng': 77.5, 'dropLat': 13.0, 'dropLng': 77.7});
  });

  test('returns the path, distance and ETA the backend computed', () async {
    final route = await _repo(_FakeAdapter(200, _ok)).fetchRoute(from: from, to: to);

    expect(route, isNotNull);
    expect(route!.path, const [LatLng(12.97, 77.59), LatLng(12.98, 77.60), LatLng(12.99, 77.61)]);
    expect(route.distanceKm, 3.2);
    expect(route.durationMinutes, 7.5);
  });

  test('returns nothing when the backend reports failure', () async {
    final route = await _repo(_FakeAdapter(200, '{"status":false,"object":null,"errorMsg":"no route"}'))
        .fetchRoute(from: from, to: to);

    expect(route, isNull);
  });

  test('returns nothing when the path has fewer than two points', () async {
    const oneTick = '{"status":true,"object":{"distanceKm":1,"durationMinutes":1,"geometry":[{"latitude":1,"longitude":2}]}}';

    expect(await _repo(_FakeAdapter(200, oneTick)).fetchRoute(from: from, to: to), isNull);
  });

  test('lets a server failure reach the caller, which keeps the last route', () async {
    final repo = _repo(_FakeAdapter(503, '{"status":false}'));

    expect(() => repo.fetchRoute(from: from, to: to), throwsA(isA<DioException>()));
  });

  group('RouteInfo.fromJson', () {
    test('skips malformed points and keeps the usable ones', () {
      final route = RouteInfo.fromJson({
        'distanceKm': 2,
        'durationMinutes': 4,
        'geometry': [
          {'latitude': 1, 'longitude': 2},
          'garbage',
          {'latitude': 'x', 'longitude': 3},
          {'latitude': 4.5, 'longitude': 5.5},
        ],
      });

      expect(route!.path, const [LatLng(1, 2), LatLng(4.5, 5.5)]);
      expect(route.distanceKm, 2.0);
      expect(route.durationMinutes, 4.0);
    });

    test('reads a missing distance or duration as zero', () {
      final route = RouteInfo.fromJson({
        'geometry': [
          {'latitude': 1, 'longitude': 2},
          {'latitude': 3, 'longitude': 4},
        ],
      });

      expect(route!.distanceKm, 0);
      expect(route.durationMinutes, 0);
    });

    test('is null for anything that is not a route object', () {
      expect(RouteInfo.fromJson(null), isNull);
      expect(RouteInfo.fromJson('route'), isNull);
      expect(RouteInfo.fromJson({'distanceKm': 1}), isNull);
      expect(RouteInfo.fromJson({'geometry': 'none'}), isNull);
    });
  });
}
