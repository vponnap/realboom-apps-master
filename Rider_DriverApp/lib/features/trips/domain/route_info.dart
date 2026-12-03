import 'package:latlong2/latlong.dart';

/// A routed path between two points with its length and travel time, as the backend computed it.
class RouteInfo {
  const RouteInfo({required this.path, required this.distanceKm, required this.durationMinutes});

  final List<LatLng> path;
  final double distanceKm;
  final double durationMinutes;

  /// Reads the backend's route object (`distanceKm`, `durationMinutes`, `geometry` as a list of
  /// `{latitude, longitude}`). Returns null when it holds no usable path (fewer than two points).
  static RouteInfo? fromJson(Object? json) {
    if (json is! Map) return null;
    final geometry = json['geometry'];
    if (geometry is! List) return null;
    final path = <LatLng>[];
    for (final point in geometry) {
      if (point is! Map) continue;
      final lat = point['latitude'];
      final lng = point['longitude'];
      if (lat is num && lng is num) path.add(LatLng(lat.toDouble(), lng.toDouble()));
    }
    if (path.length < 2) return null;
    return RouteInfo(
      path: path,
      distanceKm: (json['distanceKm'] as num?)?.toDouble() ?? 0,
      durationMinutes: (json['durationMinutes'] as num?)?.toDouble() ?? 0,
    );
  }
}
