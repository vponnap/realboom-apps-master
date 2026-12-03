import 'package:flutter/widgets.dart';

abstract final class AppSpacing {
  static const double xs = 4;
  static const double sm = 8;
  static const double md = 16;
  static const double lg = 24;
  static const double xl = 32;
  static const double x2l = 40;
  static const double x3l = 48;
  static const double x4l = 56;
  static const double x5l = 64;

  static const screenPadding = EdgeInsets.symmetric(horizontal: md);
  static const cardPadding = EdgeInsets.all(md);
  static const sectionPadding = EdgeInsets.fromLTRB(md, lg, md, sm);
}
