/// Loads the Google Maps JavaScript API on the web before the first map is drawn (no-op on Android/iOS, where the key is
/// in the Android manifest). The key comes from the GOOGLE_MAPS_API_KEY build define, so it is never pasted into
/// web/index.html or committed.
export 'google_maps_web_loader_stub.dart'
    if (dart.library.js_interop) 'google_maps_web_loader_web.dart';
