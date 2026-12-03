import 'package:geolocator/geolocator.dart';
import 'package:latlong2/latlong.dart';

import '../place_search_constants.dart';

/// The device location could not be read; [message] is what the user is shown.
class LocationUnavailable implements Exception {
  const LocationUnavailable(this.message);

  final String message;

  @override
  String toString() => message;
}

/// The device position, asking for permission when it has not been decided yet.
Future<LatLng> currentDeviceLocation() async {
  if (!await Geolocator.isLocationServiceEnabled()) {
    throw const LocationUnavailable(DeviceLocationStrings.serviceOff);
  }
  var permission = await Geolocator.checkPermission();
  if (permission == LocationPermission.denied) {
    permission = await Geolocator.requestPermission();
  }
  if (permission == LocationPermission.denied || permission == LocationPermission.deniedForever) {
    throw const LocationUnavailable(DeviceLocationStrings.permissionNeeded);
  }
  final position = await Geolocator.getCurrentPosition(
    locationSettings: const LocationSettings(accuracy: LocationAccuracy.high),
  );
  return LatLng(position.latitude, position.longitude);
}

/// "Near 17.4400, 78.3489": the last-resort label of a point nothing could name (same form as Rider_LocationService).
String nearLabel(LatLng point) =>
    'Near ${point.latitude.toStringAsFixed(4)}, ${point.longitude.toStringAsFixed(4)}';
