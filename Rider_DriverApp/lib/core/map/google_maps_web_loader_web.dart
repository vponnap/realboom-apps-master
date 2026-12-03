import 'dart:js_interop';

/// `window._loadGoogleMaps(key)` from web/index.html: adds the Maps JavaScript API script with [apiKey] and resolves to
/// true once `google.maps` is ready, false when the script fails to load (bad key, blocked, offline).
@JS('_loadGoogleMaps')
external JSPromise<JSBoolean> _jsLoadGoogleMaps(JSString apiKey);

/// Loads the Maps JavaScript API with [apiKey]; false when it could not be loaded (the caller falls back to
/// OpenStreetMap). Never throws.
Future<bool> loadGoogleMapsForWeb(String apiKey) async {
  if (apiKey.trim().isEmpty) return false;
  try {
    final loaded = await _jsLoadGoogleMaps(apiKey.trim().toJS).toDart;
    return loaded.toDart;
  } catch (_) {
    return false;
  }
}
