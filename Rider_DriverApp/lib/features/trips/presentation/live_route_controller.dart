import 'package:latlong2/latlong.dart';

import '../domain/route_info.dart';
import '../domain/trip_navigation.dart';

/// Keeps the routed path from the driver to a target (pickup before the OTP, drop after it) current without
/// re-requesting on every GPS ping: the route is fetched again only after the driver moved [refreshMeters] from where
/// the last one was requested, or when the target changes. A failed fetch keeps the last route.
class LiveRouteController {
  LiveRouteController({
    required Future<RouteInfo?> Function(LatLng from, LatLng to) fetch,
    required void Function() onChanged,
    this.refreshMeters = TripNavigationConstants.routeRefreshMeters,
  })  : _fetch = fetch,
        _onChanged = onChanged;

  final Future<RouteInfo?> Function(LatLng from, LatLng to) _fetch;
  final void Function() _onChanged;
  final double refreshMeters;
  final Distance _distance = const Distance();

  RouteInfo? _route;
  LatLng? _lastOrigin;
  LatLng? _target;
  bool _inFlight = false;
  bool _disposed = false;

  /// The last routed path, or null before the first successful fetch.
  RouteInfo? get route => _route;

  /// The line to draw: the routed path, or a straight line from [driver] to [target] until there is one.
  List<LatLng> lineTo(LatLng? driver, LatLng? target) {
    final path = _route?.path;
    if (path != null && path.length >= 2 && target == _target) return path;
    return [if (driver != null) driver, if (target != null) target];
  }

  /// The driver is at [from]: fetch the route to [to] when it is due.
  Future<void> update(LatLng from, LatLng? to) async {
    if (to == null || _inFlight || _disposed) return;
    if (to != _target) {
      _target = to;
      _route = null;
      _lastOrigin = null;
    }
    final last = _lastOrigin;
    if (last != null && _distance.as(LengthUnit.Meter, last, from) < refreshMeters) return;
    _inFlight = true;
    _lastOrigin = from;
    try {
      final route = await _fetch(from, to);
      if (_disposed || route == null || to != _target) return;
      _route = route;
      _onChanged();
    } catch (_) {
      // Rate limit or offline: keep whatever route or straight line was showing.
    } finally {
      _inFlight = false;
    }
  }

  void dispose() => _disposed = true;
}
