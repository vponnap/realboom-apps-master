import 'dart:ui';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart' as g;
import 'package:latlong2/latlong.dart';
import 'package:rider_customerapp/core/map/app_map_models.dart';
import 'package:rider_customerapp/core/map/google_map_mapping.dart';

AppMapMarker _marker(
  String id, {
  LatLng point = const LatLng(12.5, 77.5),
  IconData icon = Icons.local_taxi,
  Color color = const Color(0xFF112233),
  double iconSize = 30,
  double boxSize = 40,
  Color? frameColor,
  String? tooltip,
}) =>
    AppMapMarker(
      id: id,
      point: point,
      icon: icon,
      color: color,
      iconSize: iconSize,
      boxSize: boxSize,
      frameColor: frameColor,
      tooltip: tooltip,
    );

void main() {
  test('converts a point to a Google point with the same coordinates', () {
    final converted = toGoogleLatLng(const LatLng(12.97, 77.59));

    expect(converted.latitude, 12.97);
    expect(converted.longitude, 77.59);
  });

  group('polylines', () {
    test('keeps the points, colour and rounded width of each line', () {
      final lines = toGooglePolylines([
        const AppMapPolyline(
          points: [LatLng(1, 2), LatLng(3, 4), LatLng(5, 6)],
          color: Color(0xFF00FF00),
          strokeWidth: 5.6,
        ),
      ]);

      final line = lines.single;
      expect(line.points, [const g.LatLng(1, 2), const g.LatLng(3, 4), const g.LatLng(5, 6)]);
      expect(line.color, const Color(0xFF00FF00));
      expect(line.width, 6);
    });

    test('skips a line with fewer than two points, as the OpenStreetMap side does', () {
      final lines = toGooglePolylines([
        const AppMapPolyline(points: [LatLng(1, 2)], color: Color(0xFF000000)),
        const AppMapPolyline(points: [], color: Color(0xFF000000)),
      ]);

      expect(lines, isEmpty);
    });

    test('gives each line its own id', () {
      final lines = toGooglePolylines([
        const AppMapPolyline(points: [LatLng(1, 2), LatLng(3, 4)], color: Color(0xFF000000)),
        const AppMapPolyline(points: [LatLng(5, 6), LatLng(7, 8)], color: Color(0xFF000000)),
      ]);

      expect(lines.map((l) => l.polylineId.value).toSet(), hasLength(2));
    });
  });

  group('markerBitmapKey', () {
    test('is the same for markers that look the same, wherever they are', () {
      final a = _marker('a', point: const LatLng(1, 1));
      final b = _marker('b', point: const LatLng(2, 2), tooltip: 'other text');

      expect(markerBitmapKey(a), markerBitmapKey(b));
    });

    test('differs when the icon, colour, size or frame differs', () {
      final base = markerBitmapKey(_marker('a'));

      expect(markerBitmapKey(_marker('a', icon: Icons.trip_origin)), isNot(base));
      expect(markerBitmapKey(_marker('a', color: const Color(0xFFFF0000))), isNot(base));
      expect(markerBitmapKey(_marker('a', iconSize: 26)), isNot(base));
      expect(markerBitmapKey(_marker('a', boxSize: 48)), isNot(base));
      expect(markerBitmapKey(_marker('a', frameColor: const Color(0xFFFFFFFF))), isNot(base));
    });
  });

  group('markers', () {
    test('places each marker at its point, centred on it, with its tooltip as the title', () {
      final markers = toGoogleMarkers([
        _marker('vehicle-0', point: const LatLng(12.5, 77.5), tooltip: 'Dzire - KA01 - 0.4 km away'),
      ], {});

      final marker = markers.single;
      expect(marker.markerId.value, 'vehicle-0');
      expect(marker.position, const g.LatLng(12.5, 77.5));
      expect(marker.anchor, const Offset(0.5, 0.5));
      expect(marker.infoWindow.title, 'Dzire - KA01 - 0.4 km away');
    });

    test('has no info window for a marker without a tooltip', () {
      final marker = toGoogleMarkers([_marker('pickup')], {}).single;

      expect(marker.infoWindow, g.InfoWindow.noText);
    });

    test('uses the drawn bitmap of a marker, and the default pin until it is ready', () {
      final drawn = g.BitmapDescriptor.defaultMarkerWithHue(120);
      final ready = _marker('ready');
      final waiting = _marker('waiting', icon: Icons.trip_origin);

      final markers = toGoogleMarkers([ready, waiting], {markerBitmapKey(ready): drawn});

      final byId = {for (final m in markers) m.markerId.value: m};
      expect(byId['ready']!.icon, drawn);
      expect(byId['waiting']!.icon, g.BitmapDescriptor.defaultMarker);
    });

    test('keeps one marker per id', () {
      final markers = toGoogleMarkers([_marker('same'), _marker('same', point: const LatLng(1, 1))], {});

      expect(markers, hasLength(1));
    });
  });
}
