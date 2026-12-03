import 'dart:ui' show Offset;

import 'package:google_maps_flutter/google_maps_flutter.dart' as g;
import 'package:latlong2/latlong.dart';

import 'app_map_models.dart';

/// Turns the neutral map description into Google Maps objects. Pure functions, so they are tested without a device.

g.LatLng toGoogleLatLng(LatLng point) => g.LatLng(point.latitude, point.longitude);

Set<g.Polyline> toGooglePolylines(List<AppMapPolyline> polylines) => {
      for (var i = 0; i < polylines.length; i++)
        if (polylines[i].points.length > 1)
          g.Polyline(
            polylineId: g.PolylineId('line-$i'),
            points: polylines[i].points.map(toGoogleLatLng).toList(),
            color: polylines[i].color,
            width: polylines[i].strokeWidth.round(),
          ),
    };

/// Markers that look the same share one bitmap; this is what they are told apart by.
String markerBitmapKey(AppMapMarker marker) =>
    '${marker.icon.codePoint}-${marker.color.toARGB32()}-${marker.iconSize}-${marker.boxSize}-${marker.frameColor?.toARGB32()}';

/// [icons] holds the bitmaps drawn so far (by [markerBitmapKey]); a marker whose bitmap is not ready yet is drawn with
/// Google's default pin and replaced when it is.
Set<g.Marker> toGoogleMarkers(List<AppMapMarker> markers, Map<String, g.BitmapDescriptor> icons) => {
      for (final marker in markers)
        g.Marker(
          markerId: g.MarkerId(marker.id),
          position: toGoogleLatLng(marker.point),
          icon: icons[markerBitmapKey(marker)] ?? g.BitmapDescriptor.defaultMarker,
          // A round marker is centred on its point, like the OpenStreetMap side; Google's default anchor is the bottom.
          anchor: const Offset(0.5, 0.5),
          infoWindow: marker.tooltip == null ? g.InfoWindow.noText : g.InfoWindow(title: marker.tooltip),
        ),
    };
