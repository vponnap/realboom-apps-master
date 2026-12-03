import 'package:flutter/material.dart';
import 'package:google_fonts/google_fonts.dart';

import 'app_colors.dart';

abstract final class AppTypography {
  static const String headingFamily = 'Poppins';
  static const String bodyFamily = 'Inter';

  /// Reserved for brand moments only (wordmark, splash/onboarding taglines)
  /// — an elegant serif accent, not a general UI heading font. Mixing it
  /// into ordinary screen headings would read as inconsistent rather than
  /// premium.
  static TextStyle displaySerif({
    required double size,
    FontWeight weight = FontWeight.w600,
    FontStyle style = FontStyle.normal,
    required Color color,
  }) {
    return GoogleFonts.playfairDisplay(
      fontSize: size,
      fontWeight: weight,
      fontStyle: style,
      color: color,
    );
  }

  static TextStyle _heading({
    required double size,
    required double lineHeight,
    FontWeight weight = FontWeight.w600,
    required Color color,
  }) {
    return GoogleFonts.poppins(
      fontSize: size,
      height: lineHeight / size,
      fontWeight: weight,
      letterSpacing: 0,
      color: color,
    );
  }

  static TextStyle _body({
    required double size,
    required double lineHeight,
    FontWeight weight = FontWeight.w400,
    required Color color,
  }) {
    return GoogleFonts.inter(
      fontSize: size,
      height: lineHeight / size,
      fontWeight: weight,
      letterSpacing: 0,
      color: color,
    );
  }

  static TextTheme textTheme(Brightness brightness) {
    final primary = brightness == Brightness.dark
        ? AppColors.darkTextPrimary
        : AppColors.textPrimary;
    final secondary = brightness == Brightness.dark
        ? AppColors.darkTextSecondary
        : AppColors.textSecondary;

    return TextTheme(
      displayLarge: _heading(
        size: 36,
        lineHeight: 44,
        weight: FontWeight.w700,
        color: primary,
      ),
      displayMedium: _heading(
        size: 32,
        lineHeight: 40,
        weight: FontWeight.w700,
        color: primary,
      ),
      displaySmall: _heading(size: 28, lineHeight: 36, color: primary),
      headlineLarge: _heading(size: 28, lineHeight: 36, color: primary),
      headlineMedium: _heading(size: 24, lineHeight: 32, color: primary),
      headlineSmall: _heading(size: 24, lineHeight: 32, color: primary),
      titleLarge: _heading(size: 20, lineHeight: 28, color: primary),
      titleMedium: _heading(size: 18, lineHeight: 26, color: primary),
      titleSmall: _body(
        size: 16,
        lineHeight: 24,
        weight: FontWeight.w600,
        color: primary,
      ),
      bodyLarge: _body(size: 16, lineHeight: 24, color: primary),
      bodyMedium: _body(size: 14, lineHeight: 22, color: primary),
      bodySmall: _body(size: 12, lineHeight: 18, color: secondary),
      labelLarge: _body(
        size: 16,
        lineHeight: 24,
        weight: FontWeight.w600,
        color: primary,
      ),
      labelMedium: _body(
        size: 14,
        lineHeight: 20,
        weight: FontWeight.w600,
        color: primary,
      ),
      labelSmall: _body(size: 11, lineHeight: 16, color: secondary),
    );
  }

  /// Used for match-score / age-range style emphasis numerals.
  static TextStyle emphasisNumeral(Brightness brightness) => _heading(
    size: 28,
    lineHeight: 32,
    color: brightness == Brightness.dark
        ? AppColors.darkTextPrimary
        : AppColors.textPrimary,
  );

  static TextStyle caption(Brightness brightness) => _body(
    size: 12,
    lineHeight: 18,
    weight: FontWeight.w500,
    color: brightness == Brightness.dark
        ? AppColors.darkTextSecondary
        : AppColors.textSecondary,
  );

  /// Canonical line-height for multi-line body copy (bio text, dialog
  /// messages, empty-state subtitles, ...). Several screens previously
  /// each hand-picked their own `height: 1.4`/`1.5` inline — use this
  /// instead so long-form copy reads consistently across the app.
  static TextStyle relaxed(TextStyle? base) =>
      (base ?? const TextStyle()).copyWith(height: 1.5);

  /// Canonical letter-spacing for small-caps-style "eyebrow" labels (a
  /// section kicker sitting above a heading, an OTP/code display, a
  /// list-item overline). Several screens previously each picked their
  /// own arbitrary tracking value (0.3, 0.8, 1, 1.1, 2) — use this so
  /// that visual language stays one deliberate choice, not five accidents.
  static const double eyebrowLetterSpacing = 0.8;
}
