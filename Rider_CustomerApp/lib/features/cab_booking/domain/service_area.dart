import '../cab_booking_constants.dart';
import 'map_models.dart';

/// Why a ride cannot be booked (or was refused) for service-area reasons.
enum ServiceAreaIssue {
  /// The pickup is outside every live service area.
  notServiceable,

  /// The pickup point is in a zone where pickups are not allowed.
  pickupRestricted,

  /// The drop is outside the service area and such drops are blocked.
  dropOutsideArea,
}

/// Reads the service-area verdict out of the per-vehicle fare estimates.
///
/// Serviceability is a property of the pickup point, so one vehicle type
/// saying `serviceable == false` is enough. `null` fields mean unknown and
/// never block. A drop outside the area is not an issue here: it either
/// carries an outside-area fee (shown as a fee line) or is refused by the
/// ride service at booking time (`RIDE_DROP_OUTSIDE_AREA`).
ServiceAreaIssue? serviceAreaIssueFromEstimates(
    Iterable<FareBreakdown> estimates) {
  final areas = estimates.map((e) => e.area).toList();
  if (areas.any((a) => a.serviceable == false)) {
    return ServiceAreaIssue.notServiceable;
  }
  if (areas.any((a) => a.pickupAllowed == false)) {
    return ServiceAreaIssue.pickupRestricted;
  }
  return null;
}

/// A place the customer can ask for service in: sent with a
/// `RIDE_AREA_NOT_SERVED` refusal when the organization runs through
/// franchises and none covers the pickup city yet. Backend ids and codes,
/// never shown or translated.
class AreaServiceRequest {
  const AreaServiceRequest({
    required this.locationId,
    required this.applicationCode,
  });

  final String locationId;
  final String applicationCode;

  @override
  bool operator ==(Object other) =>
      other is AreaServiceRequest &&
      other.locationId == locationId &&
      other.applicationCode == applicationCode;

  @override
  int get hashCode => Object.hash(locationId, applicationCode);
}

/// Ride-service refusal code to the issue it stands for.
const Map<String, ServiceAreaIssue> kServiceAreaIssueByErrorCode = {
  RideAreaErrorCodes.notServiceable: ServiceAreaIssue.notServiceable,
  RideAreaErrorCodes.dropOutsideArea: ServiceAreaIssue.dropOutsideArea,
  RideAreaErrorCodes.pickupRestricted: ServiceAreaIssue.pickupRestricted,
  RideAreaErrorCodes.areaNotServed: ServiceAreaIssue.notServiceable,
};
