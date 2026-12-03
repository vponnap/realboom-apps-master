import 'package:flutter/material.dart';
import 'package:flutter_map/flutter_map.dart';
import 'package:latlong2/latlong.dart';

import '../config/app_config.dart';
import 'app_map_controller.dart';
import 'app_map_models.dart';
import 'map_constants.dart';

/// The OpenStreetMap side of [AppMap]: a flutter_map map with raster tiles. Drawn exactly as the screens did before the
/// provider choice existed.
class OsmMapView extends StatefulWidget {
  const OsmMapView({
    super.key,
    required this.initialCenter,
    required this.initialZoom,
    this.markers = const [],
    this.polylines = const [],
    this.controller,
    this.onMapReady,
    this.onCameraIdle,
  });

  final LatLng initialCenter;
  final double initialZoom;
  final List<AppMapMarker> markers;
  final List<AppMapPolyline> polylines;
  final AppMapController? controller;
  final VoidCallback? onMapReady;
  final ValueChanged<LatLng>? onCameraIdle;

  @override
  State<OsmMapView> createState() => _OsmMapViewState();
}

class _OsmMapViewState extends State<OsmMapView> {
  final MapController _map = MapController();

  @override
  void initState() {
    super.initState();
    widget.controller?.attach((point, zoom) => _map.move(point, zoom));
  }

  @override
  void didUpdateWidget(OsmMapView oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.controller != widget.controller) {
      oldWidget.controller?.detach();
      widget.controller?.attach((point, zoom) => _map.move(point, zoom));
    }
  }

  @override
  void dispose() {
    widget.controller?.detach();
    _map.dispose();
    super.dispose();
  }

  /// A drag, fling or programmatic move has ended: report the new centre.
  void _onMapEvent(MapEvent event) {
    if (event is MapEventMoveEnd || event is MapEventFlingAnimationEnd || event is MapEventDoubleTapZoomEnd ||
        event is MapEventScrollWheelZoom || (event is MapEventMove && event.source == MapEventSource.mapController)) {
      widget.onCameraIdle?.call(event.camera.center);
    }
  }

  void _onMapReady() {
    widget.controller?.markReady();
    widget.onMapReady?.call();
  }

  @override
  Widget build(BuildContext context) {
    return FlutterMap(
      mapController: _map,
      options: MapOptions(
        initialCenter: widget.initialCenter,
        initialZoom: widget.initialZoom,
        onMapReady: _onMapReady,
        onMapEvent: widget.onCameraIdle == null ? null : _onMapEvent,
      ),
      children: [
        TileLayer(
          urlTemplate: AppConfig.mapTileUrl,
          userAgentPackageName: MapConstants.osmUserAgentPackage,
        ),
        for (final line in widget.polylines)
          if (line.points.length > 1)
            PolylineLayer(
              polylines: [Polyline(points: line.points, color: line.color, strokeWidth: line.strokeWidth)],
            ),
        MarkerLayer(
          markers: [
            for (final marker in widget.markers)
              Marker(
                point: marker.point,
                width: marker.boxSize,
                height: marker.boxSize,
                child: _OsmMarkerBody(marker: marker),
              ),
          ],
        ),
      ],
    );
  }
}

class _OsmMarkerBody extends StatelessWidget {
  const _OsmMarkerBody({required this.marker});

  final AppMapMarker marker;

  @override
  Widget build(BuildContext context) {
    final icon = Icon(marker.icon, color: marker.color, size: marker.iconSize);
    final frame = marker.frameColor;
    final body = frame == null
        ? icon
        : Container(
            decoration: BoxDecoration(
              color: frame,
              shape: BoxShape.circle,
              boxShadow: [
                BoxShadow(
                  color: MapConstants.markerShadowColor,
                  blurRadius: MapConstants.markerShadowBlur,
                  offset: const Offset(0, MapConstants.markerShadowOffsetY),
                ),
              ],
            ),
            child: icon,
          );
    final tooltip = marker.tooltip;
    return tooltip == null ? body : Tooltip(message: tooltip, child: body);
  }
}
