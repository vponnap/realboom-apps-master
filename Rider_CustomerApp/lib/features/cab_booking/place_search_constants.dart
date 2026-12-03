/// Strings and fixed values of the pre-booking flow (docs/RIDE_FLOW_FIXES_2026-11.md section 9.1-9.6, 9.14):
/// home pickup card, full-screen place search, choose on map, favorites and vehicle selection. The app has no i18n,
/// so user-visible text lives here, not in the widgets.
library;

/// Which end of the trip a place search or map pick is for.
enum PlaceMode {
  pickup,
  drop;

  /// The `mode` query value of the place-search / choose-on-map routes.
  String get queryValue => name;

  static PlaceMode fromQuery(String? value) => value == PlaceMode.pickup.name ? PlaceMode.pickup : PlaceMode.drop;

  /// The other end of the trip.
  PlaceMode get other => this == PlaceMode.pickup ? PlaceMode.drop : PlaceMode.pickup;
}

class PlaceSearchConfig {
  PlaceSearchConfig._();

  /// Wait after the last keystroke before searching.
  static const Duration debounce = Duration(milliseconds: 350);

  /// Same minimum as Rider_LocationService (MapsConstants.MIN_SEARCH_QUERY_LENGTH).
  static const int minQueryLength = 2;

  /// Recent places kept and shown per mode (contract 9.2).
  static const int recentLimit = 3;

  /// SharedPreferences key of the recent places (pickups and drops, newest first).
  static const String recentPrefsKey = 'recent_places_v2';

  /// Two places closer than this are the same recent entry.
  static const double sameRecentMeters = 60;

  /// A pickup and drop closer than this are the same place: the trip planner does not continue.
  static const double samePlaceMeters = 50;
}

class PlaceRoutes {
  PlaceRoutes._();

  static const String placeSearch = '/place-search';
  static const String chooseOnMap = '/choose-on-map';
  static const String vehicleSelect = '/vehicle-select';
  static const String home = '/home';

  /// Query flag of [placeSearch]: the planner starts a new trip (forgets an earlier trip's drop) when it opens.
  static const String newTripParam = 'new';

  /// The trip planner with [mode]'s field focused; [newTrip] forgets an earlier trip's drop first.
  static String search(PlaceMode mode, {bool newTrip = false}) =>
      '$placeSearch?mode=${mode.queryValue}${newTrip ? '&$newTripParam=1' : ''}';
  static String chooseOnMapFor(PlaceMode mode) => '$chooseOnMap?mode=${mode.queryValue}';
}

class PlaceSearchStrings {
  PlaceSearchStrings._();

  static const String plannerTitle = 'Plan your trip';
  static const String pickupHint = 'Search pickup point';
  static const String dropHint = 'Search destination';
  static const String useCurrentLocation = 'Use current location';
  static const String chooseOnMap = 'Choose on map';
  static const String recents = 'Recent';
  static const String favorites = 'Saved places';
  static const String noResults = 'No places found. Try another name or choose on the map.';
  static const String searchFailed = 'Search is not available right now. Check your connection and try again.';
  static const String retry = 'Retry';
  static const String typeMore = 'Type at least 2 letters to search';
  static const String saveAsFavorite = 'Save as favorite';
  static const String clear = 'Clear';
  static const String swap = 'Swap pickup and drop';
  static const String continueLabel = 'Continue';
  static const String samePlace = 'Pickup and drop are the same place';
  static const String locating = 'Locating…';
}

class HomeBookingStrings {
  HomeBookingStrings._();

  static const String locating = 'Locating…';
  static const String pickupLabel = 'Pickup';
  static const String pickupPlaceholder = 'Set pickup location';
  static const String whereTo = 'Where to?';
  static const String myLocation = 'My location';
  static const String menu = 'Menu';
  static const String notifications = 'Notifications';
  static const String currentLocationName = 'Current location';
  static const String locationOff = 'Location is off. Tap pickup to search for a place.';
}

class ChooseOnMapStrings {
  ChooseOnMapStrings._();

  static const String title = 'Move the map to set the point';
  static const String confirmPickup = 'Confirm pickup';
  static const String confirmDrop = 'Confirm drop';
  static const String locating = 'Locating…';
  static const String unknownPlace = 'Selected location';
}

class FavoriteStrings {
  FavoriteStrings._();

  static const String sheetTitle = 'Save as favorite';
  static const String home = 'Home';
  static const String work = 'Work';
  static const String other = 'Other';
  static const String customLabelHint = 'Name, e.g. Hostel';
  static const String save = 'Save';
  static const String cancel = 'Cancel';
  static const String saved = 'Saved to your places';

  static const List<String> presetLabels = [home, work];
}

class VehicleSelectStrings {
  VehicleSelectStrings._();

  static const String title = 'Choose a ride';
  static const String subtitle = 'Every ride type for this trip';
  static const String fareUnavailable = 'Fare unavailable';
  static const String loadingFares = 'Getting fares…';
  static const String noFares = 'Fares could not be loaded for this trip.';
  static const String retry = 'Retry';
  static const String book = 'Book a ride';
  static const String tripMinutes = 'min trip';
  static const String km = 'km';

  /// Display names of the backend vehicle-type codes (codes themselves are never shown or translated).
  static const Map<String, String> vehicleNames = {
    'BIKE': 'Bike',
    'AUTO': 'Auto',
    'CAB_ECONOMY': 'Cab Economy',
    'CAB_PREMIUM': 'Cab Premium',
    'BATTERY_CAB': 'EV Cab',
  };

  static String vehicleName(String code) => vehicleNames[code.toUpperCase()] ?? code;
}

class DeviceLocationStrings {
  DeviceLocationStrings._();

  static const String serviceOff = 'Turn on location services to use current location.';
  static const String permissionNeeded = 'Location permission is required to use current location.';
}

class BookingFlowConfig {
  BookingFlowConfig._();

  /// [SessionResetHooks] keys of the pre-booking state.
  static const String sessionResetKey = 'bookingFlow';
  static const String recentsResetKey = 'recentPlaces';
  static const String savedPlacesResetKey = 'savedPlaces';
}

class BookingMapConfig {
  BookingMapConfig._();

  /// Centre of India: where a map opens before the device location is known.
  static const double defaultLat = 20.5937;
  static const double defaultLng = 78.9629;
  static const double defaultZoom = 5;

  /// Zoom of the home map and the choose-on-map screen once a point is known.
  static const double streetZoom = 16;

  /// Wait after the map stops before naming the point under the pin (a quick second drag cancels the first lookup).
  static const Duration pinSettle = Duration(milliseconds: 400);
}
