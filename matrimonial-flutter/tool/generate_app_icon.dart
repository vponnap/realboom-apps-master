// One-off generator for assets/images/app_icon.png — renders AppLogo (a
// CustomPainter, see lib/core/widgets/app_logo.dart) to a 1024x1024 PNG so
// flutter_launcher_icons has a source image, with no external design tool
// or image-gen dependency. Run with: flutter test tool/generate_app_icon.dart
import 'dart:io';
import 'dart:ui' as ui;

import 'package:flutter/rendering.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/widgets/app_logo.dart';

void main() {
  testWidgets('generate app_icon.png', (tester) async {
    // Default test surface is 800x600 logical px, which silently clips a
    // larger fixed-size RepaintBoundary instead of erroring — must resize
    // it to fit the requested pixelSize before pumping, or the capture
    // comes out stretched/cropped to 800x600 regardless of pixelSize.
    tester.view.physicalSize = const Size(1024, 1024);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    await tester.pumpWidget(
      const Directionality(
        textDirection: TextDirection.ltr,
        child: AppLogoIconTarget(pixelSize: 1024),
      ),
    );
    await tester.pump();

    final element = tester.element(find.byType(RepaintBoundary));
    final renderObject = element.renderObject! as RenderRepaintBoundary;

    // Real async native encoding callbacks never resolve inside
    // flutter_test's default FakeAsync zone — must run outside it.
    await tester.runAsync(() async {
      final image = await renderObject.toImage(pixelRatio: 1);
      final byteData = await image.toByteData(format: ui.ImageByteFormat.png);

      final file = File('assets/images/app_icon.png');
      await file.parent.create(recursive: true);
      await file.writeAsBytes(byteData!.buffer.asUint8List());
      // ignore: avoid_print
      print('Wrote ${file.path} (${byteData.lengthInBytes} bytes)');
    });
  });
}
