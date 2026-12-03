import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart' as g;
import 'package:latlong2/latlong.dart';

import 'app_map_controller.dart';
import 'app_map_models.dart';
import 'google_map_mapping.dart';
import 'marker_bitmap.dart';

/// The Google Maps side of [AppMap]. Markers are drawn into bitmaps once and reused; until a bitmap is ready the marker
/// shows Google's default pin.
class GoogleMapView extends StatefulWidget {
  const GoogleMapView({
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
  State<GoogleMapView> createState() => _GoogleMapViewState();
}

class _GoogleMapViewState extends State<GoogleMapView> {
  final Map<String, g.BitmapDescriptor> _icons = {};
  final Set<String> _rendering = {};
  g.GoogleMapController? _map;
  double _pixelRatio = 2;
  LatLng? _cameraTarget;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _pixelRatio = MediaQuery.devicePixelRatioOf(context);
    _renderMissingIcons();
  }

  @override
  void didUpdateWidget(GoogleMapView oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.controller != widget.controller) {
      oldWidget.controller?.detach();
      _attachController();
    }
    _renderMissingIcons();
  }

  @override
  void dispose() {
    widget.controller?.detach();
    _map?.dispose();
    super.dispose();
  }

  Future<void> _renderMissingIcons() async {
    for (final marker in widget.markers) {
      final key = markerBitmapKey(marker);
      if (_icons.containsKey(key) || !_rendering.add(key)) continue;
      try {
        final icon = await renderMarkerBitmap(marker, devicePixelRatio: _pixelRatio);
        if (!mounted) return;
        setState(() => _icons[key] = icon);
      } catch (error) {
        // The marker keeps Google's default pin; a drawing problem must never break the screen.
        debugPrint('[map] could not draw marker ${marker.id}: $error');
      } finally {
        _rendering.remove(key);
      }
    }
  }

  void _attachController() {
    final map = _map;
    if (map == null) return;
    widget.controller?.attach(
      (point, zoom) => map.animateCamera(g.CameraUpdate.newLatLngZoom(toGoogleLatLng(point), zoom)),
    );
    widget.controller?.markReady();
  }

  void _onMapCreated(g.GoogleMapController map) {
    _map = map;
    _attachController();
    widget.onMapReady?.call();
  }

  @override
  Widget build(BuildContext context) {
    return g.GoogleMap(
      initialCameraPosition: g.CameraPosition(
        target: toGoogleLatLng(widget.initialCenter),
        zoom: widget.initialZoom,
      ),
      onMapCreated: _onMapCreated,
      onCameraMove: widget.onCameraIdle == null
          ? null
          : (position) => _cameraTarget = LatLng(position.target.latitude, position.target.longitude),
      onCameraIdle: widget.onCameraIdle == null
          ? null
          : () => widget.onCameraIdle!(_cameraTarget ?? widget.initialCenter),
      markers: toGoogleMarkers(widget.markers, _icons),
      polylines: toGooglePolylines(widget.polylines),
      zoomControlsEnabled: false,
      mapToolbarEnabled: false,
      myLocationButtonEnabled: false,
    );
  }
}
