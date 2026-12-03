import 'package:latlong2/latlong.dart';

import '../../../core/money/money.dart';
import 'json_readers.dart';

class PlaceSuggestion {
  const PlaceSuggestion({
    required this.name,
    required this.label,
    required this.point,
  });

  final String name;
  final String label;
  final LatLng point;

  factory PlaceSuggestion.fromJson(Map<String, dynamic> json) {
    return PlaceSuggestion(
      name: (json['name'] ?? 'Selected location').toString(),
      label: (json['label'] ?? json['name'] ?? '').toString(),
      point: LatLng(
        ((json['latitude'] ?? json['lat'] ?? 0) as num).toDouble(),
        ((json['longitude'] ?? json['lng'] ?? 0) as num).toDouble(),
      ),
    );
  }
}

class RoutePlan {
  const RoutePlan({
    required this.distanceKm,
    required this.durationMinutes,
    required this.geometry,
  });

  final double distanceKm;
  final double durationMinutes;
  final List<LatLng> geometry;

  factory RoutePlan.fromJson(Map<String, dynamic> json) {
    final points = (json['geometry'] as List? ?? const [])
        .whereType<Map>()
        .map((item) => LatLng(
              ((item['latitude'] ?? 0) as num).toDouble(),
              ((item['longitude'] ?? 0) as num).toDouble(),
            ))
        .toList();

    return RoutePlan(
      distanceKm: ((json['distanceKm'] ?? 0) as num).toDouble(),
      durationMinutes: ((json['durationMinutes'] ?? 0) as num).toDouble(),
      geometry: points,
    );
  }
}

class FareBreakdown {
  const FareBreakdown({
    required this.baseFare,
    required this.perKmRate,
    required this.distanceKm,
    required this.distanceCharge,
    required this.surgeMultiplier,
    required this.minimumFare,
    required this.total,
    this.quoteToken,
    this.area = const FareAreaInfo(),
  });

  final Money baseFare;
  final double perKmRate;
  final double distanceKm;
  final Money distanceCharge;
  final double surgeMultiplier;
  final Money minimumFare;
  final Money total;

  /// Locks this exact fare for a short window (see backend FareQuoteService) —
  /// pass it to requestRide() so the charged price matches this quote even if
  /// surge/rates change before the booking tap. Null just means no lock (falls
  /// back to a fresh server-side calculation at booking time, as before).
  final String? quoteToken;

  /// Service-area and zone-fee part of the estimate (all optional; an older
  /// Pricing service leaves every field null).
  final FareAreaInfo area;

  bool get hasSurge => surgeMultiplier > 1.05;

  factory FareBreakdown.fromJson(Map<String, dynamic> json) {
    return FareBreakdown(
      baseFare: Money.fromJsonOrZero(json['baseFare']),
      perKmRate: readAmount(json['perKmRate']) ?? 0,
      distanceKm: ((json['distanceKm'] ?? 0) as num).toDouble(),
      distanceCharge: Money.fromJsonOrZero(json['distanceCharge']),
      surgeMultiplier: ((json['surgeMultiplier'] ?? 1) as num).toDouble(),
      minimumFare: Money.fromJsonOrZero(json['minimumFare']),
      total: Money.fromJsonOrZero(json['total']),
      quoteToken: json['quoteToken'] as String?,
      area: FareAreaInfo.fromJson(json),
    );
  }

