import 'package:flutter/material.dart';

/// Subtle elevation shadows. Kept light so cards read as "bordered", not
/// "floating" — matches the flat, clean template aesthetic.
abstract final class AppShadows {
  static const card = [
    BoxShadow(color: Color(0x0A17212B), blurRadius: 12, offset: Offset(0, 4)),
  ];

  static const raised = [
    BoxShadow(color: Color(0x1417212B), blurRadius: 20, offset: Offset(0, 8)),
  ];
}
