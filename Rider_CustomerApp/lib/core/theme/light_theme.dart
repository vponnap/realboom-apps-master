import 'package:flutter/material.dart';

import 'app_theme.dart';

/// Explicit light-theme entry point for apps, previews, and widget tests.
abstract final class riderLightTheme {
  static ThemeData get data => AppTheme.light(AppThemeStyle.railConnect);
}
