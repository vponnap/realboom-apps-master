import 'package:latlong2/latlong.dart';

import 'map_constants.dart';

/// Lets a screen move the map it shows, whichever library draws it. The map view binds itself to the controller when it
/// is created; until then, and after it is gone, [moveTo] does nothing.
class AppMapController {
  void Function(LatLng point, double zoom)? _mover;
  bool _ready = false;

  /// True once the map is on screen and can be moved.
  bool get isReady => _ready;

  void moveTo(LatLng point, [double zoom = MapConstants.defaultFollowZoom]) {
    if (!_ready) return;
    _mover?.call(point, zoom);
  }

  /// For map views: how to move the map they draw.
  void attach(void Function(LatLng point, double zoom) mover) {
    _mover = mover;
  }

  /// For map views: the map can now be moved.
  void markReady() {
    _ready = true;
  }

  /// For map views: the map is gone.
  void detach() {
    _mover = null;
    _ready = false;
  }
}
