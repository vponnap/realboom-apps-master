import 'package:flutter/material.dart';

/// BEST RIDE semantic color tokens.
///
/// Deep green communicates reliability and safe movement, and signal gold
/// is reserved for high-emphasis actions.
abstract final class AppColors {
  static Color primary = const Color(0xFF0B6E4F);
  static Color primaryDark = const Color(0xFF084C37);
  static Color primaryLight = const Color(0xFF1C9C74);
  static Color primarySoft = const Color(0xFFE3F3EC);
  static String get primaryLightHex =>
      '#${primaryLight.toARGB32().toRadixString(16).substring(2).toUpperCase()}';

  static Color secondary = const Color(0xFFB8860B);
  static Color secondaryDark = const Color(0xFF8A650A);
  static Color secondarySoft = const Color(0xFFF7EEDC);

  static Color accent = const Color(0xFFD4A017);
  static Color accentDark = const Color(0xFFA67D0E);
  static Color accentSoft = const Color(0xFFFCF3DC);

  // Backwards-compatible aliases used by current rider screens.
  static const railGold = Color(0xFFF6B94A);
  static const railMaroon = Color(0xFF8B1E3F);
  static Color backgroundSoft = const Color(0xFFFFFFFF);
  static Color textOnPrimary = const Color(0xFFFFFFFF);
  static Color mapLand = const Color(0xFFE7EEF8);
  static Color mapRoad = const Color(0xFFFFFFFF);
  static Color accentBlue = primary;

  static Color success = const Color(0xFF16865F);
  static Color warning = const Color(0xFFE5A000);
  static Color error = const Color(0xFFD92D20);
  static const info = Color(0xFF287BC1);

  static const gray50 = Color(0xFFF8FAFC);
  static const gray100 = Color(0xFFF1F5F9);
  static const gray200 = Color(0xFFE2E8F0);
  static const gray300 = Color(0xFFCBD5E1);
  static const gray400 = Color(0xFF94A3B8);
  static const gray500 = Color(0xFF64748B);
  static const gray600 = Color(0xFF475569);
  static const gray700 = Color(0xFF334155);
  static const gray800 = Color(0xFF1E293B);
  static const gray900 = Color(0xFF0F172A);

  static Color background = const Color(0xFFF6FAF8);
  static Color surface = const Color(0xFFFFFFFF);
  static Color surfaceVariant = const Color(0xFFF1F5F9);
  static Color card = const Color(0xFFFFFFFF);
  static Color divider = const Color(0xFFE2E8F0);
  static Color outline = const Color(0xFFCBD5E1);
  static Color border = outline;

  static Color textPrimary = const Color(0xFF172033);
  static Color textSecondary = const Color(0xFF526174);
  static Color textMuted = const Color(0xFF7C8999);

  static const darkBackground = Color(0xFF09131F);
  static const darkSurface = Color(0xFF101D2B);
  static const darkSurfaceVariant = Color(0xFF172638);
  static const darkCard = Color(0xFF132131);
  static const darkDivider = Color(0xFF26384B);
  static const darkOutline = Color(0xFF3A4D61);
  static const darkTextPrimary = Color(0xFFF4F7FA);
  static const darkTextSecondary = Color(0xFFBEC9D4);
  static const darkTextMuted = Color(0xFF8796A8);

  static const overlay = Color(0x9909131F);
  static const shadow = Color(0x2609131F);

