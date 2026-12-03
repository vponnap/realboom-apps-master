import 'package:flutter/foundation.dart';

import '../config/app_config.dart';
import 'map_constants.dart';

/// The library that draws the maps of this build.
enum MapProvider { osm, google }

/// Decides which [MapProvider] a build uses from its build flags. Google is used only when it is asked for AND a key
/// was supplied; otherwise OpenStreetMap is used, so a build without a key never shows a blank map.
class MapProviderResolver {
  MapProviderResolver._();

  static bool _warned = false;
  static MapProvider? _current;

  /// The provider of this build (resolved once from [AppConfig]).
  static MapProvider get current => _current ??= resolve(
        configured: AppConfig.mapProvider,
        googleKey: AppConfig.googleMapsApiKey,
        log: debugPrint,
      );

  /// Pure decision, for tests. [log] is told once when Google was asked for but cannot be used.
  static MapProvider resolve({
    required String configured,
    required String googleKey,
    void Function(String message)? log,
    bool warnOnce = true,
  }) {
    final wanted = configured.trim().toLowerCase();
    if (wanted != MapConstants.providerGoogle) return MapProvider.osm;
    if (googleKey.trim().isNotEmpty) return MapProvider.google;
    if (!warnOnce || !_warned) {
      _warned = true;
      log?.call('MAP_PROVIDER=google but GOOGLE_MAPS_API_KEY is empty; using OpenStreetMap instead.');
    }
    return MapProvider.osm;
  }

  /// Switches this run to OpenStreetMap after Google could not be started (on the web: the Maps JavaScript API failed to
  /// load, e.g. a wrong key or one not allowed for this site), so the driver sees a map instead of a blank grey box.
  static void fallBackToOsm(String reason) {
    debugPrint('[map] $reason; using OpenStreetMap');
    _current = MapProvider.osm;
  }

  /// Forgets the cached provider and the one-time warning. For tests only.
  @visibleForTesting
  static void resetForTests() {
    _current = null;
    _warned = false;
  }
}
