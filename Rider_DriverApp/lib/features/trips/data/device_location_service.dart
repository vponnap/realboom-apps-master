import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:geolocator/geolocator.dart';

import '../domain/location_fix.dart';
import '../domain/trip_action_constants.dart';

/// The device's GPS, behind an interface so screens and tests do not talk to
/// the geolocator plugin directly.
abstract class DeviceLocationService {
  /// True once location permission is granted (asks for it when it can).
  Future<bool> ensurePermission();

  /// A fresh fix, or why there is none.
  Future<LocationFixResult> currentFix({Duration timeLimit = TripActionConfig.fixTimeout});

  /// Continuous positions while a screen is open.
  Stream<Position> positions();
}

final deviceLocationServiceProvider = Provider<DeviceLocationService>((ref) {
  return GeolocatorLocationService();
});

/// [DeviceLocationService] on top of the geolocator plugin.
class GeolocatorLocationService implements DeviceLocationService {
  @override
  Future<bool> ensurePermission() async {
    var permission = await Geolocator.checkPermission();
    if (permission == LocationPermission.denied) {
      permission = await Geolocator.requestPermission();
    }
    return permission == LocationPermission.always || permission == LocationPermission.whileInUse;
  }

  @override
  Future<LocationFixResult> currentFix({Duration timeLimit = TripActionConfig.fixTimeout}) async {
    try {
      if (!await Geolocator.isLocationServiceEnabled()) {
        return const LocationFixResult.unavailable(LocationUnavailableReason.serviceDisabled);
      }
      if (!await ensurePermission()) {
        return const LocationFixResult.unavailable(LocationUnavailableReason.permissionDenied);
      }
      final position = await Geolocator.getCurrentPosition(
        locationSettings: LocationSettings(accuracy: LocationAccuracy.high, timeLimit: timeLimit),
      );
      return LocationFixResult.fix(fixFromPosition(position));
    } catch (_) {
      // Timeout or plugin error: fall back to the last known position when it is recent.
      return _lastKnown();
    }
  }

  Future<LocationFixResult> _lastKnown() async {
    if (kIsWeb) return const LocationFixResult.unavailable(LocationUnavailableReason.noSignal);
    try {
      final last = await Geolocator.getLastKnownPosition();
      if (last != null) {
        final fix = fixFromPosition(last);
        if (fix.isFresh(DateTime.now(), TripActionConfig.reuseFixMaxAge)) return LocationFixResult.fix(fix);
      }
    } catch (_) {
      // No last position either.
    }
    return const LocationFixResult.unavailable(LocationUnavailableReason.noSignal);
  }

  @override
  Stream<Position> positions() => Geolocator.getPositionStream(
        locationSettings: const LocationSettings(accuracy: LocationAccuracy.high, distanceFilter: 10),
      );
}

/// The fix body for a geolocator [Position].
LocationFix fixFromPosition(Position position) => LocationFix(
      lat: position.latitude,
      lng: position.longitude,
      accuracyMeters: position.accuracy,
      capturedAt: position.timestamp,
    );
