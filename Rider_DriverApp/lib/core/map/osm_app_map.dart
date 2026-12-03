import 'package:flutter/material.dart';
import 'package:flutter_map/flutter_map.dart';
import 'package:latlong2/latlong.dart';

import '../config/app_config.dart';
import 'map_constants.dart';
import 'map_models.dart';

/// The OpenStreetMap side of [AppMap]: flutter_map with raster tiles. Looks and behaves as the screens did before the
/// provider switch existed.
class OsmAppMap extends StatefulWidget {
  const OsmAppMap({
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
  State<OsmAppMap> createState() => _OsmAppMapState();
}

class _OsmAppMapState extends State<OsmAppMap> {
  final MapController _mapController = MapController();

  @override
  void dispose() {
    widget.controller?.detach();
    super.dispose();
  }

  void _onMapReady() {
    widget.controller?.attach((point, zoom) => _mapController.move(point, zoom));
    widget.onMapReady?.call();
  }

  InteractionOptions get _interaction {
    switch (widget.interaction) {
      case AppMapInteraction.none:
        return const InteractionOptions(flags: InteractiveFlag.none);
      case AppMapInteraction.panZoom:
        return const InteractionOptions(flags: InteractiveFlag.pinchZoom | InteractiveFlag.drag);
      case AppMapInteraction.full:
        return const InteractionOptions();
    }
  }

  @override
  Widget build(BuildContext context) {
    final fit = widget.fitPoints;
    final fitCamera = fit != null && fit.length >= 2
        ? CameraFit.bounds(bounds: LatLngBounds.fromPoints(fit), padding: EdgeInsets.all(widget.fitPadding))
        : null;
    final lines = widget.polylines.where((l) => l.points.length >= 2).toList();

    return FlutterMap(
      mapController: _mapController,
      options: MapOptions(
        initialCenter: widget.initialCenter,
        initialZoom: widget.initialZoom,
        initialCameraFit: fitCamera,
        interactionOptions: _interaction,
        onMapReady: _onMapReady,
      ),
      children: [
        TileLayer(urlTemplate: AppConfig.mapTileUrl, userAgentPackageName: MapConstants.tileUserAgentPackage),
        if (lines.isNotEmpty)
          PolylineLayer(polylines: [
            for (final l in lines) Polyline(points: l.points, color: l.color, strokeWidth: l.width),
          ]),
        if (widget.markers.isNotEmpty)
          MarkerLayer(markers: [
            for (final m in widget.markers)
              Marker(
                point: m.point,
                width: m.size,
                height: m.size,
                child: m.child ?? Icon(Icons.location_on, color: m.color, size: m.size * 0.8),
              ),
          ]),
      ],
    );
  }
}
