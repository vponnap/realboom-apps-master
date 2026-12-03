import 'package:flutter/material.dart';

import '../app_radius.dart';

abstract final class AppButtonThemes {
  static FilledButtonThemeData filled(
    ColorScheme colorScheme,
    TextTheme textTheme,
  ) {
    return FilledButtonThemeData(
      style: FilledButton.styleFrom(
        backgroundColor: colorScheme.primary,
        foregroundColor: colorScheme.onPrimary,
        minimumSize: const Size.fromHeight(52),
        textStyle: textTheme.labelLarge,
        shape: RoundedRectangleBorder(borderRadius: AppRadius.button),
      ),
    );
  }

  static OutlinedButtonThemeData outlined(
    ColorScheme colorScheme,
    TextTheme textTheme,
  ) {
    return OutlinedButtonThemeData(
      style: OutlinedButton.styleFrom(
        foregroundColor: colorScheme.primary,
        minimumSize: const Size.fromHeight(52),
        side: BorderSide(color: colorScheme.outline),
        textStyle: textTheme.labelLarge,
        shape: RoundedRectangleBorder(borderRadius: AppRadius.button),
      ),
    );
  }

  static TextButtonThemeData text(
    ColorScheme colorScheme,
    TextTheme textTheme,
  ) {
    return TextButtonThemeData(
      style: TextButton.styleFrom(
        foregroundColor: colorScheme.primary,
        textStyle: textTheme.labelLarge,
        shape: RoundedRectangleBorder(borderRadius: AppRadius.button),
      ),
    );
  }
}
