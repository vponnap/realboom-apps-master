import 'package:flutter/material.dart';
import 'app_radius.dart';
import 'app_typography.dart';

export 'app_radius.dart';
export 'app_shadows.dart';
export 'app_spacing.dart';
export 'app_typography.dart';

enum AppThemeStyle { railConnect, nextGen, tourism }

abstract final class AppColors {
  static Color primary = const Color(0xFF0B6E4F);
  static Color primaryDark = const Color(0xFF084C37);
  static Color primarySoft = const Color(0xFFE3F3EC);

  static Color secondary = const Color(0xFFB8860B);
  static Color secondarySoft = const Color(0xFFF7EEDC);
  static Color accent = const Color(0xFFD4A017);
  static Color accentSoft = const Color(0xFFFCF3DC);
  static const Color railGold = Color(0xFFFFC857);
  static const Color railMaroon = Color(0xFF8B1E3F);

  static Color background = const Color(0xFFFFFFFF);
  static Color backgroundSoft = const Color(0xFFFFFFFF);

  static Color card = const Color(0xFFFFFFFF);
  static Color border = const Color(0xFFDCE8E1);

  static Color textPrimary = const Color(0xFF172033);
  static Color textSecondary = const Color(0xFF526174);
  static Color textMuted = const Color(0xFF7C8999);
  static Color textOnPrimary = const Color(0xFFFFFFFF);

  static Color success = const Color(0xFF12805C);
  static Color warning = const Color(0xFFE5A000);
  static Color error = const Color(0xFFD92D20);
  static Color mapLand = const Color(0xFFE7EEF8);
  static Color mapRoad = const Color(0xFFFFFFFF);
  static Color accentBlue = const Color(0xFF1D70B8);
  static Color driverBlue = const Color(0xFF1D4F91);
  static Color requestOrange = const Color(0xFFB05A00);
  static Color statusGreen = const Color(0xFF0A7A42);
  static Color ratingGold = const Color(0xFFFFB703);
  static Color supportPurple = const Color(0xFF6B35C1);
  static Color neutralSlate = const Color(0xFF545E6B);

  static Color overlay = const Color(0x66000000);

  static const Color transparent = Color(0x00000000);
  static const Color black = Color(0xFF000000);
  static const Color black54 = Color(0x8A000000);
  static const Color white = Color(0xFFFFFFFF);
  static const Color white70 = Color(0xB3FFFFFF);
  static const Color white54 = Color(0x8AFFFFFF);

  static void activate(AppPalette palette) {
    primary = palette.primary;
    primaryDark = palette.primaryDark;
    primarySoft = palette.primarySoft;
    secondary = palette.secondary;
    secondarySoft = palette.secondarySoft;
    accent = palette.accent;
    accentSoft = palette.accent.withValues(alpha: 0.12);
    background = palette.background;
    backgroundSoft = palette.backgroundSoft;
    card = palette.card;
    border = palette.border;
    textPrimary = palette.textPrimary;
    textSecondary = palette.textSecondary;
    textMuted = palette.textMuted;
    textOnPrimary = palette.textOnPrimary;
    success = palette.success;
    warning = palette.warning;
    error = palette.error;
    mapLand = palette.mapLand;
    mapRoad = palette.mapRoad;
    accentBlue = palette.accentBlue;
    driverBlue = palette.driverBlue;
    requestOrange = palette.requestOrange;
    statusGreen = palette.statusGreen;
    ratingGold = palette.ratingGold;
    supportPurple = palette.supportPurple;
    neutralSlate = palette.neutralSlate;
    overlay = palette.overlay;
  }
}

@immutable
class AppPalette extends ThemeExtension<AppPalette> {
  const AppPalette({
    required this.primary,
    required this.primaryDark,
    required this.primarySoft,
    required this.secondary,
    required this.secondarySoft,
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
    // ── Semantic driver-app colors ──────────────────────────────────────────
    required this.accent,
    required this.statusGreen,
    required this.requestOrange,
    required this.ratingGold,
    required this.supportPurple,
    required this.driverBlue,
    required this.neutralSlate,
    required this.overlay,
  });

  final Color primary;
  final Color primaryDark;
  final Color primarySoft;
  final Color secondary;
  final Color secondarySoft;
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
  // ── Semantic driver-app colors ────────────────────────────────────────────
  final Color accent;
  final Color statusGreen;
  final Color requestOrange;
  final Color ratingGold;
  final Color supportPurple;
  final Color driverBlue;
  final Color neutralSlate;
  final Color overlay;

