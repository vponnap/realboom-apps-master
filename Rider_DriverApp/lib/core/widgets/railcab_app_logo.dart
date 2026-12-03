import 'package:flutter/material.dart';

/// The real BEST RIDE app icon artwork (steering wheel mark + wordmark on a
/// rounded-square badge), replacing the earlier hand-drawn text badge now
/// that the actual brand asset is available. Kept as the same widget
/// name/API so every existing call site (login, pending-approval, driver
/// cards) picks it up automatically.
class riderAppLogo extends StatelessWidget {
  const riderAppLogo({
    super.key,
    required this.size,
  });

  final double size;

  @override
  Widget build(BuildContext context) {
    return Semantics(
      image: true,
      label: 'BEST RIDE Driver',
      child: ClipRRect(
        borderRadius: BorderRadius.circular(size * 0.22),
        child: Image.asset(
          'assets/images/ridericon.jpg',
          width: size,
          height: size,
          fit: BoxFit.cover,
        ),
      ),
    );
  }
}