  /// Parses Rider_PricingService's FareEstimateResponse (`POST
  /// /pricing/estimate`). perKmRate is not returned directly, so it is
  /// reconstructed from this trip's own distance and distance charge;
  /// [fallbackDistanceKm] (the routed distance) is used when the response
  /// has no distance. Throws when `total` is missing (no usable price).
  factory FareBreakdown.fromEstimateJson(
    Map<String, dynamic> json, {
    required double fallbackDistanceKm,
  }) {
    final distanceKm = readDouble(json['distanceKm']) ?? fallbackDistanceKm;
    final total = readMoney(json['total']);
    if (total == null) {
      throw const FormatException('Fare estimate has no total');
    }
    // Amounts sent in the legacy bare-number shape take the total's currency.
    final distanceCharge =
        Money.fromJsonOrZero(json['distanceCharge'], defaultCode: total.code);
    return FareBreakdown(
      baseFare: Money.fromJsonOrZero(json['baseFare'], defaultCode: total.code),
      perKmRate: distanceKm > 0 ? distanceCharge.doubleValue / distanceKm : 0,
      distanceKm: distanceKm,
      distanceCharge: distanceCharge,
      surgeMultiplier: readDouble(json['surgeMultiplier']) ?? 1,
      minimumFare:
          Money.fromJsonOrZero(json['minimumFare'], defaultCode: total.code),
      total: total,
      quoteToken: readString(json['quoteToken']),
      area: FareAreaInfo.fromJson(json),
    );
  }
}

/// The city / service-area fields of a fare estimate
/// (docs/CITY_SERVICE_AREA_RADIUS_AND_FARES.md section 7.6). Every field is
/// nullable: null means the backend did not say (older service, or the
/// check could not be made) and must never block a booking. Zone names,
/// zone types and city codes are backend data and are shown as-is, never
/// translated.
class FareAreaInfo {
  const FareAreaInfo({
    this.cityCode,
    this.serviceable,
    this.pickupAllowed,
    this.dropInsideArea,
    this.pickupZoneId,
    this.pickupZoneName,
    this.pickupZoneType,
    this.dropZoneId,
    this.dropZoneName,
    this.dropZoneType,
    this.zonePickupFee,
    this.zoneDropFee,
    this.outsideAreaKm,
    this.outsideAreaFee,
    this.longPickupFeeMax,
    this.fareConfigCityCode,
  });

  final String? cityCode;

  /// false = the pickup is outside every live service area; null = unknown.
  final bool? serviceable;

  /// false = the pickup point is inside a zone where pickups are not allowed.
  final bool? pickupAllowed;

  /// false = the drop is outside the pickup city's service area.
  final bool? dropInsideArea;
  final String? pickupZoneId;
  final String? pickupZoneName;
  final String? pickupZoneType;
  final String? dropZoneId;
  final String? dropZoneName;
  final String? dropZoneType;
  final Money? zonePickupFee;
  final Money? zoneDropFee;
  final double? outsideAreaKm;
  final Money? outsideAreaFee;

  /// Highest long-pickup fee that may be added once a far driver is
  /// assigned; null when the long-pickup fee is switched off.
  final Money? longPickupFeeMax;
  final String? fareConfigCityCode;

  bool get hasZonePickupFee => zonePickupFee?.isPositive ?? false;
  bool get hasZoneDropFee => zoneDropFee?.isPositive ?? false;
  bool get hasOutsideAreaFee => outsideAreaFee?.isPositive ?? false;
  bool get hasLongPickupFee => longPickupFeeMax?.isPositive ?? false;

  factory FareAreaInfo.fromJson(Map<String, dynamic> json) {
    return FareAreaInfo(
      cityCode: readString(json['cityCode']),
      serviceable: readBool(json['serviceable']),
      pickupAllowed: readBool(json['pickupAllowed']),
      dropInsideArea: readBool(json['dropInsideArea']),
      pickupZoneId: readString(json['pickupZoneId']),
      pickupZoneName: readString(json['pickupZoneName']),
      pickupZoneType: readString(json['pickupZoneType']),
      dropZoneId: readString(json['dropZoneId']),
      dropZoneName: readString(json['dropZoneName']),
      dropZoneType: readString(json['dropZoneType']),
      zonePickupFee: readMoney(json['zonePickupFee']),
      zoneDropFee: readMoney(json['zoneDropFee']),
      outsideAreaKm: readDouble(json['outsideAreaKm']),
      outsideAreaFee: readMoney(json['outsideAreaFee']),
      longPickupFeeMax: readMoney(json['longPickupFeeMax']),
      fareConfigCityCode: readString(json['fareConfigCityCode']),
    );
  }
}

