import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart' show BitmapDescriptor;

import 'app_map_models.dart';
import 'map_constants.dart';

/// Draws a marker (its icon, on a round card when [AppMapMarker.frameColor] is set) into a bitmap Google can show.
/// Google Maps cannot place Flutter widgets on the map, so the same icons the OpenStreetMap side shows are painted here.
Future<BitmapDescriptor> renderMarkerBitmap(AppMapMarker marker, {double devicePixelRatio = 2}) async {
  final size = marker.boxSize;
  final recorder = ui.PictureRecorder();
  final canvas = ui.Canvas(recorder)..scale(devicePixelRatio);
  final center = Offset(size / 2, size / 2);

  final frame = marker.frameColor;
  if (frame != null) {
    final radius = size / 2 - MapConstants.googleFrameInset;
    canvas.drawCircle(
      center.translate(0, MapConstants.googleShadowOffsetY),
      radius,
      ui.Paint()
        ..color = MapConstants.markerShadowColor
        ..maskFilter = const ui.MaskFilter.blur(ui.BlurStyle.normal, MapConstants.googleShadowBlur),
    );
    canvas.drawCircle(center, radius, ui.Paint()..color = frame);
  }

  final glyph = TextPainter(
    text: TextSpan(
      text: String.fromCharCode(marker.icon.codePoint),
      style: TextStyle(
        fontSize: marker.iconSize,
        fontFamily: marker.icon.fontFamily,
        package: marker.icon.fontPackage,
        color: marker.color,
      ),
    ),
    textDirection: TextDirection.ltr,
  )..layout();
  glyph.paint(canvas, center - Offset(glyph.width / 2, glyph.height / 2));

  final pixels = (size * devicePixelRatio).round();
  final image = await recorder.endRecording().toImage(pixels, pixels);
  final data = await image.toByteData(format: ui.ImageByteFormat.png);
  return BitmapDescriptor.bytes(data!.buffer.asUint8List(), width: size, height: size);
}
