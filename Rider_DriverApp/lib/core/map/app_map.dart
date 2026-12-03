import 'package:flutter/material.dart';
import 'package:latlong2/latlong.dart';

import 'google_app_map.dart';
import 'map_constants.dart';
import 'map_models.dart';
import 'map_provider.dart';
import 'osm_app_map.dart';

/// The one map widget the screens use. It draws with OpenStreetMap or Google Maps depending on the build (see
/// [MapProviderResolver]); a screen never imports either library.
class AppMap extends StatelessWidget {
  const AppMap({
    super.key,
    this.controller,
    this.initialCenter = MapConstants.defaultCenter,
    this.initialZoom = MapConstants.defaultZoom,
    this.markers = const [],
    this.polylines = const [],
    this.interaction = AppMapInteraction.full,
    this.fitPoints,
    this.fitPadding = 28,
    this.onMapReady,
    this.providerOverride,
  });

  /// Moves the camera after the map is ready.
  final AppMapController? controller;
  final LatLng initialCenter;
  final double initialZoom;
  final List<AppMapMarker> markers;
  final List<AppMapPolyline> polylines;
  final AppMapInteraction interaction;

  /// When given (two or more points), the map opens fitted to them instead of at [initialCenter] / [initialZoom].
  final List<LatLng>? fitPoints;
  final double fitPadding;

  /// Called once the map can be moved.
  final VoidCallback? onMapReady;

  /// For tests: draw with this provider instead of the build's.
  final MapProvider? providerOverride;

  @override
  Widget build(BuildContext context) {
    final provider = providerOverride ?? MapProviderResolver.current;
    switch (provider) {
      case MapProvider.google:
        return GoogleAppMap(
          controller: controller,
          initialCenter: initialCenter,
          initialZoom: initialZoom,
          markers: markers,
          polylines: polylines,
          interaction: interaction,
          fitPoints: fitPoints,
          fitPadding: fitPadding,
          onMapReady: onMapReady,
        );
      case MapProvider.osm:
        return OsmAppMap(
          controller: controller,
          initialCenter: initialCenter,
          initialZoom: initialZoom,
          markers: markers,
          polylines: polylines,
          interaction: interaction,
          fitPoints: fitPoints,
          fitPadding: fitPadding,
          onMapReady: onMapReady,
        );
    }
  }
}
