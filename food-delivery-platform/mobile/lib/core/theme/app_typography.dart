import 'package:flutter/material.dart';
import 'app_colors.dart';

/// Centralized type scale layered on top of Material's default sans-serif.
/// Keeps a clear heading/body hierarchy (bold display weights, calmer body).
abstract final class AppTypography {
  static const _heading = FontWeight.w800;
  static const _title = FontWeight.w700;

  static TextTheme get textTheme => const TextTheme(
    headlineLarge: TextStyle(
      fontSize: 30,
      fontWeight: _heading,
      letterSpacing: -0.5,
      color: AppColors.textPrimary,
    ),
    headlineMedium: TextStyle(
      fontSize: 26,
      fontWeight: _heading,
      letterSpacing: -0.5,
      color: AppColors.textPrimary,
    ),
    headlineSmall: TextStyle(
      fontSize: 22,
      fontWeight: _title,
      color: AppColors.textPrimary,
    ),
    titleLarge: TextStyle(
      fontSize: 19,
      fontWeight: _title,
      color: AppColors.textPrimary,
    ),
    titleMedium: TextStyle(
      fontSize: 16,
      fontWeight: _title,
      color: AppColors.textPrimary,
    ),
    titleSmall: TextStyle(
      fontSize: 14,
      fontWeight: _title,
      color: AppColors.textPrimary,
    ),
    bodyLarge: TextStyle(fontSize: 16, color: AppColors.textPrimary),
    bodyMedium: TextStyle(fontSize: 14, color: AppColors.textPrimary),
    bodySmall: TextStyle(fontSize: 12, color: AppColors.textSecondary),
    labelLarge: TextStyle(
      fontSize: 14,
      fontWeight: _title,
      color: AppColors.textPrimary,
    ),
    labelMedium: TextStyle(fontSize: 12, color: AppColors.textSecondary),
    labelSmall: TextStyle(fontSize: 11, color: AppColors.textSecondary),
  );
}
