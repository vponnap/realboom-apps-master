import 'package:flutter/material.dart';

import '../../widgets/app_screen_header.dart';

abstract final class AppBarThemes {
  static AppBarTheme build(ColorScheme colors, TextTheme textTheme) {
    return AppBarTheme(
      backgroundColor: colors.primary,
      foregroundColor: colors.onPrimary,
      surfaceTintColor: Colors.transparent,
      elevation: 0,
      scrolledUnderElevation: 1,
      centerTitle: true,
      toolbarHeight: AppHeaderTokens.height,
      titleTextStyle: textTheme.titleMedium?.copyWith(
        color: colors.onPrimary,
        fontWeight: FontWeight.w800,
      ),
      iconTheme: IconThemeData(color: colors.onPrimary),
      actionsIconTheme: IconThemeData(color: colors.onPrimary),
    );
  }
}
