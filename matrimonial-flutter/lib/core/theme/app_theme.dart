import 'package:flutter/material.dart';

import 'app_colors.dart';
import 'app_radius.dart';
import 'app_typography.dart';
import 'component_themes/appbar_theme.dart';
import 'component_themes/button_theme.dart';
import 'component_themes/card_theme.dart';
import 'component_themes/input_theme.dart';

export 'app_colors.dart';
export 'app_elevation.dart';
export 'app_radius.dart';
export 'app_spacing.dart';
export 'app_typography.dart';

/// Palette tokens not already covered by [ColorScheme], exposed as a
/// [ThemeExtension] so widgets read `context.palette.*` instead of reaching
/// for [AppColors] constants directly (keeps light/dark swapping automatic).
@immutable
class AppPalette extends ThemeExtension<AppPalette> {
  const AppPalette({
    required this.kumkum,
    required this.kumkumSoft,
    required this.pasupu,
    required this.pasupuSoft,
    required this.haldi,
    required this.background,
    required this.card,
    required this.border,
    required this.textPrimary,
    required this.textSecondary,
    required this.textMuted,
    required this.success,
    required this.warning,
    required this.error,
  });

  final Color kumkum;
  final Color kumkumSoft;
  final Color pasupu;
  final Color pasupuSoft;
  final Color haldi;
  final Color background;
  final Color card;
  final Color border;
  final Color textPrimary;
  final Color textSecondary;
  final Color textMuted;
  final Color success;
  final Color warning;
  final Color error;

  @override
  AppPalette copyWith({
    Color? kumkum,
    Color? kumkumSoft,
    Color? pasupu,
    Color? pasupuSoft,
    Color? haldi,
    Color? background,
    Color? card,
    Color? border,
    Color? textPrimary,
    Color? textSecondary,
    Color? textMuted,
    Color? success,
    Color? warning,
    Color? error,
  }) {
    return AppPalette(
      kumkum: kumkum ?? this.kumkum,
      kumkumSoft: kumkumSoft ?? this.kumkumSoft,
      pasupu: pasupu ?? this.pasupu,
      pasupuSoft: pasupuSoft ?? this.pasupuSoft,
      haldi: haldi ?? this.haldi,
      background: background ?? this.background,
      card: card ?? this.card,
      border: border ?? this.border,
      textPrimary: textPrimary ?? this.textPrimary,
      textSecondary: textSecondary ?? this.textSecondary,
      textMuted: textMuted ?? this.textMuted,
      success: success ?? this.success,
      warning: warning ?? this.warning,
      error: error ?? this.error,
    );
  }

  @override
  AppPalette lerp(ThemeExtension<AppPalette>? other, double t) {
    if (other is! AppPalette) return this;
    return AppPalette(
      kumkum: Color.lerp(kumkum, other.kumkum, t)!,
      kumkumSoft: Color.lerp(kumkumSoft, other.kumkumSoft, t)!,
      pasupu: Color.lerp(pasupu, other.pasupu, t)!,
      pasupuSoft: Color.lerp(pasupuSoft, other.pasupuSoft, t)!,
      haldi: Color.lerp(haldi, other.haldi, t)!,
      background: Color.lerp(background, other.background, t)!,
      card: Color.lerp(card, other.card, t)!,
      border: Color.lerp(border, other.border, t)!,
      textPrimary: Color.lerp(textPrimary, other.textPrimary, t)!,
      textSecondary: Color.lerp(textSecondary, other.textSecondary, t)!,
      textMuted: Color.lerp(textMuted, other.textMuted, t)!,
      success: Color.lerp(success, other.success, t)!,
      warning: Color.lerp(warning, other.warning, t)!,
      error: Color.lerp(error, other.error, t)!,
    );
  }

  static const light = AppPalette(
    kumkum: AppColors.kumkum,
    kumkumSoft: AppColors.kumkumSoft,
    pasupu: AppColors.pasupu,
    pasupuSoft: AppColors.pasupuSoft,
    haldi: AppColors.haldi,
    background: AppColors.background,
    card: AppColors.card,
    border: AppColors.border,
    textPrimary: AppColors.textPrimary,
    textSecondary: AppColors.textSecondary,
    textMuted: AppColors.textMuted,
    success: AppColors.success,
    warning: AppColors.warning,
    error: AppColors.error,
  );

  static const dark = AppPalette(
    kumkum: Color(0xFFF2A5AA),
    kumkumSoft: Color(0xFF3D1F22),
    pasupu: Color(0xFFF2C177),
    pasupuSoft: Color(0xFF3B2C15),
    haldi: Color(0xFFE0B65C),
    background: AppColors.darkBackground,
    card: AppColors.darkCard,
    border: AppColors.darkOutline,
    textPrimary: AppColors.darkTextPrimary,
    textSecondary: AppColors.darkTextSecondary,
    textMuted: AppColors.darkTextMuted,
    success: Color(0xFF7FCB90),
    warning: Color(0xFFE3B84D),
    error: Color(0xFFFFB4AB),
  );
}

extension AppThemeContext on BuildContext {
  AppPalette get palette => Theme.of(this).extension<AppPalette>()!;
}

class AppTheme {
  AppTheme._();

  static ThemeData light() => _build(AppPalette.light, Brightness.light);

  static ThemeData dark() => _build(AppPalette.dark, Brightness.dark);

