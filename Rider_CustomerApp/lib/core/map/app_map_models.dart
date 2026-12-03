import 'dart:ui' show Color;

import 'package:flutter/widgets.dart' show IconData;
import 'package:latlong2/latlong.dart';

/// A marker, described without saying which map library draws it. Points are latlong2 [LatLng], the type the booking
/// models already use; the Google side converts them.
class AppMapMarker {
  const AppMapMarker({
    required this.id,
    required this.point,
    required this.icon,
    required this.color,
    this.iconSize = 30,
    this.boxSize = 40,
    this.frameColor,
    this.tooltip,
  });

  /// Stable within one map; Google needs it to tell markers apart between redraws.
  final String id;
  final LatLng point;
  final IconData icon;
  final Color color;
  final double iconSize;

  /// Size of the square the marker is drawn in, in logical pixels.
  final double boxSize;

  /// When set, the icon sits on a round card of this colour with a soft shadow.
  final Color? frameColor;

  /// Plain text shown when the marker is held (OpenStreetMap) or tapped (Google).
  final String? tooltip;
}

class AppMapPolyline {
  const AppMapPolyline({required this.points, required this.color, this.strokeWidth = 5});

  final List<LatLng> points;
  final Color color;
  final double strokeWidth;
}
