import 'package:flutter/material.dart';

/// Centralized brand palette. Deep forest green is primary, warm orange is
/// reserved for promotions/accents/highlights, per the Foodora brand look.
abstract final class AppColors {
  // Brand
  static const primary = Color(0xFF247451);
  static const primaryDark = Color(0xFF123D2C);
  static const primaryDarker = Color(0xFF082D21);
  static const primaryLight = Color(0xFFE2F0E8);
  static const primarySurface = Color(0xFFF0F5EF);

  static const accent = Color(0xFFFF7B22);
  static const accentDark = Color(0xFFFF6427);
  static const accentLight = Color(0xFFFFA329);
  static const accentSurface = Color(0xFFFFF1E6);

  // Neutrals
  static const background = Color(0xFFFCFDFC);
  static const surface = Colors.white;
  static const border = Color(0xFFE5E9EF);
  static const borderStrong = Color(0xFFDCE2E9);
  static const textPrimary = Color(0xFF17212B);
  static const textSecondary = Color(0xFF667085);
  static const textMuted = Color(0xFF91A399);

  // Semantic
  static const success = Color(0xFF247451);
  static const error = Color(0xFFBA1A1A);
  static const errorSurface = Color(0xFFFFE8E6);
  static const warning = Color(0xFFB25E00);

  static const gradientGreen = [primaryDarker, Color(0xFF28634C)];
  static const gradientOrange = [accentDark, accentLight];
}
