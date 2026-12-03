import 'package:flutter/material.dart';

import '../app_radius.dart';

abstract final class AppButtonThemes {
  static FilledButtonThemeData filled(
    ColorScheme colors,
    TextTheme textTheme,
  ) {
    return FilledButtonThemeData(
      style: FilledButton.styleFrom(
        backgroundColor: colors.primary,
        foregroundColor: colors.onPrimary,
        disabledBackgroundColor: colors.onSurface.withValues(alpha: 0.12),
        disabledForegroundColor: colors.onSurface.withValues(alpha: 0.38),
        minimumSize: const Size.fromHeight(56),
        padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 16),
        shape: const RoundedRectangleBorder(borderRadius: AppRadius.button),
        textStyle: textTheme.labelLarge,
        elevation: 0,
      ),
    );
  }

  static OutlinedButtonThemeData outlined(
    ColorScheme colors,
    TextTheme textTheme,
  ) {
    return OutlinedButtonThemeData(
      style: OutlinedButton.styleFrom(
        foregroundColor: colors.primary,
        disabledForegroundColor: colors.onSurface.withValues(alpha: 0.38),
        minimumSize: const Size.fromHeight(52),
        padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 14),
        side: BorderSide(color: colors.outline),
        shape: const RoundedRectangleBorder(borderRadius: AppRadius.button),
        textStyle: textTheme.labelLarge,
      ),
    );
  }

  static TextButtonThemeData text(
    ColorScheme colors,
    TextTheme textTheme,
  ) {
    return TextButtonThemeData(
      style: TextButton.styleFrom(
        foregroundColor: colors.primary,
        disabledForegroundColor: colors.onSurface.withValues(alpha: 0.38),
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
        shape: const RoundedRectangleBorder(borderRadius: AppRadius.input),
        textStyle: textTheme.labelLarge,
      ),
    );
  }
}
