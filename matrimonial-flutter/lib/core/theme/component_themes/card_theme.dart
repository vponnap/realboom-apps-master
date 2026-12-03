import 'package:flutter/material.dart';

import '../app_radius.dart';

abstract final class AppCardTheme {
  static CardThemeData build(ColorScheme colorScheme) {
    return CardThemeData(
      color: colorScheme.surface,
      elevation: 0,
      margin: EdgeInsets.zero,
      shape: RoundedRectangleBorder(
        borderRadius: AppRadius.card,
        side: BorderSide(color: colorScheme.outlineVariant),
      ),
    );
  }
}
