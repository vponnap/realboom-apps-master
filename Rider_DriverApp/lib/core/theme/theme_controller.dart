import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'app_theme.dart';

const _themeModeKey = 'rider_driver_theme_mode';
const _themeStyleKey = 'rider_driver_theme_style';

final themeSettingsProvider =
    StateNotifierProvider<ThemeSettingsNotifier, ThemeSettings>(
  (ref) => ThemeSettingsNotifier()..load(),
);

class ThemeSettings {
  const ThemeSettings({
    this.mode = ThemeMode.system,
    this.style = AppThemeStyle.railConnect,
  });

  final ThemeMode mode;
  final AppThemeStyle style;

  ThemeSettings copyWith({ThemeMode? mode, AppThemeStyle? style}) {
    return ThemeSettings(
      mode: mode ?? this.mode,
      style: style ?? this.style,
    );
  }
}

class ThemeSettingsNotifier extends StateNotifier<ThemeSettings> {
  ThemeSettingsNotifier() : super(const ThemeSettings());

  Future<void> load() async {
    final preferences = await SharedPreferences.getInstance();
    state = ThemeSettings(
      mode: _themeModeFromValue(preferences.getString(_themeModeKey)),
      style: _themeStyleFromValue(preferences.getString(_themeStyleKey)),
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
    'nextGen' => AppThemeStyle.nextGen,
    'tourism' => AppThemeStyle.tourism,
    _ => AppThemeStyle.railConnect,
  };
}
