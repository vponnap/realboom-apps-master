import 'package:flutter/material.dart';

abstract final class AppTheme {
  static const green = Color(0xFF167A52);
  static ThemeData get light => ThemeData(
    colorScheme: ColorScheme.fromSeed(seedColor: green),
    scaffoldBackgroundColor: const Color(0xFFF7FAF7),
    useMaterial3: true,
    filledButtonTheme: FilledButtonThemeData(
      style: FilledButton.styleFrom(
        minimumSize: const Size.fromHeight(54),
        textStyle: const TextStyle(fontSize: 16, fontWeight: FontWeight.w700),
      ),
    ),
    inputDecorationTheme: const InputDecorationTheme(
      border: OutlineInputBorder(),
      filled: true,
      fillColor: Colors.white,
    ),
  );
}
