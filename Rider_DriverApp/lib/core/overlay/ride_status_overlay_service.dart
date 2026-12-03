import 'dart:io';

import 'package:flutter_overlay_window/flutter_overlay_window.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

final rideStatusOverlayServiceProvider =
    Provider<RideStatusOverlayService>((ref) => RideStatusOverlayService());

/// Thin wrapper around `flutter_overlay_window`: shows a small draggable
/// "display over other apps" bubble with the driver's current status while
/// the app is backgrounded. Tapping it broadcasts "open" back to the main
/// isolate — the app's own onNotificationPressed-equivalent — so the caller
/// can bring the app back to the foreground.
class RideStatusOverlayService {
  static const _bubbleWidth = 120;
  static const _bubbleHeight = 48;

  /// Fires whenever the driver taps the bubble — listen in the main isolate
  /// (e.g. to bring the app window to the foreground).
  Stream<void> get onBubbleTapped => FlutterOverlayWindow.overlayListener
      .where((event) => event == 'open');

  Future<bool> isPermissionGranted() {
    if (!Platform.isAndroid) return Future.value(false);
    return FlutterOverlayWindow.isPermissionGranted();
  }

  Future<bool> requestPermission() async {
    if (!Platform.isAndroid) return false;
    return await FlutterOverlayWindow.requestPermission() ?? false;
  }

  Future<void> show({String status = 'Online'}) async {
    if (!Platform.isAndroid) return;
    if (!await isPermissionGranted()) return;
    if (await FlutterOverlayWindow.isActive()) {
      await updateStatus(status);
      return;
    }
    await FlutterOverlayWindow.showOverlay(
      height: _bubbleHeight,
      width: _bubbleWidth,
      alignment: OverlayAlignment.bottomRight,
      enableDrag: true,
      positionGravity: PositionGravity.auto,
      overlayTitle: 'BEST RIDE Driver',
      overlayContent: status,
    );
  }

  Future<void> updateStatus(String status) async {
    if (!Platform.isAndroid) return;
    if (!await FlutterOverlayWindow.isActive()) return;
    await FlutterOverlayWindow.shareData(status);
  }

  Future<void> hide() async {
    if (!Platform.isAndroid) return;
    if (await FlutterOverlayWindow.isActive()) {
      await FlutterOverlayWindow.closeOverlay();
    }
  }
}
