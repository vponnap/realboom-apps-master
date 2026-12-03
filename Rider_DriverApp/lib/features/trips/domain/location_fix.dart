import 'package:latlong2/latlong.dart';

/// The location fix body sent on driver-arriving, driver-arrived, start,
/// complete and early-drop (docs/RIDE_COMPLETION_SHARING_SUPPORT_CASH.md 7.1).
/// Either a GPS position, an override reason (when there is no usable
/// position), or both.
class LocationFix {
  const LocationFix({
    this.lat,
    this.lng,
    this.accuracyMeters,
    this.capturedAt,
    this.overrideReason,
    this.overrideNote,
  });

  final double? lat;
  final double? lng;
  final double? accuracyMeters;
  final DateTime? capturedAt;
  final String? overrideReason;
  final String? overrideNote;

  bool get hasPosition => lat != null && lng != null;

  LatLng? get point => hasPosition ? LatLng(lat!, lng!) : null;

  /// True when the position was captured within [maxAge] of [now].
  bool isFresh(DateTime now, Duration maxAge) {
    final at = capturedAt;
    return hasPosition && at != null && now.difference(at).abs() <= maxAge;
  }

  /// This fix with an override reason (and note) added.
  LocationFix withOverride(String reason, {String? note}) => LocationFix(
        lat: lat,
        lng: lng,
        accuracyMeters: accuracyMeters,
        capturedAt: capturedAt,
        overrideReason: reason,
        overrideNote: note,
      );

  /// Request body; absent values are left out.
  Map<String, dynamic> toJson() => {
        if (lat != null) 'lat': lat,
        if (lng != null) 'lng': lng,
        if (accuracyMeters != null) 'accuracyMeters': accuracyMeters,
        if (capturedAt != null) 'capturedAt': capturedAt!.toUtc().toIso8601String(),
        if (overrideReason != null) 'overrideReason': overrideReason,
        if (overrideNote != null && overrideNote!.isNotEmpty) 'overrideNote': overrideNote,
      };
}

/// Why the device could not give a position.
enum LocationUnavailableReason { serviceDisabled, permissionDenied, noSignal }

/// A fix, or the reason there is none.
class LocationFixResult {
  const LocationFixResult.fix(LocationFix this.fix) : unavailable = null;

  const LocationFixResult.unavailable(LocationUnavailableReason this.unavailable) : fix = null;

  final LocationFix? fix;
  final LocationUnavailableReason? unavailable;

  bool get hasFix => fix != null && fix!.hasPosition;
}