  static ThemeData _build(AppPalette palette, Brightness brightness) {
    final textTheme = AppTypography.textTheme(brightness);
    final colorScheme = brightness == Brightness.dark
        ? AppColors.darkScheme
        : AppColors.lightScheme;

    return ThemeData(
      useMaterial3: true,
      brightness: brightness,
      extensions: [palette],
      colorScheme: colorScheme,
      scaffoldBackgroundColor: palette.background,
      textTheme: textTheme,
      appBarTheme: AppBarThemes.build(colorScheme, textTheme),
      filledButtonTheme: AppButtonThemes.filled(colorScheme, textTheme),
      elevatedButtonTheme: ElevatedButtonThemeData(
        style: AppButtonThemes.filled(colorScheme, textTheme).style,
      ),
      outlinedButtonTheme: AppButtonThemes.outlined(colorScheme, textTheme),
      textButtonTheme: AppButtonThemes.text(colorScheme, textTheme),
      inputDecorationTheme: AppInputTheme.build(colorScheme, textTheme),
      cardTheme: AppCardTheme.build(colorScheme),
      dividerTheme: DividerThemeData(color: palette.border),
      iconTheme: IconThemeData(color: palette.textPrimary),
      listTileTheme: ListTileThemeData(
        iconColor: palette.textPrimary,
        textColor: palette.textPrimary,
        titleTextStyle: textTheme.titleSmall?.copyWith(
          color: palette.textPrimary,
        ),
        subtitleTextStyle: textTheme.bodySmall?.copyWith(
          color: palette.textSecondary,
        ),
      ),
      bottomNavigationBarTheme: BottomNavigationBarThemeData(
        backgroundColor: palette.card,
        selectedItemColor: palette.kumkum,
        unselectedItemColor: palette.textMuted,
        type: BottomNavigationBarType.fixed,
        elevation: 8,
      ),
      chipTheme: ChipThemeData(
        backgroundColor: palette.card,
        selectedColor: palette.pasupuSoft,
        disabledColor: palette.background,
        side: BorderSide(color: palette.border),
        shape: RoundedRectangleBorder(borderRadius: AppRadius.chip),
        labelStyle: textTheme.labelMedium?.copyWith(color: palette.kumkum),
      ),
      dialogTheme: DialogThemeData(
        backgroundColor: palette.card,
        shape: RoundedRectangleBorder(borderRadius: AppRadius.sheet),
        titleTextStyle: textTheme.titleLarge,
        contentTextStyle: textTheme.bodyMedium?.copyWith(
          color: palette.textSecondary,
        ),
      ),
      floatingActionButtonTheme: FloatingActionButtonThemeData(
        backgroundColor: palette.kumkum,
        foregroundColor: Colors.white,
        shape: RoundedRectangleBorder(borderRadius: AppRadius.card),
      ),
      progressIndicatorTheme: ProgressIndicatorThemeData(
        color: palette.kumkum,
        linearTrackColor: palette.kumkumSoft,
      ),
      bottomSheetTheme: BottomSheetThemeData(
        backgroundColor: palette.card,
        modalBackgroundColor: palette.card,
        shape: const RoundedRectangleBorder(
          borderRadius: BorderRadius.vertical(top: Radius.circular(28)),
        ),
      ),
      snackBarTheme: SnackBarThemeData(
        behavior: SnackBarBehavior.floating,
        backgroundColor: palette.textPrimary,
        contentTextStyle: textTheme.bodyMedium?.copyWith(color: Colors.white),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
      ),
      datePickerTheme: DatePickerThemeData(
        backgroundColor: palette.card,
        surfaceTintColor: Colors.transparent,
        shape: RoundedRectangleBorder(borderRadius: AppRadius.sheet),
        headerBackgroundColor: palette.kumkum,
        headerForegroundColor: Colors.white,
        headerHeadlineStyle: textTheme.headlineSmall?.copyWith(
          color: Colors.white,
        ),
        headerHelpStyle: textTheme.labelMedium?.copyWith(
          color: Colors.white.withValues(alpha: 0.85),
        ),
        weekdayStyle: textTheme.labelSmall?.copyWith(
          color: palette.textSecondary,
        ),
        dayForegroundColor: WidgetStateProperty.resolveWith(
          (states) => states.contains(WidgetState.selected)
              ? Colors.white
              : palette.textPrimary,
        ),
        dayBackgroundColor: WidgetStateProperty.resolveWith(
          (states) =>
              states.contains(WidgetState.selected) ? palette.kumkum : null,
        ),
        todayForegroundColor: WidgetStateProperty.all(palette.kumkum),
        todayBorder: BorderSide(color: palette.kumkum, width: 1.4),
        yearForegroundColor: WidgetStateProperty.resolveWith(
          (states) => states.contains(WidgetState.selected)
              ? Colors.white
              : palette.textPrimary,
        ),
        yearBackgroundColor: WidgetStateProperty.resolveWith(
          (states) =>
              states.contains(WidgetState.selected) ? palette.kumkum : null,
        ),
        dividerColor: palette.border,
        rangePickerBackgroundColor: palette.card,
        confirmButtonStyle: AppButtonThemes.text(colorScheme, textTheme).style
            ?.copyWith(
              foregroundColor: WidgetStateProperty.all(palette.kumkum),
            ),
        cancelButtonStyle: AppButtonThemes.text(colorScheme, textTheme).style
            ?.copyWith(
              foregroundColor: WidgetStateProperty.all(palette.textSecondary),
            ),
      ),
    );
  }
}
