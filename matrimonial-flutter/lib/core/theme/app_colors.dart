import 'package:flutter/material.dart';

/// Pasupu Kumkuma semantic color tokens.
///
/// Kumkum (vermilion) is the primary — the mark of a completed match/union.
/// Pasupu (turmeric) is the secondary/accent — auspiciousness, warmth,
/// used for highlights and calls to action that aren't the primary action.
abstract final class AppColors {
  static const kumkum = Color(0xFFA31621);
  static const kumkumDark = Color(0xFF7A0F18);
  static const kumkumLight = Color(0xFFC53A45);
  static const kumkumSoft = Color(0xFFFBE7E9);

  static const pasupu = Color(0xFFE8A33D);
  static const pasupuDark = Color(0xFFC27F1E);
  static const pasupuSoft = Color(0xFFFDF1DD);

  static const haldi = Color(0xFFC9962B);
  static const haldiSoft = Color(0xFFF7EAC8);

  static const textOnPrimary = Color(0xFFFFFFFF);

  static const success = Color(0xFF3A8A4E);
  static const warning = Color(0xFFC77E00);
  static const error = Color(0xFFB3261E);
  static const info = Color(0xFF3F6FA8);

  // Warm-toned neutral scale (not cool blue-gray) to sit with the
  // turmeric/kumkum palette.
  static const gray50 = Color(0xFFFAF7F2);
  static const gray100 = Color(0xFFF3EEE6);
  static const gray200 = Color(0xFFE8DFD1);
  static const gray300 = Color(0xFFD8CBB5);
  static const gray400 = Color(0xFFB8A78C);
  static const gray500 = Color(0xFF8F7C63);
  static const gray600 = Color(0xFF6B5A45);
  static const gray700 = Color(0xFF4A3D2E);
  static const gray800 = Color(0xFF2F251A);
  static const gray900 = Color(0xFF1A140D);

  static const background = Color(0xFFFFFBF3);
  static const surface = Color(0xFFFFFFFF);
  static const surfaceVariant = Color(0xFFF3EEE6);
  static const card = Color(0xFFFFFFFF);
  static const divider = Color(0xFFE8DFD1);
  static const outline = Color(0xFFD8CBB5);
  static const border = outline;

  static const textPrimary = Color(0xFF2B1810);
  static const textSecondary = Color(0xFF6B5A45);
  static const textMuted = Color(0xFF9C8A72);

  static const darkBackground = Color(0xFF1A0E10);
  static const darkSurface = Color(0xFF241318);
  static const darkSurfaceVariant = Color(0xFF2E1A1F);
  static const darkCard = Color(0xFF211217);
  static const darkDivider = Color(0xFF3D2229);
  static const darkOutline = Color(0xFF4A2A30);
  static const darkTextPrimary = Color(0xFFF7ECE7);
  static const darkTextSecondary = Color(0xFFD9BFB8);
  static const darkTextMuted = Color(0xFFA98D86);

  static const overlay = Color(0x991A0E10);
  static const shadow = Color(0x261A0E10);

  static ColorScheme lightScheme =
      ColorScheme.fromSeed(
        seedColor: kumkum,
        brightness: Brightness.light,
        primary: kumkum,
        secondary: pasupu,
        tertiary: haldi,
        error: error,
        surface: surface,
      ).copyWith(
        onPrimary: Colors.white,
        onSecondary: gray900,
        onTertiary: gray900,
        onSurface: textPrimary,
        outline: outline,
        outlineVariant: divider,
        surfaceContainerHighest: surfaceVariant,
      );

  static ColorScheme darkScheme =
      ColorScheme.fromSeed(
        seedColor: kumkumLight,
        brightness: Brightness.dark,
        primary: const Color(0xFFF2A5AA),
        secondary: const Color(0xFFF2C177),
        tertiary: const Color(0xFFE0B65C),
        error: const Color(0xFFFFB4AB),
        surface: darkSurface,
      ).copyWith(
        onPrimary: darkBackground,
        onSecondary: darkBackground,
        onTertiary: darkBackground,
        onSurface: darkTextPrimary,
        outline: darkOutline,
        outlineVariant: darkDivider,
        surfaceContainerHighest: darkSurfaceVariant,
      );
}