  // Feature-level colors live here until they can be promoted to semantic
  // palette roles. Screens must not define their own color literals.
  static const transparent = Color(0x00000000);
  static const black = Color(0xFF000000);
  static const black54 = Color(0x8A000000);
  static const black26 = Color(0x42000000);
  static const white = Color(0xFFFFFFFF);
  static const white70 = Color(0xB3FFFFFF);
  static const white60 = Color(0x99FFFFFF);
  static const white54 = Color(0x8AFFFFFF);
  static const red = Color(0xFFF44336);
  static const orange = Color(0xFFFF9800);
  static const amber = Color(0xFFFFC107);
  static const amber600 = Color(0xFFFFB300);
  static const amber700 = Color(0xFFFFA000);
  static const ui00FFFFFF = Color(0x00FFFFFF);
  static const ui30000000 = Color(0x30000000);
  static const ui33000000 = Color(0x33000000);
  static const ui80000000 = Color(0x80000000);
  static const uiAAFFFFFF = Color(0xAAFFFFFF);
  static const uiB8FFFFFF = Color(0xB8FFFFFF);
  static const uiDCFFFFFF = Color(0xDCFFFFFF);
  static const uiFF087F8C = Color(0xFF087F8C);
  static const uiFF0A7A42 = Color(0xFF0A7A42);
  static const uiFF13914E = Color(0xFF13914E);
  static const uiFF159447 = Color(0xFF159447);
  static const uiFF1689C9 = Color(0xFF1689C9);
  static const uiFF172D49 = Color(0xFF172D49);
  static const uiFF1789D7 = Color(0xFF1789D7);
  static const uiFF20A4F3 = Color(0xFF20A4F3);
  static const uiFF2185BC = Color(0xFF2185BC);
  static const uiFF22C96B = Color(0xFF22C96B);
  static const uiFF2685BE = Color(0xFF2685BE);
  static const uiFF295B8F = Color(0xFF295B8F);
  static const uiFF2C669C = Color(0xFF2C669C);
  static const uiFF2E2340 = Color(0xFF2E2340);
  static const uiFF343434 = Color(0xFF343434);
  static const uiFF4169DF = Color(0xFF4169DF);
  static const uiFF4285F4 = Color(0xFF4285F4);
  static const uiFF42A5F5 = Color(0xFF42A5F5);
  static const uiFF444444 = Color(0xFF444444);
  static const uiFF4A4A4A = Color(0xFF4A4A4A);
  static const uiFF4FD1A5 = Color(0xFF4FD1A5);
  static const uiFF5F666D = Color(0xFF5F666D);
  static const uiFF686868 = Color(0xFF686868);
  static const uiFF6B35C1 = Color(0xFF6B35C1);
  static const uiFF6C63D9 = Color(0xFF6C63D9);
  static const uiFF6C6C6C = Color(0xFF6C6C6C);
  static const uiFF6F7784 = Color(0xFF6F7784);
  static const uiFF747474 = Color(0xFF747474);
  static const uiFF747C88 = Color(0xFF747C88);
  static const uiFF777777 = Color(0xFF777777);
  static const uiFF7A828E = Color(0xFF7A828E);
  static const uiFF8A8A8A = Color(0xFF8A8A8A);
  static const uiFF8C8C8C = Color(0xFF8C8C8C);
  static const uiFF929292 = Color(0xFF929292);
  static const uiFF989898 = Color(0xFF989898);
  static const uiFF999999 = Color(0xFF999999);
  static const uiFF9AA1AA = Color(0xFF9AA1AA);
  static const uiFFB000B5 = Color(0xFFB000B5);
  static const uiFFB05A00 = Color(0xFFB05A00);
  static const uiFFBBC4D0 = Color(0xFFBBC4D0);
  static const uiFFBF360C = Color(0xFFBF360C);
  static const uiFFC000A1 = Color(0xFFC000A1);
  static const uiFFC07A18 = Color(0xFFC07A18);
  static const uiFFC74779 = Color(0xFFC74779);
  static const uiFFD8D8D8 = Color(0xFFD8D8D8);
  static const uiFFD94A72 = Color(0xFFD94A72);
  static const uiFFD9D9D9 = Color(0xFFD9D9D9);
  static const uiFFDADADA = Color(0xFFDADADA);
  static const uiFFDD6A74 = Color(0xFFDD6A74);
  static const uiFFDDDDDD = Color(0xFFDDDDDD);
  static const uiFFE0E0E0 = Color(0xFFE0E0E0);
  static const uiFFE44740 = Color(0xFFE44740);
  static const uiFFE4E4E4 = Color(0xFFE4E4E4);
  static const uiFFE53935 = Color(0xFFE53935);
  static const uiFFE5E5E5 = Color(0xFFE5E5E5);
  static const uiFFE6422D = Color(0xFFE6422D);
  static const uiFFE64B35 = Color(0xFFE64B35);
  static const uiFFE65100 = Color(0xFFE65100);
  static const uiFFE78916 = Color(0xFFE78916);
  static const uiFFE84636 = Color(0xFFE84636);
  static const uiFFE8A317 = Color(0xFFE8A317);
  static const uiFFE8E8E8 = Color(0xFFE8E8E8);
  static const uiFFE8ECF1 = Color(0xFFE8ECF1);
  static const uiFFE9ECF2 = Color(0xFFE9ECF2);
  static const uiFFE9EDF2 = Color(0xFFE9EDF2);
  static const uiFFEAEAEA = Color(0xFFEAEAEA);
  static const uiFFECEFF3 = Color(0xFFECEFF3);
  static const uiFFEDEDED = Color(0xFFEDEDED);
  static const uiFFF0F2F6 = Color(0xFFF0F2F6);
  static const uiFFF2C000 = Color(0xFFF2C000);
  static const uiFFF2C7C2 = Color(0xFFF2C7C2);
  static const uiFFF4384E = Color(0xFFF4384E);
  static const uiFFF4F4F4 = Color(0xFFF4F4F4);
  static const uiFFF5C400 = Color(0xFFF5C400);
  static const uiFFFAFAFA = Color(0xFFFAFAFA);
  static const uiFFFF6B00 = Color(0xFFFF6B00);
  static const uiFFFF812A = Color(0xFFFF812A);
  static const uiFFFF8F00 = Color(0xFFFF8F00);
  static const uiFFFF8F86 = Color(0xFFFF8F86);
  static const uiFFFFB04A = Color(0xFFFFB04A);
  static const uiFFFFB426 = Color(0xFFFFB426);
  static const uiFFFFB74D = Color(0xFFFFB74D);
  static const uiFFFFC107 = Color(0xFFFFC107);
  static const uiFFFFC23D = Color(0xFFFFC23D);
  static const uiFFFFC477 = Color(0xFFFFC477);
  static const uiFFFFC56E = Color(0xFFFFC56E);
  static const uiFFFFD2B3 = Color(0xFFFFD2B3);
  static const uiFFFFD39A = Color(0xFFFFD39A);
  static const uiFFFFD49A = Color(0xFFFFD49A);
  static const uiFFFFD54F = Color(0xFFFFD54F);
  static const uiFFFFD7BD = Color(0xFFFFD7BD);
  static const uiFFFFE2BE = Color(0xFFFFE2BE);
  static const uiFFFFEAF2 = Color(0xFFFFEAF2);
  static const uiFFFFECEA = Color(0xFFFFECEA);
  static const uiFFFFF1E6 = Color(0xFFFFF1E6);
  static const uiFFFFF3E0 = Color(0xFFFFF3E0);
  static const uiFFFFF7F6 = Color(0xFFFFF7F6);
  static const uiFFFFF8E1 = Color(0xFFFFF8E1);