  @override
  AppPalette copyWith({
    Color? primary,
    Color? primaryDark,
    Color? primarySoft,
    Color? secondary,
    Color? secondarySoft,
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
    Color? accent,
    Color? statusGreen,
    Color? requestOrange,
    Color? ratingGold,
    Color? supportPurple,
    Color? driverBlue,
    Color? neutralSlate,
    Color? overlay,
  }) {
    return AppPalette(
      primary: primary ?? this.primary,
      primaryDark: primaryDark ?? this.primaryDark,
      primarySoft: primarySoft ?? this.primarySoft,
      secondary: secondary ?? this.secondary,
      secondarySoft: secondarySoft ?? this.secondarySoft,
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
      accent: accent ?? this.accent,
      statusGreen: statusGreen ?? this.statusGreen,
      requestOrange: requestOrange ?? this.requestOrange,
      ratingGold: ratingGold ?? this.ratingGold,
      supportPurple: supportPurple ?? this.supportPurple,
      driverBlue: driverBlue ?? this.driverBlue,
      neutralSlate: neutralSlate ?? this.neutralSlate,
      overlay: overlay ?? this.overlay,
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
      accent: Color.lerp(accent, other.accent, t)!,
      statusGreen: Color.lerp(statusGreen, other.statusGreen, t)!,
      requestOrange: Color.lerp(requestOrange, other.requestOrange, t)!,
      ratingGold: Color.lerp(ratingGold, other.ratingGold, t)!,
      supportPurple: Color.lerp(supportPurple, other.supportPurple, t)!,
      driverBlue: Color.lerp(driverBlue, other.driverBlue, t)!,
      neutralSlate: Color.lerp(neutralSlate, other.neutralSlate, t)!,
      overlay: Color.lerp(overlay, other.overlay, t)!,
    );
  }
}

extension AppThemeContext on BuildContext {
  AppPalette get palette => Theme.of(this).extension<AppPalette>()!;
}

class AppTheme {
  AppTheme._();

  static ThemeData light([AppThemeStyle style = AppThemeStyle.railConnect]) {
    return _build(paletteFor(style, Brightness.light), Brightness.light);
  }

  static ThemeData dark([AppThemeStyle style = AppThemeStyle.railConnect]) {
    return _build(paletteFor(style, Brightness.dark), Brightness.dark);
  }

