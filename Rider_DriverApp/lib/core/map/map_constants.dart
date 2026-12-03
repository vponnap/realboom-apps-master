import 'package:latlong2/latlong.dart';

/// Fixed values of the map layer (provider names, defaults, the package name OpenStreetMap's usage policy asks tile
/// requests to identify).
class MapConstants {
  MapConstants._();

  static const String providerOsm = 'osm';
  static const String providerGoogle = 'google';

  /// Identifies the app to the OpenStreetMap tile servers.
  static const String tileUserAgentPackage = 'com.rider.driver';

  /// Shown until the first GPS fix (India).
  static const LatLng defaultCenter = LatLng(20.5937, 78.9629);
  static const double defaultZoom = 14;

  /// Default size of a marker's widget on the OpenStreetMap side.
  static const double defaultMarkerSize = 40;

  /// Width of a route line when the caller gives none.
  static const double defaultPolylineWidth = 4;
}
