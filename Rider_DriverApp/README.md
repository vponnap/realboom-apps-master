# rider_driverapp

A new Flutter project.

## Getting Started

This project is a starting point for a Flutter application.

A few resources to get you started if this is your first Flutter project:

- [Learn Flutter](https://docs.flutter.dev/get-started/learn-flutter)
- [Write your first Flutter app](https://docs.flutter.dev/get-started/codelab)
- [Flutter learning resources](https://docs.flutter.dev/reference/learning-resources)

For help getting started with Flutter development, view the
[online documentation](https://docs.flutter.dev/), which offers tutorials,
samples, guidance on mobile development, and a full API reference.

## Maps: Google Maps (default) or OpenStreetMap

The maps go through `lib/core/map/`, so a screen never imports a map library. **Google Maps is the default**; the
provider and key come from build defines (`AppConfig.mapProvider` / `AppConfig.googleMapsApiKey`), never from code.

### Keys (never committed)
`config/maps.android.json` and `config/maps.web.json` are git-ignored; copy `config/maps.example.json` to create them:

| File | `GOOGLE_MAPS_API_KEY` | Restrict it in Google Cloud to |
|---|---|---|
| `config/maps.android.json` | this app's Android key | Android app `com.heuristq` + the **SHA-1 of driver-release.jks** (and of the debug keystore for debug builds); *Maps SDK for Android* |
| `config/maps.web.json` | the browser key | HTTP referrers of the web app's site; *Maps JavaScript API* |

### Release signing (required for Google Maps on a release APK)
A key restricted to the release SHA-1 shows a **blank grey map** on a debug-signed build, so release builds are signed
with `driver-release.jks`: copy `android/key.properties.example` to `android/key.properties` (git-ignored) and fill in the passwords
(alias `driver`). A release build without it stops with a clear message. Get the SHA-1 to register in Google Cloud with:

    keytool -list -v -keystore ../driver-release.jks -alias driver

### Build commands

    flutter build apk --release --dart-define-from-file=config/maps.android.json    # Android (Google Maps)
    flutter build appbundle --release --dart-define-from-file=config/maps.android.json
    flutter build web --release --dart-define-from-file=config/maps.web.json        # web (Google Maps)
    flutter run --dart-define=MAP_PROVIDER=osm                                      # OpenStreetMap, no key

How it fits together: Gradle writes the Android key into the manifest (`com.google.android.geo.API_KEY`); on the web
`main()` loads the Maps JavaScript API with the browser key (`window._loadGoogleMaps` in `web/index.html`). Without a
key, or when the web script cannot load, the app draws OpenStreetMap and logs why, never a blank map. Jenkins builds the
web app with the `realboom_*_google_maps_web_key` credential. Routes and place search come from the backend
(`/api/v1/location/route`, `/geocode`), which uses its own server key (`realboom_*_google_maps_api_key`).
There is no `ios/` folder yet; when one is added, give the key to `GMSServices.provideAPIKey` in `AppDelegate`.
Note: On Google, markers are standard pins in the marker's colour (Google markers cannot hold widgets), so the pulsing driver dot is a plain pin there.
