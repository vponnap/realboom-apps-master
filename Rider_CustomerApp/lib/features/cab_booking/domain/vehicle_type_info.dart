/// One bookable vehicle type as Rider_ConfigService's catalogue describes it
/// (`GET /api/v1/config/public/vehicle-types`, PublicVehicleTypeView): the
/// code Pricing and Ride key on, the name shown, and how many passengers it
/// seats. The code is never translated or shown; the name is.
class VehicleTypeInfo {
  const VehicleTypeInfo({
    required this.code,
    required this.name,
    required this.passengerCapacity,
    this.category,
    this.airConditioned = false,
    this.icon,
    this.sortOrder = 0,
    this.description,
  });

  /// Upper-case catalogue code, e.g. `CAB_ECONOMY`.
  final String code;
  final String name;

  /// Passengers it seats; 0 when not known (nothing is shown then).
  final int passengerCapacity;
  final String? category;
  final bool airConditioned;

  /// Icon key from the catalogue (e.g. `cab`, `bike`); the card picks its picture from the code.
  final String? icon;
  final int sortOrder;

  /// Optional longer text; the public catalogue does not send one today.
  final String? description;

  /// Null for an entry that cannot be used (no code).
  static VehicleTypeInfo? tryFromJson(Object? raw) {
    if (raw is! Map) return null;
    final code = raw['code']?.toString().trim().toUpperCase() ?? '';
    if (code.isEmpty) return null;
    final name = raw['name']?.toString().trim() ?? '';
    final capacity = raw['passengerCapacity'];
    final description = raw['description']?.toString().trim();
    return VehicleTypeInfo(
      code: code,
      name: name.isEmpty ? code : name,
      passengerCapacity: capacity is num && capacity > 0 ? capacity.toInt() : 0,
      category: raw['category']?.toString(),
      airConditioned: raw['airConditioned'] == true,
      icon: raw['icon']?.toString(),
      sortOrder: raw['sortOrder'] is num ? (raw['sortOrder'] as num).toInt() : 0,
      description: description == null || description.isEmpty ? null : description,
    );
  }

  Map<String, dynamic> toJson() => {
        'code': code,
        'name': name,
        'passengerCapacity': passengerCapacity,
        if (category != null) 'category': category,
        'airConditioned': airConditioned,
        if (icon != null) 'icon': icon,
        'sortOrder': sortOrder,
        if (description != null) 'description': description,
      };

  @override
  bool operator ==(Object other) =>
      other is VehicleTypeInfo &&
      other.code == code &&
      other.name == name &&
      other.passengerCapacity == passengerCapacity &&
      other.category == category &&
      other.airConditioned == airConditioned &&
      other.icon == icon &&
      other.sortOrder == sortOrder &&
      other.description == description;

  @override
  int get hashCode =>
      Object.hash(code, name, passengerCapacity, category, airConditioned, icon, sortOrder, description);
}