  static ThemeData _build(AppPalette palette, Brightness brightness) {
    final textTheme = AppTypography.textTheme(
      brightness: brightness,
      textPrimary: palette.textPrimary,
    );

    return ThemeData(
      useMaterial3: true,
      brightness: brightness,
      extensions: [palette],
      colorScheme: ColorScheme(
        brightness: brightness,
        primary: palette.primary,
        onPrimary: palette.textOnPrimary,
        secondary: palette.secondary,
        onSecondary: palette.textOnPrimary,
        error: palette.error,
        onError: Colors.white,
        surface: palette.card,
        onSurface: palette.textPrimary,
      ),
      scaffoldBackgroundColor: palette.background,
      textTheme: textTheme,
      // A shared fade+forward-slide transition on every platform (instead of
      // each OS's own default — an abrupt cut on Android/web, a full-screen
      // slide-over on iOS) gives screen-to-screen navigation one consistent,
      // deliberate feel across the whole app for free, with no per-route work.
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
      appBarTheme: AppBarTheme(
        backgroundColor: palette.background,
        foregroundColor: palette.textPrimary,
        elevation: 0,
        scrolledUnderElevation: 0,
        centerTitle: true,
        titleTextStyle: textTheme.titleMedium?.copyWith(
          color: palette.textPrimary,
        ),
      ),
      filledButtonTheme: FilledButtonThemeData(
        style: FilledButton.styleFrom(
          backgroundColor: palette.primary,
          foregroundColor: palette.textOnPrimary,
          minimumSize: const Size.fromHeight(56),
          shape: const RoundedRectangleBorder(borderRadius: AppRadius.button),
          textStyle: textTheme.labelLarge,
        ),
      ),
      elevatedButtonTheme: ElevatedButtonThemeData(
        style: ElevatedButton.styleFrom(
          backgroundColor: palette.primary,
          foregroundColor: palette.textOnPrimary,
          minimumSize: const Size.fromHeight(56),
          shape: const RoundedRectangleBorder(borderRadius: AppRadius.button),
          elevation: 0,
          textStyle: textTheme.labelLarge,
        ),
      ),
      outlinedButtonTheme: OutlinedButtonThemeData(
        style: OutlinedButton.styleFrom(
          foregroundColor: palette.primary,
          minimumSize: const Size.fromHeight(56),
          shape: const RoundedRectangleBorder(borderRadius: AppRadius.button),
          side: BorderSide(color: palette.border, width: 1.2),
          textStyle: textTheme.labelLarge,
        ),
      ),
      inputDecorationTheme: InputDecorationTheme(
        filled: true,
        fillColor: palette.backgroundSoft,
        labelStyle: TextStyle(color: palette.textSecondary),
        hintStyle: TextStyle(color: palette.textMuted, fontWeight: FontWeight.w500),
        floatingLabelBehavior: FloatingLabelBehavior.auto,
        // Flutter's InputDecorator already animates border changes (~200ms)
        // between these states, so widening/coloring the focused border is
        // enough to give every TextField/DropdownButtonFormField in the app
        // a visible, premium "lift" on focus with no per-screen work.
        border: OutlineInputBorder(
          borderRadius: AppRadius.input,
          borderSide: BorderSide(color: palette.border),
        ),
        enabledBorder: OutlineInputBorder(
          borderRadius: AppRadius.input,
          borderSide: BorderSide(color: palette.border),
        ),
        focusedBorder: OutlineInputBorder(
          borderRadius: AppRadius.input,
          borderSide: BorderSide(color: palette.primary, width: 2),
        ),
        errorBorder: OutlineInputBorder(
          borderRadius: AppRadius.input,
          borderSide: BorderSide(color: palette.error),
        ),
        focusedErrorBorder: OutlineInputBorder(
          borderRadius: AppRadius.input,
          borderSide: BorderSide(color: palette.error, width: 2),
        ),
        disabledBorder: OutlineInputBorder(
          borderRadius: AppRadius.input,
          borderSide: BorderSide(color: palette.border.withValues(alpha: 0.5)),
        ),
        contentPadding:
            const EdgeInsets.symmetric(horizontal: 16, vertical: 16),
      ),
      cardTheme: CardThemeData(
        color: palette.card,
        elevation: 0,
        shape: RoundedRectangleBorder(
          borderRadius: AppRadius.card,
          side: BorderSide(color: palette.border),
        ),
      ),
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
        selectedItemColor: palette.primary,
        unselectedItemColor: palette.textMuted,
        type: BottomNavigationBarType.fixed,
        elevation: 8,
      ),
    );
  }

  static AppPalette paletteFor(AppThemeStyle style, Brightness brightness) {
    final dark = brightness == Brightness.dark;
    return switch ((style, dark)) {
      // ── nextGen ──────────────────────────────────────────────────────────
      (AppThemeStyle.nextGen, false) => const AppPalette(
          primary: Color(0xFF213A73),
          primaryDark: Color(0xFF14254D),
          primarySoft: Color(0xFFE9EDF8),
          secondary: Color(0xFFF58220),
          secondarySoft: Color(0xFFFFECDD),
          background: Color(0xFFFFFFFF),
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
          accent: Color(0xFFF58220),
          statusGreen: Color(0xFF16865F),
          requestOrange: Color(0xFFB05A00),
          ratingGold: Color(0xFFFFB703),
          supportPurple: Color(0xFF6B35C1),
          driverBlue: Color(0xFF315FA8),
          neutralSlate: Color(0xFF545E6B),
          overlay: Color(0x66000000),
        ),
      (AppThemeStyle.nextGen, true) => const AppPalette(
          primary: Color(0xFFAFC8FF),
          primaryDark: Color(0xFF7EA5ED),
          primarySoft: Color(0xFF233557),
          secondary: Color(0xFFFFA45C),
          secondarySoft: Color(0xFF402B1D),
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
          accent: Color(0xFFFFA45C),
          statusGreen: Color(0xFF5DD69A),
          requestOrange: Color(0xFFFF9A45),
          ratingGold: Color(0xFFFFD166),
          supportPurple: Color(0xFFB095F5),
          driverBlue: Color(0xFF91B5FF),
          neutralSlate: Color(0xFF8F98AA),
          overlay: Color(0x88000000),
        ),
      // ── tourism ──────────────────────────────────────────────────────────
      (AppThemeStyle.tourism, false) => const AppPalette(
          primary: Color(0xFF008C83),
          primaryDark: Color(0xFF006A64),
          primarySoft: Color(0xFFE0F4F1),
          secondary: Color(0xFFF26B5B),
          secondarySoft: Color(0xFFFFE9E5),
          background: Color(0xFFFFFFFF),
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
          accent: Color(0xFFF26B5B),
          statusGreen: Color(0xFF16865F),
          requestOrange: Color(0xFFB05A00),
          ratingGold: Color(0xFFFFB703),
          supportPurple: Color(0xFF6B35C1),
          driverBlue: Color(0xFF287BC1),
          neutralSlate: Color(0xFF545E6B),
          overlay: Color(0x66000000),
        ),
      (AppThemeStyle.tourism, true) => const AppPalette(
          primary: Color(0xFF65D8CE),
          primaryDark: Color(0xFF3DB8AF),
          primarySoft: Color(0xFF173B38),
          secondary: Color(0xFFFF9A8E),
          secondarySoft: Color(0xFF452622),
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
          accent: Color(0xFFFF9A8E),
          statusGreen: Color(0xFF65D8A5),
          requestOrange: Color(0xFFFF9A45),
          ratingGold: Color(0xFFFFD166),
          supportPurple: Color(0xFFB095F5),
          driverBlue: Color(0xFF86B4FF),
          neutralSlate: Color(0xFF829B97),
          overlay: Color(0x88000000),
        ),
      // ── railConnect dark ──────────────────────────────────────────────────
      (AppThemeStyle.railConnect, true) => const AppPalette(
          primary: Color(0xFF4FBE93),
          primaryDark: Color(0xFF2E9C74),
          primarySoft: Color(0xFF163B2E),
          secondary: Color(0xFFE0B24A),
          secondarySoft: Color(0xFF3A2E12),
          background: Color(0xFF0F1724),
          backgroundSoft: Color(0xFF172033),
          card: Color(0xFF151F2F),
          border: Color(0xFF26354B),
          textPrimary: Color(0xFFF5F7FB),
          textSecondary: Color(0xFFBAC5D6),
          textMuted: Color(0xFF7F8DA3),
          textOnPrimary: Color(0xFF07111F),
          success: Color(0xFF4FD1A5),
          warning: Color(0xFFFFC857),
          error: Color(0xFFFF7A70),
          mapLand: Color(0xFF101B2B),
          mapRoad: Color(0xFF223149),
          accentBlue: Color(0xFF72B7FF),
          accent: Color(0xFFF2C94C),
          statusGreen: Color(0xFF4FD1A5),
          requestOrange: Color(0xFFFF9A45),
          ratingGold: Color(0xFFFFC857),
          supportPurple: Color(0xFFB095F5),
          driverBlue: Color(0xFF72B7FF),
          neutralSlate: Color(0xFF7F8DA3),
          overlay: Color(0x88000000),
        ),
      // ── railConnect light (default) ───────────────────────────────────────
      _ => const AppPalette(
          primary: Color(0xFF0B6E4F),
          primaryDark: Color(0xFF084C37),
          primarySoft: Color(0xFFE3F3EC),
          secondary: Color(0xFFB8860B),
          secondarySoft: Color(0xFFF7EEDC),
          background: Color(0xFFFFFFFF),
          backgroundSoft: Color(0xFFFFFFFF),
          card: Color(0xFFFFFFFF),
          border: Color(0xFFDCE8E1),
          textPrimary: Color(0xFF172033),
          textSecondary: Color(0xFF526174),
          textMuted: Color(0xFF7C8999),
          textOnPrimary: Color(0xFFFFFFFF),
          success: Color(0xFF12805C),
          warning: Color(0xFFE5A000),
          error: Color(0xFFD92D20),
          mapLand: Color(0xFFE7EEF8),
          mapRoad: Color(0xFFFFFFFF),
          accentBlue: Color(0xFF1D70B8),
          accent: Color(0xFFD4A017),
          statusGreen: Color(0xFF0A7A42),
          requestOrange: Color(0xFFB05A00),
          ratingGold: Color(0xFFFFB703),
          supportPurple: Color(0xFF6B35C1),
          driverBlue: Color(0xFF1D4F91),
          neutralSlate: Color(0xFF545E6B),
          overlay: Color(0x66000000),
        ),
    };
  }
}