  static void activate({
    required Color primaryColor,
    required Color primaryDarkColor,
    required Color primarySoftColor,
    required Color secondaryColor,
    required Color secondarySoftColor,
    required Color accentColor,
    required Color accentSoftColor,
    required Color backgroundColor,
    required Color backgroundSoftColor,
    required Color cardColor,
    required Color borderColor,
    required Color textPrimaryColor,
    required Color textSecondaryColor,
    required Color textMutedColor,
    required Color textOnPrimaryColor,
    required Color successColor,
    required Color warningColor,
    required Color errorColor,
    required Color mapLandColor,
    required Color mapRoadColor,
    required Color accentBlueColor,
  }) {
    primary = primaryColor;
    primaryDark = primaryDarkColor;
    primaryLight = accentBlueColor;
    primarySoft = primarySoftColor;
    secondary = secondaryColor;
    secondaryDark = secondaryColor;
    secondarySoft = secondarySoftColor;
    accent = accentColor;
    accentDark = accentColor;
    accentSoft = accentSoftColor;
    background = backgroundColor;
    backgroundSoft = backgroundSoftColor;
    surface = cardColor;
    surfaceVariant = backgroundSoftColor;
    card = cardColor;
    divider = borderColor;
    outline = borderColor;
    border = borderColor;
    textPrimary = textPrimaryColor;
    textSecondary = textSecondaryColor;
    textMuted = textMutedColor;
    textOnPrimary = textOnPrimaryColor;
    success = successColor;
    warning = warningColor;
    error = errorColor;
    mapLand = mapLandColor;
    mapRoad = mapRoadColor;
    accentBlue = accentBlueColor;
  }

  static ColorScheme lightScheme = ColorScheme.fromSeed(
    seedColor: primary,
    brightness: Brightness.light,
    primary: primary,
    secondary: secondary,
    tertiary: accent,
    error: error,
    surface: surface,
  ).copyWith(
    onPrimary: Colors.white,
    onSecondary: Colors.white,
    onTertiary: Colors.white,
    onSurface: textPrimary,
    outline: outline,
    outlineVariant: divider,
    surfaceContainerHighest: surfaceVariant,
  );

  static ColorScheme darkScheme = ColorScheme.fromSeed(
    seedColor: primaryLight,
    brightness: Brightness.dark,
    primary: Color(0xFF74C7F2),
    secondary: Color(0xFF66D5AC),
    tertiary: Color(0xFFFFB45F),
    error: Color(0xFFFFB4AB),
    surface: darkSurface,
  ).copyWith(
    onPrimary: darkBackground,
    onSecondary: darkBackground,
    onTertiary: darkBackground,
    onSurface: darkTextPrimary,
    outline: darkOutline,
    outlineVariant: darkDivider,
    surfaceContainerHighest: darkSurfaceVariant,
  );
}

/// Fixed colors for the main customer shell.
///
/// Home, drawer menus, and bottom navigation intentionally stay consistent
/// when users switch the transactional screen theme.
abstract final class MainShellColors {
  static const primary = Color(0xFF0B6E4F);
  static const primaryDark = Color(0xFF084C37);
  static const accent = Color(0xFFD4A017);
  static const accentSoft = Color(0xFFFCF3DC);
  static const background = Color(0xFFF6FAF8);
  static const surface = Color(0xFFFFFFFF);
  static const border = Color(0xFFDCE8E1);
  static const textPrimary = Color(0xFF17243A);
  static const textSecondary = Color(0xFF66758A);
  static const textMuted = Color(0xFF8794A6);
  static const onPrimary = Color(0xFFFFFFFF);
  static const danger = Color(0xFFD92D20);
}
