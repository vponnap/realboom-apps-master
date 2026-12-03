import 'package:flutter/widgets.dart';

abstract final class AppRadius {
  static const double xs = 4;
  static const double sm = 8;
  static const double md = 12;
  static const double lg = 16;
  static const double xl = 20;
  static const double x2l = 24;
  static const double pill = 999;

  static const card = BorderRadius.all(Radius.circular(lg));
  static const sheet = BorderRadius.vertical(top: Radius.circular(x2l));
  // Radius.circular(pill) always caps at a true stadium/pill shape no
  // matter the button's height, so every themed button app-wide (filled,
  // outlined, text) is fully rounded — matches the driver app's look.
  static const button = BorderRadius.all(Radius.circular(pill));
  // Matches the driver app's fully-rounded field style — every text field
  // and dropdown app-wide that relies on the theme default now gets the
  // same pill-rounded look instead of the old, tighter 12px radius.
  static const input = BorderRadius.all(Radius.circular(28));
}
