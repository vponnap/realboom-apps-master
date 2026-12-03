import 'package:flutter/widgets.dart';
import 'package:latlong2/latlong.dart';

import 'app_map_controller.dart';
import 'app_map_models.dart';
import 'google_map_view.dart';
import 'map_provider.dart';
import 'osm_map_view.dart';

/// A map that screens use without knowing which library draws it: OpenStreetMap or Google Maps, chosen by the build
/// (`--dart-define=MAP_PROVIDER=osm|google`, see [resolveMapProvider]). Screens describe markers and lines with the
/// neutral models and move the map through an [AppMapController].
class AppMap extends StatelessWidget {
  const AppMap({
    super.key,
    required this.initialCenter,
    this.initialZoom = 14,
    this.markers = const [],
    this.polylines = const [],
    this.controller,
    this.onMapReady,
    this.provider,
    this.onCameraIdle,
  });

  final LatLng initialCenter;
  final double initialZoom;
  final List<AppMapMarker> markers;
  final List<AppMapPolyline> polylines;
  final AppMapController? controller;

  /// Called once the map is on screen and can be moved.
  final VoidCallback? onMapReady;

  /// Overrides the provider of the build. For tests.
  final MapProvider? provider;

  /// Called with the map centre each time the map stops moving (after a drag, fling or animated move); used by the
  /// choose-on-map screen to name the point under its fixed pin.
  final ValueChanged<LatLng>? onCameraIdle;

  @override
  Widget build(BuildContext context) {
    return switch (provider ?? MapProviderSelection.current) {
      MapProvider.google => GoogleMapView(
          initialCenter: initialCenter,
          initialZoom: initialZoom,
          markers: markers,
          polylines: polylines,
          controller: controller,
          onMapReady: onMapReady,
          onCameraIdle: onCameraIdle,
        ),
      MapProvider.osm => OsmMapView(
          initialCenter: initialCenter,
          initialZoom: initialZoom,
          markers: markers,
          polylines: polylines,
          controller: controller,
          onMapReady: onMapReady,
          onCameraIdle: onCameraIdle,
        ),
    };
  }
}
