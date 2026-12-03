import 'package:flutter/foundation.dart';

import '../config/app_config.dart';
import 'map_constants.dart';

enum MapProvider { osm, google }

/// Decides which library draws the maps. Google is used only when the build asks for it AND a key was supplied;
/// otherwise OpenStreetMap is drawn and [onFallback] hears why, so a missing key never leaves a blank map.
MapProvider resolveMapProvider({
  String configured = AppConfig.mapProvider,
  String googleKey = AppConfig.googleMapsApiKey,
  void Function(String reason)? onFallback,
}) {
  final wanted = configured.trim().toLowerCase();
  if (wanted == MapConstants.providerGoogle) {
    if (googleKey.trim().isEmpty) {
      onFallback?.call('MAP_PROVIDER=google but GOOGLE_MAPS_API_KEY is empty; using OpenStreetMap');
      return MapProvider.osm;
    }
    return MapProvider.google;
  }
  if (wanted.isNotEmpty && wanted != MapConstants.providerOsm) {
    onFallback?.call('Unknown MAP_PROVIDER "$configured"; using OpenStreetMap');
  }
  return MapProvider.osm;
}

/// The provider of this build, worked out once; a fallback is logged a single time, not on every map that opens.
class MapProviderSelection {
  MapProviderSelection._();

  static MapProvider? _current;

  static MapProvider get current => _current ??= resolveMapProvider(
        onFallback: (reason) => debugPrint('[map] $reason'),
      );

  /// Switches this run to OpenStreetMap after Google could not be started (on the web: the Maps JavaScript API failed to
  /// load, e.g. a wrong or unrestricted-for-this-site key), so the user sees a map instead of a blank grey box.
  static void fallBackToOsm(String reason) {
    debugPrint('[map] $reason; using OpenStreetMap');
    _current = MapProvider.osm;
  }

  @visibleForTesting
  static void reset() => _current = null;
}
