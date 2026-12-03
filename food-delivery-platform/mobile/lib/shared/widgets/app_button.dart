import 'package:flutter/material.dart';

/// Thin wrapper around [FilledButton]/[OutlinedButton] that standardizes the
/// full-width + inline-spinner pattern repeated across auth/checkout flows.
class AppButton extends StatelessWidget {
  const AppButton({
    required this.label,
    required this.onPressed,
    this.loading = false,
    this.icon,
    this.outlined = false,
    this.expand = true,
    super.key,
  });

  final String label;
  final VoidCallback? onPressed;
  final bool loading;
  final IconData? icon;
  final bool outlined;
  final bool expand;

  @override
  Widget build(BuildContext context) {
    final child =
        loading
            ? const SizedBox.square(
              dimension: 20,
              child: CircularProgressIndicator(
                strokeWidth: 2.2,
                color: Colors.white,
              ),
            )
            : icon == null
            ? Text(label)
            : Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                Icon(icon, size: 19),
                const SizedBox(width: 8),
                Text(label),
              ],
            );
    final onTap = loading ? null : onPressed;
    final button =
        outlined
            ? OutlinedButton(onPressed: onTap, child: child)
            : FilledButton(onPressed: onTap, child: child);
    return expand ? SizedBox(width: double.infinity, child: button) : button;
  }
}
