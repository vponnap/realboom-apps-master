import 'package:flutter/material.dart';
import '../../core/theme/app_colors.dart';
import '../../core/theme/app_radius.dart';

/// Small star + rating chip used on restaurant/food cards and detail pages.
class RatingBadge extends StatelessWidget {
  const RatingBadge(
    this.rating, {
    this.dense = false,
    this.filled = false,
    super.key,
  });

  final double rating;
  final bool dense;

  /// When true, renders as a solid green pill (used over images); otherwise
  /// as a plain inline star + value (used inside text rows).
  final bool filled;

  @override
  Widget build(BuildContext context) {
    final text = Text(
      rating.toStringAsFixed(1),
      style: TextStyle(
        fontWeight: FontWeight.w700,
        fontSize: dense ? 12 : 13,
        color: filled ? Colors.white : AppColors.textPrimary,
      ),
    );
    final star = Icon(
      Icons.star_rounded,
      size: dense ? 14 : 16,
      color: filled ? Colors.white : AppColors.primary,
    );
    if (!filled) {
      return Row(
        mainAxisSize: MainAxisSize.min,
        children: [star, const SizedBox(width: 3), text],
      );
    }
    return Container(
      padding: EdgeInsets.symmetric(
        horizontal: dense ? 7 : 9,
        vertical: dense ? 3 : 5,
      ),
      decoration: BoxDecoration(
        color: AppColors.primary,
        borderRadius: AppRadius.smAll,
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [star, const SizedBox(width: 3), text],
      ),
    );
  }
}
