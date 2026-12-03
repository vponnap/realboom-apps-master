import 'package:flutter/material.dart';

import 'app_theme.dart';

/// Explicit dark-theme entry point for apps, previews, and widget tests.
abstract final class riderDarkTheme {
  static ThemeData get data => AppTheme.dark(AppThemeStyle.railConnect);
}