class NearbyVehicle {
  const NearbyVehicle({
    required this.driverId,
    required this.point,
    this.driverName,
    this.vehicleType,
    this.vehicleNumber,
    this.vehicleModel,
    this.distanceKm,
  });

  final String driverId;
  final LatLng point;
  final String? driverName;
  final String? vehicleType;
  final String? vehicleNumber;
  final String? vehicleModel;
  final double? distanceKm;

  factory NearbyVehicle.fromJson(Map<String, dynamic> json) {
    return NearbyVehicle(
      driverId: (json['driverId'] ?? '').toString(),
      driverName: json['driverName']?.toString(),
      vehicleType: json['vehicleType']?.toString(),
      vehicleNumber: json['vehicleNumber']?.toString(),
      vehicleModel: json['vehicleModel']?.toString(),
      point: LatLng(
        ((json['latitude'] ?? json['lat'] ?? 0) as num).toDouble(),
        ((json['longitude'] ?? json['lng'] ?? 0) as num).toDouble(),
      ),
      distanceKm: (json['distanceKm'] as num?)?.toDouble(),
    );
  }
}

class DriverLocation {
  const DriverLocation({
    required this.rideId,
    required this.point,
    this.heading,
    this.timestamp,
  });

  final String rideId;
  final LatLng point;
  final double? heading;
  final DateTime? timestamp;

  factory DriverLocation.fromJson(Map<String, dynamic> json) {
    final rawTimestamp = json['timestamp'];
    final timestamp = rawTimestamp is num
        ? DateTime.fromMillisecondsSinceEpoch(rawTimestamp.toInt())
        : DateTime.tryParse(rawTimestamp?.toString() ?? '');
    return DriverLocation(
      rideId: (json['rideId'] ?? json['ride_id'] ?? '').toString(),
      point: LatLng(
        ((json['latitude'] ?? json['lat'] ?? 0) as num).toDouble(),
        ((json['longitude'] ?? json['lng'] ?? 0) as num).toDouble(),
      ),
      heading: ((json['heading'] ?? json['headingDegrees']) as num?)?.toDouble(),
      timestamp: timestamp,
    );
  }
}

class DriverAssignment {
  const DriverAssignment({
    required this.rideId,
    required this.driverId,
    this.driverName,
    this.vehicleType,
    this.vehicleNumber,
    this.otp,
    this.driverLocation,
    this.driverRating,
    this.driverPhotoUrl,
    this.driverPhone,
  });

  final String rideId;
  final String driverId;
  final String? driverName;
  final String? vehicleType;
  final String? vehicleNumber;
  final String? otp;
  final LatLng? driverLocation;
  final double? driverRating;
  final String? driverPhotoUrl;
  final String? driverPhone;

  factory DriverAssignment.fromJson(Map<String, dynamic> json) {
    final lat = (json['driverLat'] as num?)?.toDouble();
    final lng = (json['driverLng'] as num?)?.toDouble();
    return DriverAssignment(
      rideId: (json['rideId'] ?? json['ride_id'] ?? '').toString(),
      driverId: (json['driverId'] ?? json['driver_id'] ?? '').toString(),
      driverName: json['driverName']?.toString(),
      vehicleType: json['vehicleType']?.toString(),
      vehicleNumber: json['vehicleNumber']?.toString(),
      otp: json['otp']?.toString(),
      driverLocation: lat == null || lng == null ? null : LatLng(lat, lng),
      driverRating: (json['driverRating'] as num?)?.toDouble(),
      driverPhotoUrl: json['driverPhotoUrl']?.toString(),
      driverPhone: json['driverPhone']?.toString(),
    );
  }
}
