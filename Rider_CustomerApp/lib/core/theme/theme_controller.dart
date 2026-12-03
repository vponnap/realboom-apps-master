import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'app_theme.dart';

const _themeModeKey = 'rider_theme_mode';
const _themeStyleKey = 'rider_theme_style';
const _lightPrimaryKey = 'rider_light_primary';
const _lightSecondaryKey = 'rider_light_secondary';
const _lightAccentKey = 'rider_light_accent';
const _darkPrimaryKey = 'rider_dark_primary';
const _darkSecondaryKey = 'rider_dark_secondary';
const _darkAccentKey = 'rider_dark_accent';

final themeSettingsProvider =
    StateNotifierProvider<ThemeSettingsNotifier, ThemeSettings>(
  (ref) => ThemeSettingsNotifier()..load(),
);

@immutable
class ThemeSeeds {
  const ThemeSeeds({
    required this.primary,
    required this.secondary,
    required this.accent,
  });

  final Color primary;
  final Color secondary;
  final Color accent;

  ThemeSeeds copyWith({Color? primary, Color? secondary, Color? accent}) {
    return ThemeSeeds(
      primary: primary ?? this.primary,
      secondary: secondary ?? this.secondary,
      accent: accent ?? this.accent,
    );
  }
}

@immutable
class ThemeSettings {
  const ThemeSettings({
    this.mode = ThemeMode.system,
    this.style = AppThemeStyle.railConnect,
    this.lightSeeds = const ThemeSeeds(
      primary: Color(0xFF0B6E4F),
      secondary: Color(0xFFB8860B),
      accent: Color(0xFFD4A017),
    ),
    this.darkSeeds = const ThemeSeeds(
      primary: Color(0xFF4FBE93),
      secondary: Color(0xFFE0B24A),
      accent: Color(0xFFF2C94C),
    ),
  });

  final ThemeMode mode;
  final AppThemeStyle style;
  final ThemeSeeds lightSeeds;
  final ThemeSeeds darkSeeds;

  ThemeSettings copyWith({
    ThemeMode? mode,
    AppThemeStyle? style,
    ThemeSeeds? lightSeeds,
    ThemeSeeds? darkSeeds,
  }) {
    return ThemeSettings(
      mode: mode ?? this.mode,
      style: style ?? this.style,
      lightSeeds: lightSeeds ?? this.lightSeeds,
      darkSeeds: darkSeeds ?? this.darkSeeds,
    );
  }
}

class ThemeSettingsNotifier extends StateNotifier<ThemeSettings> {
  ThemeSettingsNotifier() : super(const ThemeSettings());

  Future<void> load() async {
    final preferences = await SharedPreferences.getInstance();
    const defaults = ThemeSettings();
    state = ThemeSettings(
      mode: _themeModeFromValue(preferences.getString(_themeModeKey)),
      style: _themeStyleFromValue(preferences.getString(_themeStyleKey)),
      lightSeeds: ThemeSeeds(
        primary: _storedColor(
          preferences,
          _lightPrimaryKey,
          defaults.lightSeeds.primary,
        ),
        secondary: _storedColor(
          preferences,
          _lightSecondaryKey,
          defaults.lightSeeds.secondary,
        ),
        accent: _storedColor(
          preferences,
          _lightAccentKey,
          defaults.lightSeeds.accent,
        ),
      ),
      darkSeeds: ThemeSeeds(
        primary: _storedColor(
          preferences,
          _darkPrimaryKey,
          defaults.darkSeeds.primary,
        ),
        secondary: _storedColor(
          preferences,
          _darkSecondaryKey,
          defaults.darkSeeds.secondary,
        ),
        accent: _storedColor(
          preferences,
          _darkAccentKey,
          defaults.darkSeeds.accent,
        ),
      ),
    );
  }

  Future<void> setThemeMode(ThemeMode mode) async {
    state = state.copyWith(mode: mode);
    final preferences = await SharedPreferences.getInstance();
    await preferences.setString(_themeModeKey, mode.name);
  }

  Future<void> setThemeStyle(AppThemeStyle style) async {
    state = state.copyWith(style: style);
    final preferences = await SharedPreferences.getInstance();
    await preferences.setString(_themeStyleKey, style.name);
  }

  Future<void> setCustomSeeds({
    required Brightness brightness,
    required ThemeSeeds seeds,
  }) async {
    state = brightness == Brightness.light
        ? state.copyWith(style: AppThemeStyle.custom, lightSeeds: seeds)
        : state.copyWith(style: AppThemeStyle.custom, darkSeeds: seeds);
    final preferences = await SharedPreferences.getInstance();
    await preferences.setString(_themeStyleKey, AppThemeStyle.custom.name);
    final prefix = brightness == Brightness.light ? 'light' : 'dark';
    await preferences.setInt(
      'rider_${prefix}_primary',
      seeds.primary.toARGB32(),
    );
    await preferences.setInt(
      'rider_${prefix}_secondary',
      seeds.secondary.toARGB32(),
    );
    await preferences.setInt(
      'rider_${prefix}_accent',
      seeds.accent.toARGB32(),
    );
  }

  Future<void> reset() async {
    state = const ThemeSettings();
    final preferences = await SharedPreferences.getInstance();
    for (final key in [
      _themeModeKey,
      _themeStyleKey,
      _lightPrimaryKey,
      _lightSecondaryKey,
      _lightAccentKey,
      _darkPrimaryKey,
      _darkSecondaryKey,
      _darkAccentKey,
    ]) {
      await preferences.remove(key);
    }
  }
}

Color _storedColor(
  SharedPreferences preferences,
  String key,
  Color fallback,
) {
  final value = preferences.getInt(key);
  return value == null ? fallback : Color(value);
}

ThemeMode _themeModeFromValue(String? value) {
  return switch (value) {
    'light' => ThemeMode.light,
    'dark' => ThemeMode.dark,
    _ => ThemeMode.system,
  };
}

AppThemeStyle _themeStyleFromValue(String? value) {
  return switch (value) {
    'railConnect' => AppThemeStyle.railConnect,
    'nextGen' => AppThemeStyle.nextGen,
    'tourism' => AppThemeStyle.tourism,
    'custom' => AppThemeStyle.custom,
    _ => AppThemeStyle.railConnect,
  };
}
