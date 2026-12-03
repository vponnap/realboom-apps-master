import 'package:flutter/material.dart';
import 'package:flutter_overlay_window/flutter_overlay_window.dart';

/// Second Flutter entrypoint rendered by `flutter_overlay_window` as a
/// `TYPE_APPLICATION_OVERLAY` window — runs independently of the main app's
/// widget tree/Riverpod container. It only shows a small status bubble and
/// forwards taps back to `showOverlay`'s host, so it stays deliberately
/// dumb: no networking, no state beyond the text broadcast to it.
@pragma('vm:entry-point')
void overlayMain() {
  runApp(const _RideStatusBubble());
}

class _RideStatusBubble extends StatefulWidget {
  const _RideStatusBubble();

  @override
  State<_RideStatusBubble> createState() => _RideStatusBubbleState();
}

class _RideStatusBubbleState extends State<_RideStatusBubble> {
  String _status = 'Online';

  @override
  void initState() {
    super.initState();
    FlutterOverlayWindow.overlayListener.listen((event) {
      if (event is String && mounted) {
        setState(() => _status = event);
      }
    });
  }

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      debugShowCheckedModeBanner: false,
      home: Material(
        type: MaterialType.transparency,
        child: GestureDetector(
          onTap: () => FlutterOverlayWindow.shareData('open'),
          child: Container(
            decoration: BoxDecoration(
              color: const Color(0xFF1F1F1F),
              borderRadius: BorderRadius.circular(28),
            ),
            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                const Icon(Icons.directions_car, color: Colors.white, size: 18),
                const SizedBox(width: 6),
                Text(
                  _status,
                  style: const TextStyle(color: Colors.white, fontSize: 13),
                  overflow: TextOverflow.ellipsis,
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
