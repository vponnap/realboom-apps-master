import 'package:flutter/material.dart';
import '../../core/theme/app_colors.dart';

/// Consistent rupee price formatting, optionally with a struck-through MRP.
class PriceView extends StatelessWidget {
  const PriceView(
    this.amount, {
    this.originalAmount,
    this.size = 15,
    this.color = AppColors.textPrimary,
    this.weight = FontWeight.w800,
    super.key,
  });

  final num amount;
  final num? originalAmount;
  final double size;
  final Color color;
  final FontWeight weight;

  @override
  Widget build(BuildContext context) => Row(
    mainAxisSize: MainAxisSize.min,
    children: [
      Text(
        '₹${amount.toStringAsFixed(amount % 1 == 0 ? 0 : 2)}',
        style: TextStyle(fontSize: size, fontWeight: weight, color: color),
      ),
      if (originalAmount != null && originalAmount! > amount) ...[
        const SizedBox(width: 6),
        Text(
          '₹${originalAmount!.toStringAsFixed(originalAmount! % 1 == 0 ? 0 : 2)}',
          style: TextStyle(
            fontSize: size - 2,
            color: AppColors.textMuted,
            decoration: TextDecoration.lineThrough,
          ),
        ),
      ],
    ],
  );
}
