import 'package:latlong2/latlong.dart';

import 'trip_action_constants.dart';

/// Where the driver should be navigating to in the current phase of the ride.
enum NavTarget { pickup, drop }

/// The navigation target for a ride [status] (docs/RIDE_FLOW_FIXES_2026-11.md, B1): the pickup until the customer is
/// in the car, the drop once the trip has started. Null for any other status (finished, cancelled, unknown).
NavTarget? navTargetFor(String? status) {
  if (status == null) return null;
  if (TripStatusGroups.toPickup.contains(status)) return NavTarget.pickup;
  if (TripStatusGroups.inTrip.contains(status)) return NavTarget.drop;
  return null;
}

/// Fixed values of the external navigation hand-off.
class TripNavigationConstants {
  const TripNavigationConstants._();

  static const String mapsHost = 'www.google.com';
  static const String mapsDirPath = '/maps/dir/';
  static const String travelModeDriving = 'driving';

  /// Distance the driver must move before the drawn route is fetched again.
  static const double routeRefreshMeters = 250;
}

/// Google Maps directions from [origin] (or the device's own position when unknown) to [destination], driving.
/// Opened externally it starts the Maps app when installed, otherwise the browser.
Uri directionsUri({LatLng? origin, required LatLng destination}) {
  return Uri.https(TripNavigationConstants.mapsHost, TripNavigationConstants.mapsDirPath, {
    'api': '1',
    if (origin != null) 'origin': '${origin.latitude},${origin.longitude}',
    'destination': '${destination.latitude},${destination.longitude}',
    'travelmode': TripNavigationConstants.travelModeDriving,
  });
}

/// The generic `geo:` link any installed map app can open, used when the directions link could not be opened.
Uri geoUri(LatLng destination) {
  final point = '${destination.latitude},${destination.longitude}';
  return Uri.parse('geo:$point?q=$point');
}

/// Opens turn-by-turn navigation to [destination]: Google Maps directions first, then a `geo:` link. Answers false
/// when nothing could open either, so the caller can tell the driver.
Future<bool> openNavigation(
  Future<bool> Function(Uri uri) launch, {
  LatLng? origin,
  required LatLng destination,
}) async {
  if (await launch(directionsUri(origin: origin, destination: destination))) return true;
  return launch(geoUri(destination));
}
