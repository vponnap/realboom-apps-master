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

enum AppThemeStyle { railConnect, nextGen, tourism, custom }

@immutable
class AppPalette extends ThemeExtension<AppPalette> {
  const AppPalette({
    required this.primary,
    required this.primaryDark,
    required this.primarySoft,
    required this.secondary,
    required this.secondarySoft,
    required this.accent,
    required this.accentSoft,
    required this.background,
    required this.backgroundSoft,
    required this.card,
    required this.border,
    required this.textPrimary,
    required this.textSecondary,
    required this.textMuted,
    required this.textOnPrimary,
    required this.success,
    required this.warning,
    required this.error,
    required this.mapLand,
    required this.mapRoad,
    required this.accentBlue,
  });

  final Color primary;
  final Color primaryDark;
  final Color primarySoft;
  final Color secondary;
  final Color secondarySoft;
  final Color accent;
  final Color accentSoft;
  final Color background;
  final Color backgroundSoft;
  final Color card;
  final Color border;
  final Color textPrimary;
  final Color textSecondary;
  final Color textMuted;
  final Color textOnPrimary;
  final Color success;
  final Color warning;
  final Color error;
  final Color mapLand;
  final Color mapRoad;
  final Color accentBlue;

  @override
  AppPalette copyWith({
    Color? primary,
    Color? primaryDark,
    Color? primarySoft,
    Color? secondary,
    Color? secondarySoft,
    Color? accent,
    Color? accentSoft,
    Color? background,
    Color? backgroundSoft,
    Color? card,
    Color? border,
    Color? textPrimary,
    Color? textSecondary,
    Color? textMuted,
    Color? textOnPrimary,
    Color? success,
    Color? warning,
    Color? error,
    Color? mapLand,
    Color? mapRoad,
    Color? accentBlue,
  }) {
    return AppPalette(
      primary: primary ?? this.primary,
      primaryDark: primaryDark ?? this.primaryDark,
      primarySoft: primarySoft ?? this.primarySoft,
      secondary: secondary ?? this.secondary,
      secondarySoft: secondarySoft ?? this.secondarySoft,
      accent: accent ?? this.accent,
      accentSoft: accentSoft ?? this.accentSoft,
      background: background ?? this.background,
      backgroundSoft: backgroundSoft ?? this.backgroundSoft,
      card: card ?? this.card,
      border: border ?? this.border,
      textPrimary: textPrimary ?? this.textPrimary,
      textSecondary: textSecondary ?? this.textSecondary,
      textMuted: textMuted ?? this.textMuted,
      textOnPrimary: textOnPrimary ?? this.textOnPrimary,
      success: success ?? this.success,
      warning: warning ?? this.warning,
      error: error ?? this.error,
      mapLand: mapLand ?? this.mapLand,
      mapRoad: mapRoad ?? this.mapRoad,
      accentBlue: accentBlue ?? this.accentBlue,
    );
  }

  @override
  AppPalette lerp(ThemeExtension<AppPalette>? other, double t) {
    if (other is! AppPalette) return this;
    return AppPalette(
      primary: Color.lerp(primary, other.primary, t)!,
      primaryDark: Color.lerp(primaryDark, other.primaryDark, t)!,
      primarySoft: Color.lerp(primarySoft, other.primarySoft, t)!,
      secondary: Color.lerp(secondary, other.secondary, t)!,
      secondarySoft: Color.lerp(secondarySoft, other.secondarySoft, t)!,
      accent: Color.lerp(accent, other.accent, t)!,
      accentSoft: Color.lerp(accentSoft, other.accentSoft, t)!,
      background: Color.lerp(background, other.background, t)!,
      backgroundSoft: Color.lerp(backgroundSoft, other.backgroundSoft, t)!,
      card: Color.lerp(card, other.card, t)!,
      border: Color.lerp(border, other.border, t)!,
      textPrimary: Color.lerp(textPrimary, other.textPrimary, t)!,
      textSecondary: Color.lerp(textSecondary, other.textSecondary, t)!,
      textMuted: Color.lerp(textMuted, other.textMuted, t)!,
      textOnPrimary: Color.lerp(textOnPrimary, other.textOnPrimary, t)!,
      success: Color.lerp(success, other.success, t)!,
      warning: Color.lerp(warning, other.warning, t)!,
      error: Color.lerp(error, other.error, t)!,
      mapLand: Color.lerp(mapLand, other.mapLand, t)!,
      mapRoad: Color.lerp(mapRoad, other.mapRoad, t)!,
      accentBlue: Color.lerp(accentBlue, other.accentBlue, t)!,
    );
  }
}

