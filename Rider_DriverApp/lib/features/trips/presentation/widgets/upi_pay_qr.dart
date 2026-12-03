import 'package:flutter/material.dart';
import 'package:qr_flutter/qr_flutter.dart';

/// A QR code of a `upi://pay?...` link ([payload]) on a white tile, so any UPI app can scan it in light or dark theme.
class UpiPayQr extends StatelessWidget {
  const UpiPayQr({super.key, required this.payload, required this.semanticsLabel, this.size = 200});

  final String payload;
  final String semanticsLabel;
  final double size;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(10),
      decoration: BoxDecoration(color: Colors.white, borderRadius: BorderRadius.circular(12)),
      child: QrImageView(data: payload, size: size, backgroundColor: Colors.white, semanticsLabel: semanticsLabel),
    );
  }
}
