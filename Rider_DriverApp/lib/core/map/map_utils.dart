import 'package:flutter/widgets.dart';
import 'package:latlong2/latlong.dart';

/// Pure helpers of the map layer, kept apart so they can be tested without a map.

/// The hue (0..360) of [color], for the standard Google Maps pin, which can only be tinted by hue.
double markerHueOf(Color color) => HSVColor.fromColor(color).hue;

/// South-west and north-east corners of the smallest box holding [points]; null when there are none.
({LatLng southWest, LatLng northEast})? cornersOf(List<LatLng> points) {
  if (points.isEmpty) return null;
  var south = points.first.latitude, north = points.first.latitude;
  var west = points.first.longitude, east = points.first.longitude;
  for (final p in points) {
    if (p.latitude < south) south = p.latitude;
    if (p.latitude > north) north = p.latitude;
    if (p.longitude < west) west = p.longitude;
    if (p.longitude > east) east = p.longitude;
  }
  return (southWest: LatLng(south, west), northEast: LatLng(north, east));
}

/// The middle of the box holding [points]; null when there are none.
LatLng? centerOf(List<LatLng> points) {
  final corners = cornersOf(points);
  if (corners == null) return null;
  return LatLng(
    (corners.southWest.latitude + corners.northEast.latitude) / 2,
    (corners.southWest.longitude + corners.northEast.longitude) / 2,
  );
}