extension AppThemeContext on BuildContext {
  AppPalette get palette => Theme.of(this).extension<AppPalette>()!;
}

class AppTheme {
  AppTheme._();

  static ThemeData light(
    AppThemeStyle style, {
    Color? customPrimary,
    Color? customSecondary,
    Color? customAccent,
  }) {
    return _build(
      paletteFor(
        style,
        Brightness.light,
        customPrimary: customPrimary,
        customSecondary: customSecondary,
        customAccent: customAccent,
      ),
      Brightness.light,
    );
  }

  static ThemeData dark(
    AppThemeStyle style, {
    Color? customPrimary,
    Color? customSecondary,
    Color? customAccent,
  }) {
    return _build(
      paletteFor(
        style,
        Brightness.dark,
        customPrimary: customPrimary,
        customSecondary: customSecondary,
        customAccent: customAccent,
      ),
      Brightness.dark,
    );
  }

  static ThemeData _build(AppPalette palette, Brightness brightness) {
    final textTheme = AppTypography.textTheme(brightness);
    final colorScheme = ColorScheme.fromSeed(
      seedColor: palette.primary,
      brightness: brightness,
      primary: palette.primary,
      secondary: palette.secondary,
      tertiary: palette.accent,
      error: palette.error,
      surface: palette.card,
    ).copyWith(
      onPrimary: palette.textOnPrimary,
      onSecondary: palette.textOnPrimary,
      onTertiary: Colors.white,
      onSurface: palette.textPrimary,
      outline: palette.border,
      outlineVariant: palette.border.withValues(alpha: 0.72),
      surfaceContainerHighest: palette.backgroundSoft,
    );

    return ThemeData(
      useMaterial3: true,
      brightness: brightness,
      extensions: [
        palette,
        riderTypography.forBrightness(brightness),
        riderComponentColors.fromScheme(colorScheme),
      ],
      colorScheme: colorScheme,
      scaffoldBackgroundColor: palette.background,
      textTheme: textTheme,
      // A shared fade+forward-slide transition on every platform (instead of
      // each OS's own default) gives screen-to-screen navigation one
      // consistent, deliberate feel across the whole app for free.
      pageTransitionsTheme: const PageTransitionsTheme(
        builders: {
          TargetPlatform.android: FadeForwardsPageTransitionsBuilder(),
          TargetPlatform.iOS: FadeForwardsPageTransitionsBuilder(),
          TargetPlatform.macOS: FadeForwardsPageTransitionsBuilder(),
          TargetPlatform.windows: FadeForwardsPageTransitionsBuilder(),
          TargetPlatform.linux: FadeForwardsPageTransitionsBuilder(),
          TargetPlatform.fuchsia: FadeForwardsPageTransitionsBuilder(),
        },
      ),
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
      iconButtonTheme: IconButtonThemeData(
        style: IconButton.styleFrom(
          foregroundColor: palette.primaryDark,
          backgroundColor: palette.card,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(14),
            side: BorderSide(color: palette.border),
          ),
        ),
      ),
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
        selectedItemColor: colorScheme.primary,
        unselectedItemColor: palette.textMuted,
        type: BottomNavigationBarType.fixed,
        elevation: 8,
      ),
      navigationBarTheme: NavigationBarThemeData(
        backgroundColor: palette.card,
        indicatorColor: colorScheme.primaryContainer,
        iconTheme: WidgetStateProperty.resolveWith(
          (states) => IconThemeData(
            color: states.contains(WidgetState.selected)
                ? colorScheme.primary
                : palette.textMuted,
          ),
        ),
        labelTextStyle: WidgetStateProperty.resolveWith(
          (states) => textTheme.labelMedium?.copyWith(
            color: states.contains(WidgetState.selected)
                ? palette.primaryDark
                : palette.textMuted,
            fontWeight: states.contains(WidgetState.selected)
                ? FontWeight.w700
                : FontWeight.w500,
          ),
        ),
      ),
      chipTheme: ChipThemeData(
        backgroundColor: palette.card,
        selectedColor: palette.primarySoft,
        disabledColor: palette.background,
        side: BorderSide(color: palette.border),
        shape: RoundedRectangleBorder(
          borderRadius: AppRadius.input,
        ),
        labelStyle: textTheme.labelMedium?.copyWith(
          color: palette.primaryDark,
        ),
      ),
      dialogTheme: DialogThemeData(
        backgroundColor: palette.card,
        shape: RoundedRectangleBorder(
          borderRadius: AppRadius.sheet,
        ),
        titleTextStyle: textTheme.titleLarge,
        contentTextStyle: textTheme.bodyMedium?.copyWith(
          color: palette.textSecondary,
        ),
      ),
      floatingActionButtonTheme: FloatingActionButtonThemeData(
        backgroundColor: colorScheme.primary,
        foregroundColor: colorScheme.onPrimary,
        shape: RoundedRectangleBorder(
          borderRadius: AppRadius.card,
        ),
      ),
      progressIndicatorTheme: ProgressIndicatorThemeData(
        color: colorScheme.primary,
        linearTrackColor: colorScheme.primaryContainer,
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
        backgroundColor: palette.primaryDark,
        contentTextStyle: textTheme.bodyMedium?.copyWith(color: Colors.white),
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(14),
        ),
      ),
    );
  }

  static AppPalette paletteFor(
    AppThemeStyle style,
    Brightness brightness, {
    Color? customPrimary,
    Color? customSecondary,
    Color? customAccent,
  }) {
    if (style == AppThemeStyle.custom) {
      return _customPalette(
        brightness,
        primary: customPrimary,
        secondary: customSecondary,
        accent: customAccent,
      );
    }
    final dark = brightness == Brightness.dark;
    return switch ((style, dark)) {
      (AppThemeStyle.railConnect, false) => const AppPalette(
          primary: Color(0xFF0B6E4F),
          primaryDark: Color(0xFF084C37),
          primarySoft: Color(0xFFE3F3EC),
          secondary: Color(0xFFB8860B),
          secondarySoft: Color(0xFFF7EEDC),
          accent: Color(0xFFD4A017),
          accentSoft: Color(0xFFFCF3DC),
          background: Color(0xFFF6FAF8),
          backgroundSoft: Color(0xFFFFFFFF),
          card: Color(0xFFFFFFFF),
          border: Color(0xFFDCE8E1),
          textPrimary: Color(0xFF17243A),
          textSecondary: Color(0xFF526174),
          textMuted: Color(0xFF8190A5),
          textOnPrimary: Color(0xFFFFFFFF),
          success: Color(0xFF16865F),
          warning: Color(0xFFE5A000),
          error: Color(0xFFD92D20),
          mapLand: Color(0xFFE9EFF8),
          mapRoad: Color(0xFFFFFFFF),
          accentBlue: Color(0xFF287BC1),
        ),
      (AppThemeStyle.railConnect, true) => const AppPalette(
          primary: Color(0xFF4FBE93),
          primaryDark: Color(0xFF2E9C74),
          primarySoft: Color(0xFF163B2E),
          secondary: Color(0xFFE0B24A),
          secondarySoft: Color(0xFF3A2E12),
          accent: Color(0xFFF2C94C),
          accentSoft: Color(0xFF3D2F12),
          background: Color(0xFF0E1622),
          backgroundSoft: Color(0xFF172231),
          card: Color(0xFF141F2E),
          border: Color(0xFF293A50),
          textPrimary: Color(0xFFF4F7FB),
          textSecondary: Color(0xFFBDC9D8),
          textMuted: Color(0xFF8392A7),
          textOnPrimary: Color(0xFF07111F),
          success: Color(0xFF4FD1A5),
          warning: Color(0xFFFFC857),
          error: Color(0xFFFF7A70),
          mapLand: Color(0xFF111D2B),
          mapRoad: Color(0xFF24344A),
          accentBlue: Color(0xFF72B7FF),
        ),
      (AppThemeStyle.nextGen, false) => const AppPalette(
          primary: Color(0xFF213A73),
          primaryDark: Color(0xFF14254D),
          primarySoft: Color(0xFFE9EDF8),
          secondary: Color(0xFF5B2C83),
          secondarySoft: Color(0xFFF1E8F7),
          accent: Color(0xFFF58220),
          accentSoft: Color(0xFFFFECDD),
          background: Color(0xFFF7F7FA),
          backgroundSoft: Color(0xFFFFFFFF),
          card: Color(0xFFFFFFFF),
          border: Color(0xFFDFE2EA),
          textPrimary: Color(0xFF20263A),
          textSecondary: Color(0xFF596176),
          textMuted: Color(0xFF8A91A2),
          textOnPrimary: Color(0xFFFFFFFF),
          success: Color(0xFF16865F),
          warning: Color(0xFFE4A100),
          error: Color(0xFFD92D20),
          mapLand: Color(0xFFECEFF6),
          mapRoad: Color(0xFFFFFFFF),
          accentBlue: Color(0xFF315FA8),
        ),
      (AppThemeStyle.nextGen, true) => const AppPalette(
          primary: Color(0xFFAFC8FF),
          primaryDark: Color(0xFF7EA5ED),
          primarySoft: Color(0xFF233557),
          secondary: Color(0xFFD4A8F0),
          secondarySoft: Color(0xFF392743),
          accent: Color(0xFFFFA45C),
          accentSoft: Color(0xFF402B1D),
          background: Color(0xFF121520),
          backgroundSoft: Color(0xFF1B2030),
          card: Color(0xFF181D2A),
          border: Color(0xFF30384B),
          textPrimary: Color(0xFFF5F6FA),
          textSecondary: Color(0xFFC5CAD7),
          textMuted: Color(0xFF8F98AA),
          textOnPrimary: Color(0xFF101522),
          success: Color(0xFF5DD69A),
          warning: Color(0xFFFFD166),
          error: Color(0xFFFF7A70),
          mapLand: Color(0xFF171C29),
          mapRoad: Color(0xFF2A3142),
          accentBlue: Color(0xFF91B5FF),
        ),
      (AppThemeStyle.tourism, false) => const AppPalette(
          primary: Color(0xFF008C83),
          primaryDark: Color(0xFF006A64),
          primarySoft: Color(0xFFE0F4F1),
          secondary: Color(0xFF1B4F9C),
          secondarySoft: Color(0xFFE8F0FC),
          accent: Color(0xFFF26B5B),
          accentSoft: Color(0xFFFFE9E5),
          background: Color(0xFFF4FAF9),
          backgroundSoft: Color(0xFFFFFFFF),
          card: Color(0xFFFFFFFF),
          border: Color(0xFFD8E8E5),
          textPrimary: Color(0xFF17312F),
          textSecondary: Color(0xFF536D69),
          textMuted: Color(0xFF849B97),
          textOnPrimary: Color(0xFFFFFFFF),
          success: Color(0xFF16865F),
          warning: Color(0xFFE5A000),
          error: Color(0xFFD92D20),
          mapLand: Color(0xFFE5F2EF),
          mapRoad: Color(0xFFFFFFFF),
          accentBlue: Color(0xFF287BC1),
        ),
      (AppThemeStyle.tourism, true) => const AppPalette(
          primary: Color(0xFF65D8CE),
          primaryDark: Color(0xFF3DB8AF),
          primarySoft: Color(0xFF173B38),
          secondary: Color(0xFF91B8FF),
          secondarySoft: Color(0xFF1D304E),
          accent: Color(0xFFFF9A8E),
          accentSoft: Color(0xFF452622),
          background: Color(0xFF0D1716),
          backgroundSoft: Color(0xFF152321),
          card: Color(0xFF121F1E),
          border: Color(0xFF29413E),
          textPrimary: Color(0xFFF0FAF8),
          textSecondary: Color(0xFFBCD2CF),
          textMuted: Color(0xFF829B97),
          textOnPrimary: Color(0xFF061311),
          success: Color(0xFF65D8A5),
          warning: Color(0xFFFFD166),
          error: Color(0xFFFF7A70),
          mapLand: Color(0xFF10211F),
          mapRoad: Color(0xFF223936),
          accentBlue: Color(0xFF86B4FF),
        ),
      (AppThemeStyle.custom, _) =>
        throw StateError('Custom palette handled above'),
    };
  }

  static AppPalette _customPalette(
    Brightness brightness, {
    Color? primary,
    Color? secondary,
    Color? accent,
  }) {
    final dark = brightness == Brightness.dark;
    final primarySeed =
        primary ?? (dark ? const Color(0xFF8DBBFF) : AppColors.primary);
    final secondarySeed =
        secondary ?? (dark ? const Color(0xFF66D5AC) : AppColors.secondary);
    final accentSeed =
        accent ?? (dark ? const Color(0xFFFFB45F) : AppColors.accent);
    final primaryScheme = ColorScheme.fromSeed(
      seedColor: primarySeed,
      brightness: brightness,
    );
    final secondaryScheme = ColorScheme.fromSeed(
      seedColor: secondarySeed,
      brightness: brightness,
    );
    final accentScheme = ColorScheme.fromSeed(
      seedColor: accentSeed,
      brightness: brightness,
    );

    return AppPalette(
      primary: primarySeed,
      primaryDark:
          dark ? primaryScheme.primaryContainer : primaryScheme.primary,
      primarySoft:
          dark ? primaryScheme.surfaceContainerHigh : primaryScheme.primaryContainer,
      secondary: secondarySeed,
      secondarySoft: dark
          ? secondaryScheme.surfaceContainerHigh
          : secondaryScheme.secondaryContainer,
      accent: accentSeed,
      accentSoft:
          dark ? accentScheme.surfaceContainerHigh : accentScheme.tertiaryContainer,
      background: dark ? const Color(0xFF0F141B) : const Color(0xFFF7F9FC),
      backgroundSoft:
          dark ? const Color(0xFF18202B) : const Color(0xFFFFFFFF),
      card: dark ? const Color(0xFF151D27) : const Color(0xFFFFFFFF),
      border: dark ? const Color(0xFF2B3949) : const Color(0xFFDDE3EA),
      textPrimary:
          dark ? const Color(0xFFF4F7FA) : const Color(0xFF172033),
      textSecondary:
          dark ? const Color(0xFFBEC9D4) : const Color(0xFF526174),
      textMuted: dark ? const Color(0xFF8796A8) : const Color(0xFF7C8999),
      textOnPrimary:
          ThemeData.estimateBrightnessForColor(primarySeed) == Brightness.dark
              ? Colors.white
              : Colors.black,
      success: dark ? const Color(0xFF66D5AC) : AppColors.success,
      warning: dark ? const Color(0xFFFFD166) : AppColors.warning,
      error: dark ? const Color(0xFFFFB4AB) : AppColors.error,
      mapLand: dark ? const Color(0xFF121C28) : const Color(0xFFE7EEF8),
      mapRoad: dark ? const Color(0xFF263549) : Colors.white,
      accentBlue: primarySeed,
    );
  }
}
