import 'package:flutter/material.dart';

abstract final class AppBarThemes {
  static AppBarTheme build(ColorScheme colorScheme, TextTheme textTheme) {
    return AppBarTheme(
      backgroundColor: colorScheme.surface,
      foregroundColor: colorScheme.onSurface,
      elevation: 0,
      scrolledUnderElevation: 0,
      centerTitle: false,
      titleTextStyle: textTheme.titleMedium,
      iconTheme: IconThemeData(color: colorScheme.onSurface),
    );
  }
}
