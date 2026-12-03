/// Mobile builds: Google Maps reads its key from the Android manifest, there is no script to load.
Future<bool> loadGoogleMapsForWeb(String apiKey) async => true;
