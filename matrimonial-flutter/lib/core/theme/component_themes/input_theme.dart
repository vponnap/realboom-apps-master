import 'package:flutter/material.dart';

import '../app_radius.dart';

abstract final class AppInputTheme {
  static InputDecorationTheme build(
    ColorScheme colorScheme,
    TextTheme textTheme,
  ) {
    OutlineInputBorder border(Color color) => OutlineInputBorder(
      borderRadius: AppRadius.input,
      borderSide: BorderSide(color: color),
    );

    return InputDecorationTheme(
      filled: true,
      fillColor: colorScheme.surface,
      contentPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
      border: border(colorScheme.outline),
      enabledBorder: border(colorScheme.outline),
      focusedBorder: border(colorScheme.primary),
      errorBorder: border(colorScheme.error),
      focusedErrorBorder: border(colorScheme.error),
      labelStyle: textTheme.bodyMedium?.copyWith(
        color: colorScheme.onSurfaceVariant,
      ),
      floatingLabelStyle: textTheme.bodyMedium?.copyWith(
        color: colorScheme.primary,
      ),
      hintStyle: textTheme.bodyMedium?.copyWith(
        color: colorScheme.onSurfaceVariant,
      ),
      errorStyle: textTheme.bodySmall?.copyWith(color: colorScheme.error),
    );
  }
}
