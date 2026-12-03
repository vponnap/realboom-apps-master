import 'package:flutter/foundation.dart';

import '../config/app_config.dart';
import 'google_maps_web_loader.dart';
import 'map_provider.dart';

/// Gets Google Maps ready before the first screen. On Android/iOS nothing is needed (the key is in the manifest). On the
/// web the Maps JavaScript API is loaded with the build's browser key; when that fails the run falls back to
/// OpenStreetMap, so a bad key or a blocked script never leaves a blank map.
Future<void> prepareMaps({
  bool isWeb = kIsWeb,
  String apiKey = AppConfig.googleMapsApiKey,
  Future<bool> Function(String apiKey) load = loadGoogleMapsForWeb,
  MapProvider? provider,
}) async {
  if (!isWeb || (provider ?? MapProviderSelection.current) != MapProvider.google) return;
  if (!await load(apiKey)) {
    MapProviderSelection.fallBackToOsm('Google Maps JavaScript API could not be loaded');
  }
}
