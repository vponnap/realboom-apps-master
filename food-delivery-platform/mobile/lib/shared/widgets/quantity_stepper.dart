import 'package:flutter/material.dart';
import '../../core/theme/app_colors.dart';
import '../../core/theme/app_radius.dart';

/// Rounded -/qty/+ control used in cart rows and item customization.
class QuantityStepper extends StatelessWidget {
  const QuantityStepper({
    required this.quantity,
    required this.onDecrement,
    required this.onIncrement,
    this.dense = false,
    super.key,
  });

  final int quantity;
  final VoidCallback onDecrement;
  final VoidCallback onIncrement;
  final bool dense;

  @override
  Widget build(BuildContext context) {
    final size = dense ? 28.0 : 34.0;
    return Container(
      decoration: BoxDecoration(
        color: AppColors.primary,
        borderRadius: AppRadius.smAll,
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          _stepButton(Icons.remove_rounded, onDecrement, size),
          SizedBox(
            width: dense ? 22 : 28,
            child: Text(
              '$quantity',
              textAlign: TextAlign.center,
              style: const TextStyle(
                color: Colors.white,
                fontWeight: FontWeight.w800,
                fontSize: 14,
              ),
            ),
          ),
          _stepButton(Icons.add_rounded, onIncrement, size),
        ],
      ),
    );
  }

  Widget _stepButton(IconData icon, VoidCallback onTap, double size) => InkWell(
    onTap: onTap,
    borderRadius: AppRadius.smAll,
    child: SizedBox(
      width: size,
      height: size,
      child: Icon(icon, color: Colors.white, size: dense ? 16 : 18),
    ),
  );
}
