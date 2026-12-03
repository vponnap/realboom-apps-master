import 'package:flutter/widgets.dart';

abstract final class AppRadius {
  static const double xs = 4;
  static const double badge = 6;
  static const double sm = 8;
  static const double item = 10;
  static const double md = 12;
  static const double cardSm = 14;
  static const double cardMd = 15;
  static const double lg = 16;
  static const double cardLg = 18;
  static const double xl = 20;
  static const double x2l = 24;
  static const double pill = 999;

  static const card = BorderRadius.all(Radius.circular(lg));
  static const cardLarge = BorderRadius.all(Radius.circular(cardLg));
  static const sheet = BorderRadius.vertical(top: Radius.circular(x2l));
  // Radius.circular(pill) always caps at a true stadium/pill shape no
  // matter the button's height, so every themed button app-wide (filled,
  // elevated, outlined) is fully rounded for a more premium look.
  static const button = BorderRadius.all(Radius.circular(pill));
  // Matches the fully-rounded mobile-number field on the login screen —
  // every text field app-wide that relies on the theme default (rather
  // than a local override) now gets the same pill-rounded look.
  static const input = BorderRadius.all(Radius.circular(28));
}



