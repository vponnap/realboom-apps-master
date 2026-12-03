import 'package:flutter/material.dart';

abstract final class AppShadows {
  static const List<BoxShadow> shadow0 = [];
  static const shadow1 = [
    BoxShadow(
      color: Color(0x0F09131F),
      blurRadius: 4,
      offset: Offset(0, 1),
    ),
  ];
  static const shadow2 = [
    BoxShadow(
      color: Color(0x1409131F),
      blurRadius: 8,
      offset: Offset(0, 3),
    ),
  ];
  static const shadow3 = [
    BoxShadow(
      color: Color(0x1A09131F),
      blurRadius: 16,
      offset: Offset(0, 6),
    ),
  ];
  static const shadow4 = [
    BoxShadow(
      color: Color(0x1F09131F),
      blurRadius: 24,
      offset: Offset(0, 8),
    ),
  ];
}
