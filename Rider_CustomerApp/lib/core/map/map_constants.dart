import 'dart:ui' show Color;

/// Fixed values of the map widgets. Which provider is used is a build flag, see AppConfig.mapProvider.
class MapConstants {
  MapConstants._();

  static const String providerOsm = 'osm';
  static const String providerGoogle = 'google';

  /// Identifies this app to the OpenStreetMap tile servers (their usage policy asks for it).
  static const String osmUserAgentPackage = 'com.rider.customer';

  /// Shadow under a framed marker (black at 18 % opacity).
  static const Color markerShadowColor = Color(0x2E000000);
  static const double markerShadowBlur = 12;
  static const double markerShadowOffsetY = 6;

  /// Google draws markers from a picture, so the shadow is drawn smaller to stay inside it.
  static const double googleShadowBlur = 3;
  static const double googleShadowOffsetY = 2;
  static const double googleFrameInset = 3;

  /// Zoom used when a screen asks the map to follow a point without saying how close to get.
  static const double defaultFollowZoom = 15;
}
