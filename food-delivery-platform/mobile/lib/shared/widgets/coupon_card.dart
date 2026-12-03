import 'package:flutter/material.dart';
import '../../core/theme/app_colors.dart';
import '../../core/theme/app_radius.dart';

/// Dashed-accent offer card used on the coupons/offers screens.
class CouponCard extends StatelessWidget {
  const CouponCard({
    required this.code,
    this.description,
    this.onApply,
    this.busy = false,
    this.applyLabel = 'Use',
    super.key,
  });

  final String code;
  final String? description;
  final VoidCallback? onApply;
  final bool busy;
  final String applyLabel;

  @override
  Widget build(BuildContext context) => Container(
    margin: const EdgeInsets.only(bottom: 12),
    padding: const EdgeInsets.all(14),
    decoration: BoxDecoration(
      color: Colors.white,
      borderRadius: AppRadius.lgAll,
      border: Border.all(color: AppColors.border),
    ),
    child: Row(
      children: [
        Container(
          width: 44,
          height: 44,
          decoration: BoxDecoration(
            color: AppColors.accentSurface,
            borderRadius: AppRadius.mdAll,
          ),
          child: const Icon(
            Icons.local_offer_rounded,
            color: AppColors.accent,
            size: 22,
          ),
        ),
        const SizedBox(width: 12),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                code,
                style: const TextStyle(
                  fontWeight: FontWeight.w800,
                  fontSize: 15,
                ),
              ),
              if (description != null && description!.isNotEmpty) ...[
                const SizedBox(height: 2),
                Text(
                  description!,
                  maxLines: 2,
                  overflow: TextOverflow.ellipsis,
                  style: const TextStyle(
                    color: AppColors.textSecondary,
                    fontSize: 12,
                  ),
                ),
              ],
            ],
          ),
        ),
        if (onApply != null)
          TextButton(onPressed: busy ? null : onApply, child: Text(applyLabel)),
      ],
    ),
  );
}
