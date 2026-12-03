import 'package:flutter/material.dart';
import 'package:google_fonts/google_fonts.dart';

import 'app_colors.dart';

abstract final class AppTypography {
  // Two-voice type system: Sora for headings/titles (a distinctive,
  // slightly geometric display face) and Inter for body/label text (tuned
  // for small-size legibility) — replaces the single flat Roboto voice with
  // one the app actually owns.
  static const String headingFamily = 'Sora';
  static const String bodyFamily = 'Inter';

  static TextStyle _heading({
    required double size,
    required double lineHeight,
    FontWeight weight = FontWeight.w600,
    required Color color,
  }) {
    return GoogleFonts.sora(
      fontSize: size,
      height: lineHeight / size,
      fontWeight: weight,
      letterSpacing: -0.2,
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
      displaySmall: _heading(
        size: 28,
        lineHeight: 36,
        color: primary,
      ),
      headlineLarge: _heading(
        size: 28,
        lineHeight: 36,
        color: primary,
      ),
      headlineMedium: _heading(
        size: 24,
        lineHeight: 32,
        color: primary,
      ),
      headlineSmall: _heading(
        size: 24,
        lineHeight: 32,
        color: primary,
      ),
      titleLarge: _heading(size: 20, lineHeight: 28, color: primary),
      titleMedium: _heading(size: 18, lineHeight: 26, color: primary),
      titleSmall: _body(
        size: 16,
        lineHeight: 24,
        weight: FontWeight.w500,
        color: primary,
      ),
      bodyLarge: _body(size: 16, lineHeight: 24, color: primary),
      bodyMedium: _body(size: 14, lineHeight: 22, color: primary),
      bodySmall: _body(size: 12, lineHeight: 18, color: secondary),
      labelLarge: _body(
        size: 16,
        lineHeight: 24,
        weight: FontWeight.w500,
        color: primary,
      ),
      labelMedium: _body(
        size: 14,
        lineHeight: 20,
        weight: FontWeight.w500,
        color: primary,
      ),
      labelSmall: _body(size: 11, lineHeight: 16, color: secondary),
    );
  }

  static TextStyle farePrice(Brightness brightness) => _heading(
        size: 28,
        lineHeight: 32,
        color: brightness == Brightness.dark
            ? AppColors.darkTextPrimary
            : AppColors.textPrimary,
      );

  static TextStyle eta(Brightness brightness) => _body(
        size: 14,
        lineHeight: 20,
        weight: FontWeight.w500,
        color: brightness == Brightness.dark
            ? AppColors.darkTextSecondary
            : AppColors.textSecondary,
      );
}

@immutable
class riderTypography extends ThemeExtension<riderTypography> {
  const riderTypography({
    required this.farePrice,
    required this.eta,
    required this.caption,
  });

  final TextStyle farePrice;
  final TextStyle eta;
  final TextStyle caption;

  factory riderTypography.forBrightness(Brightness brightness) {
    return riderTypography(
      farePrice: AppTypography.farePrice(brightness),
      eta: AppTypography.eta(brightness),
      caption: AppTypography.textTheme(brightness).labelSmall!,
    );
  }

  @override
  riderTypography copyWith({
    TextStyle? farePrice,
    TextStyle? eta,
    TextStyle? caption,
  }) {
    return riderTypography(
      farePrice: farePrice ?? this.farePrice,
      eta: eta ?? this.eta,
      caption: caption ?? this.caption,
    );
  }

  @override
  riderTypography lerp(
    covariant ThemeExtension<riderTypography>? other,
    double t,
  ) {
    if (other is! riderTypography) return this;
    return riderTypography(
      farePrice: TextStyle.lerp(farePrice, other.farePrice, t)!,
      eta: TextStyle.lerp(eta, other.eta, t)!,
      caption: TextStyle.lerp(caption, other.caption, t)!,
    );
  }
}

extension riderTypographyContext on BuildContext {
  riderTypography get railTypography =>
      Theme.of(this).extension<riderTypography>()!;
}
