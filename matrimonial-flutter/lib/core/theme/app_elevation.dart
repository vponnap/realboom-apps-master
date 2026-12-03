import 'package:flutter/material.dart';

abstract final class AppElevation {
  static List<BoxShadow> soft(Color shadowColor) => [
    BoxShadow(
      color: shadowColor.withValues(alpha: 0.10),
      blurRadius: 20,
      offset: const Offset(0, 8),
    ),
  ];

  static List<BoxShadow> card(Color shadowColor) => [
    BoxShadow(
      color: shadowColor.withValues(alpha: 0.06),
      blurRadius: 12,
      offset: const Offset(0, 4),
    ),
  ];
}
