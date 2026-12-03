import 'package:flutter/material.dart';
import 'package:google_fonts/google_fonts.dart';

abstract final class AppTypography {
  /// Two-voice type system: Sora for headings/titles (the distinctive,
  /// slightly geometric display face that gives the app its own character —
  /// the thing generic Material/Roboto defaults never provide) and Inter for
  /// body/label text (a workhorse face tuned for small-size legibility).
  static TextTheme textTheme({
    required Brightness brightness,
    required Color textPrimary,
  }) {
    final baseTheme = brightness == Brightness.dark ? ThemeData.dark().textTheme : ThemeData.light().textTheme;
    final display = GoogleFonts.soraTextTheme(baseTheme);
    final body = GoogleFonts.interTextTheme(baseTheme);

    return baseTheme
        .copyWith(
          displaySmall: display.displaySmall?.copyWith(
            fontSize: 28,
            fontWeight: FontWeight.w800,
            letterSpacing: -0.4,
            height: 1.12,
          ),
          headlineSmall: display.headlineSmall?.copyWith(
            fontSize: 24,
            fontWeight: FontWeight.w800,
            letterSpacing: -0.3,
            height: 1.18,
          ),
          titleLarge: display.titleLarge?.copyWith(
            fontSize: 20,
            fontWeight: FontWeight.w700,
            letterSpacing: -0.2,
            height: 1.22,
          ),
          titleMedium: display.titleMedium?.copyWith(
            fontSize: 16,
            fontWeight: FontWeight.w700,
            letterSpacing: -0.1,
            height: 1.28,
          ),
          titleSmall: display.titleSmall?.copyWith(
            fontSize: 14,
            fontWeight: FontWeight.w700,
            letterSpacing: 0,
            height: 1.32,
          ),
          bodyLarge: body.bodyLarge?.copyWith(
            fontSize: 16,
            fontWeight: FontWeight.w500,
            letterSpacing: 0,
            height: 1.45,
          ),
          bodyMedium: body.bodyMedium?.copyWith(
            fontSize: 14,
            fontWeight: FontWeight.w500,
            letterSpacing: 0,
            height: 1.45,
          ),
          bodySmall: body.bodySmall?.copyWith(
            fontSize: 12,
            fontWeight: FontWeight.w500,
            letterSpacing: 0,
            height: 1.4,
          ),
          labelLarge: body.labelLarge?.copyWith(
            fontSize: 14,
            fontWeight: FontWeight.w700,
            letterSpacing: 0.1,
          ),
          labelMedium: body.labelMedium?.copyWith(
            fontSize: 12,
            fontWeight: FontWeight.w700,
            letterSpacing: 0.1,
          ),
          labelSmall: body.labelSmall?.copyWith(
            fontSize: 11,
            fontWeight: FontWeight.w700,
            letterSpacing: 0.1,
          ),
        )
        .apply(
          bodyColor: textPrimary,
          displayColor: textPrimary,
        );
  }
}
