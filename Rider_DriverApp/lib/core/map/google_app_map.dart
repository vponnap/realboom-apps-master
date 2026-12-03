import 'package:flutter/material.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart' as gmaps;
import 'package:latlong2/latlong.dart';

import 'map_models.dart';
import 'map_utils.dart';

gmaps.LatLng _toGoogle(LatLng p) => gmaps.LatLng(p.latitude, p.longitude);

/// The Google Maps side of [AppMap]. Markers are standard pins tinted with the marker's colour (Google markers cannot
/// host widgets); everything else follows the same inputs as the OpenStreetMap side.
class GoogleAppMap extends StatefulWidget {
  const GoogleAppMap({
    super.key,
    required this.initialCenter,
    required this.initialZoom,
    required this.markers,
    required this.polylines,
    required this.interaction,
    this.controller,
    this.fitPoints,
    this.fitPadding = 28,
    this.onMapReady,
  });

  final LatLng initialCenter;
  final double initialZoom;
  final List<AppMapMarker> markers;
  final List<AppMapPolyline> polylines;
  final AppMapInteraction interaction;
  final AppMapController? controller;
  final List<LatLng>? fitPoints;
  final double fitPadding;
  final VoidCallback? onMapReady;

  @override
  State<GoogleAppMap> createState() => _GoogleAppMapState();
}

class _GoogleAppMapState extends State<GoogleAppMap> {
  gmaps.GoogleMapController? _map;

  @override
  void dispose() {
    widget.controller?.detach();
    _map = null;
    super.dispose();
  }

  void _onCreated(gmaps.GoogleMapController map) {
    _map = map;
    widget.controller?.attach(
      (point, zoom) => _map?.moveCamera(gmaps.CameraUpdate.newLatLngZoom(_toGoogle(point), zoom)),
    );
    _fitInitialPoints(map);
    widget.onMapReady?.call();
  }

  /// Google has no "initial fit"; fit once the map exists. A fit before the map has a size throws, in which case the
  /// initial camera (centred on the points) stays.
  void _fitInitialPoints(gmaps.GoogleMapController map) {
    final points = widget.fitPoints ?? const <LatLng>[];
    final corners = cornersOf(points);
    if (corners == null || points.length < 2) return;
    WidgetsBinding.instance.addPostFrameCallback((_) async {
      try {
        await map.moveCamera(gmaps.CameraUpdate.newLatLngBounds(
          gmaps.LatLngBounds(southwest: _toGoogle(corners.southWest), northeast: _toGoogle(corners.northEast)),
          widget.fitPadding,
        ));
      } catch (_) {
        // Keep the initial camera.
      }
    });
  }

  @override
  Widget build(BuildContext context) {
    final interactive = widget.interaction != AppMapInteraction.none;
    final lines = widget.polylines.where((l) => l.points.length >= 2).toList();
    final points = widget.fitPoints ?? const <LatLng>[];
    final start = points.length >= 2 ? (centerOf(points) ?? widget.initialCenter) : widget.initialCenter;
    return gmaps.GoogleMap(
      initialCameraPosition: gmaps.CameraPosition(target: _toGoogle(start), zoom: widget.initialZoom),
      onMapCreated: _onCreated,
      zoomControlsEnabled: false,
      myLocationButtonEnabled: false,
      mapToolbarEnabled: false,
      compassEnabled: false,
      tiltGesturesEnabled: false,
      rotateGesturesEnabled: widget.interaction == AppMapInteraction.full,
      scrollGesturesEnabled: interactive,
      zoomGesturesEnabled: interactive,
      markers: {
        for (final m in widget.markers)
          gmaps.Marker(
            markerId: gmaps.MarkerId(m.id),
            position: _toGoogle(m.point),
            icon: gmaps.BitmapDescriptor.defaultMarkerWithHue(markerHueOf(m.color)),
          ),
      },
      polylines: {
        for (var i = 0; i < lines.length; i++)
          gmaps.Polyline(
            polylineId: gmaps.PolylineId('line$i'),
            points: [for (final p in lines[i].points) _toGoogle(p)],
            color: lines[i].color,
            width: lines[i].width.round(),
          ),
      },
    );
  }
}
