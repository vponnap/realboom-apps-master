import 'package:flutter/material.dart';

import '../app_elevation.dart';
import '../app_radius.dart';

abstract final class AppCardTheme {
  static CardThemeData build(ColorScheme colors) {
    return CardThemeData(
      color: colors.surface,
      surfaceTintColor: Colors.transparent,
      elevation: AppElevation.level1,
      margin: EdgeInsets.zero,
      shape: RoundedRectangleBorder(
        borderRadius: AppRadius.card,
        side: BorderSide(color: colors.outlineVariant),
      ),
    );
  }
}

@immutable
class riderComponentColors
    extends ThemeExtension<riderComponentColors> {
  const riderComponentColors({
    required this.stationCard,
    required this.bookingCard,
    required this.driverCard,
    required this.fareSummaryCard,
    required this.badgeBackground,
  });

  final Color stationCard;
  final Color bookingCard;
  final Color driverCard;
  final Color fareSummaryCard;
  final Color badgeBackground;

  factory riderComponentColors.fromScheme(ColorScheme colors) {
    return riderComponentColors(
      stationCard: colors.primaryContainer.withValues(alpha: 0.35),
      bookingCard: colors.surface,
      driverCard: colors.secondaryContainer.withValues(alpha: 0.35),
      fareSummaryCard: colors.tertiaryContainer.withValues(alpha: 0.35),
      badgeBackground: colors.primaryContainer,
    );
  }

  @override
  riderComponentColors copyWith({
    Color? stationCard,
    Color? bookingCard,
    Color? driverCard,
    Color? fareSummaryCard,
    Color? badgeBackground,
  }) {
    return riderComponentColors(
      stationCard: stationCard ?? this.stationCard,
      bookingCard: bookingCard ?? this.bookingCard,
      driverCard: driverCard ?? this.driverCard,
      fareSummaryCard: fareSummaryCard ?? this.fareSummaryCard,
      badgeBackground: badgeBackground ?? this.badgeBackground,
    );
  }

  @override
  riderComponentColors lerp(
    covariant ThemeExtension<riderComponentColors>? other,
    double t,
  ) {
    if (other is! riderComponentColors) return this;
    return riderComponentColors(
      stationCard: Color.lerp(stationCard, other.stationCard, t)!,
      bookingCard: Color.lerp(bookingCard, other.bookingCard, t)!,
      driverCard: Color.lerp(driverCard, other.driverCard, t)!,
      fareSummaryCard:
          Color.lerp(fareSummaryCard, other.fareSummaryCard, t)!,
      badgeBackground: Color.lerp(badgeBackground, other.badgeBackground, t)!,
    );
  }
}
