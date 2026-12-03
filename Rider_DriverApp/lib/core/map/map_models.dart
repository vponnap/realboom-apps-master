import 'package:flutter/widgets.dart';
import 'package:latlong2/latlong.dart';

/// What a screen can put on a map, independent of the library drawing it. Positions are latlong2 [LatLng]s; the
/// Google implementation converts them. Screens import this, never flutter_map or google_maps_flutter.

/// How much the driver can move the map with their fingers.
enum AppMapInteraction {
  /// A fixed preview.
  none,

  /// Drag and pinch-zoom, no rotation.
  panZoom,

  /// Everything the library offers (including rotation).
  full,
}

/// A pin. On OpenStreetMap the [child] widget is drawn as is (so the look is unchanged); Google markers cannot host
/// widgets, so there a standard pin in [color] is drawn instead.
@immutable
class AppMapMarker {
  const AppMapMarker({
    required this.id,
    required this.point,
    required this.color,
    this.child,
    this.size = 40,
  });

  /// Stable per marker, so a redraw updates it instead of adding another.
  final String id;
  final LatLng point;
  final Color color;
  final Widget? child;
  final double size;
}

/// A route line.
@immutable
class AppMapPolyline {
  const AppMapPolyline({required this.points, required this.color, this.width = 4});

  final List<LatLng> points;
  final Color color;
  final double width;
}

/// Lets a screen move the camera of the map it shows, whichever library draws it.
class AppMapController {
  void Function(LatLng point, double zoom)? _mover;

  /// True once a map is attached and ready.
  bool get isReady => _mover != null;

  /// Called by the map widget; a screen does not call this.
  void attach(void Function(LatLng point, double zoom) mover) => _mover = mover;

  /// Called by the map widget when it goes away.
  void detach() => _mover = null;

  /// Centres the map on [point] at [zoom]. Does nothing until the map is ready.
  void moveTo(LatLng point, double zoom) => _mover?.call(point, zoom);
}
