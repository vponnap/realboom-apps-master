import '../../core/constants/app_constants.dart';
import 'domain/vehicle_type_info.dart';
import 'place_search_constants.dart';

/// Where the vehicle types come from and how they are kept (Config catalogue, D4).
class VehicleTypeCatalogConfig {
  VehicleTypeCatalogConfig._();

  /// Device key of the last list Config gave, used when Config cannot be reached.
  static const String prefsKey = 'vehicle_type_catalogue_v1';

  /// How long a fetched list is reused in memory before Config is asked again.
  static const Duration freshFor = Duration(minutes: 5);

  /// HTTP statuses of a fare estimate that mean "this type has no fare here" (the type is hidden, not shown as an error).
  static const Set<int> unpricedStatuses = {400, 404, 422};

  /// Seats of the built-in types, for the list used only when Config was never reached.
  static const Map<String, int> fallbackCapacities = {
    'BIKE': 1,
    'AUTO': 3,
    'CAB_ECONOMY': 4,
    'CAB_PREMIUM': 4,
    'BATTERY_CAB': 4,
  };

  /// The built-in types ([kVehicleTypes]), used only when no list was ever loaded from Config.
  static final List<VehicleTypeInfo> fallback = [
    for (var i = 0; i < kVehicleTypes.length; i++)
      VehicleTypeInfo(
        code: kVehicleTypes[i],
        name: VehicleSelectStrings.vehicleName(kVehicleTypes[i]),
        passengerCapacity: fallbackCapacities[kVehicleTypes[i]] ?? 0,
        sortOrder: i,
      ),
  ];
}

/// Text of the seat capacity and the vehicle detail sheet.
class VehicleTypeStrings {
  VehicleTypeStrings._();

  static const String detailsTooltip = 'Vehicle details';
  static const String capacityHeading = 'Seats';
  static const String airConditioned = 'Air conditioned';
  static const String close = 'Close';

  /// "1 seat" / "4 seats"; empty when the capacity is not known.
  static String seats(int capacity) => capacity <= 0 ? '' : (capacity == 1 ? '1 seat' : '$capacity seats');

  /// "Up to 4 passengers" for the detail sheet.
  static String upToPassengers(int capacity) =>
      capacity == 1 ? 'Up to 1 passenger' : 'Up to $capacity passengers';
}
