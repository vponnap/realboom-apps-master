// Launcher-icon generator (not a test). It renders the BEST RIDE wordmark and OVERWRITES the launcher icons of
// Rider_CustomerApp and Rider_DriverApp (android/app/src/main/res) plus scratch_preview_flat.png. Run it on purpose
// from Rider_DriverApp with: flutter test tool/generate_launcher_icons.dart (needs C:/Windows/Fonts/arialbd.ttf).
// Kept out of test/ so a plain `flutter test` no longer rewrites committed icons.

import 'dart:io';
import 'dart:typed_data';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

const _green = Color(0xFF0B6E4F);
const _gold = Color(0xFFD4A017);

Future<void> _loadFont(String family, String path) async {
  final bytes = await File(path).readAsBytes();
  final loader = FontLoader(family);
  loader.addFont(Future.value(ByteData.view(bytes.buffer)));
  await loader.load();
}

Widget _bestRideStack() {
  return Column(
    mainAxisSize: MainAxisSize.min,
    crossAxisAlignment: CrossAxisAlignment.center,
    children: const [
      Text(
        'BEST',
        style: TextStyle(
          fontFamily: 'IconFont',
          color: _green,
          fontWeight: FontWeight.w900,
          fontSize: 60,
          letterSpacing: 1,
          height: 1.0,
        ),
      ),
      Text(
        'RIDE',
        style: TextStyle(
          fontFamily: 'IconFont',
          color: _gold,
          fontWeight: FontWeight.w900,
          fontSize: 60,
          letterSpacing: 1,
          height: 1.0,
        ),
      ),
    ],
  );
}

/// Flattened legacy launcher icon: white square, BEST/RIDE stacked text.
Widget _flatIcon(double size) {
  return Container(
    width: size,
    height: size,
    color: const Color(0xFFFFFFFF),
    padding: EdgeInsets.all(size * 0.12),
    child: FittedBox(fit: BoxFit.contain, child: _bestRideStack()),
  );
}

/// Adaptive-icon foreground: transparent background, generous padding so the
/// stacked text survives the XML's 16% inset plus the launcher's own mask.
Widget _foregroundIcon(double size) {
  return SizedBox(
    width: size,
    height: size,
    child: Padding(
      padding: EdgeInsets.all(size * 0.30),
      child: FittedBox(fit: BoxFit.contain, child: _bestRideStack()),
    ),
  );
}

Future<void> _capture(
  WidgetTester tester,
  Widget widget,
  double size,
  String path,
) async {
  final key = GlobalKey();
  await tester.binding.setSurfaceSize(Size(size, size));
  await tester.pumpWidget(
    Directionality(
      textDirection: TextDirection.ltr,
      child: RepaintBoundary(key: key, child: widget),
    ),
  );
  await tester.pump();
  final boundary =
      key.currentContext!.findRenderObject() as RenderRepaintBoundary;
  final image = await tester.runAsync(() => boundary.toImage(pixelRatio: 1.0));
  final byteData = await tester
      .runAsync(() => image!.toByteData(format: ui.ImageByteFormat.png));
  await tester.runAsync(() async {
    final file = File(path);
    await file.parent.create(recursive: true);
    await file.writeAsBytes(byteData!.buffer.asUint8List());
    // ignore: avoid_print
    print('wrote $path (${byteData.lengthInBytes} bytes)');
  });
}

void main() {
  testWidgets(
    'generate BEST RIDE launcher icons (full wordmark)',
    (tester) async {
      await tester.runAsync(() async {
        await _loadFont('IconFont', 'C:/Windows/Fonts/arialbd.ttf');
      });

      const apps = [
        '../Rider_CustomerApp/android/app/src/main/res',
        '../Rider_DriverApp/android/app/src/main/res',
      ];

      const legacySizes = {
        'mipmap-mdpi': 48.0,
        'mipmap-hdpi': 72.0,
        'mipmap-xhdpi': 96.0,
        'mipmap-xxhdpi': 144.0,
        'mipmap-xxxhdpi': 192.0,
      };

      const foregroundSizes = {
        'drawable-mdpi': 108.0,
        'drawable-hdpi': 162.0,
        'drawable-xhdpi': 216.0,
        'drawable-xxhdpi': 324.0,
        'drawable-xxxhdpi': 432.0,
      };

      for (final resRoot in apps) {
        for (final entry in legacySizes.entries) {
          await _capture(
            tester,
            _flatIcon(entry.value),
            entry.value,
            '$resRoot/${entry.key}/ic_launcher.png',
          );
        }
        for (final entry in foregroundSizes.entries) {
          await _capture(
            tester,
            _foregroundIcon(entry.value),
            entry.value,
            '$resRoot/${entry.key}/ic_launcher_foreground.png',
          );
        }
      }

      // Also drop a large standalone preview so it can be inspected directly.
      await _capture(tester, _flatIcon(512), 512, 'scratch_preview_flat.png');
    },
    timeout: const Timeout(Duration(minutes: 2)),
  );
}
