import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:rider_customerapp/core/theme/app_theme.dart';

import 'app_loading.dart';

/// Subtle press-scale + brand glow, observed via [Listener] so it never
/// steals the tap gesture from the button beneath it — gives every primary
/// CTA a bit of tactile "give" instead of an instant state change.
class _PressableGlow extends StatefulWidget {
  const _PressableGlow({required this.enabled, required this.glowColor, required this.child});

  final bool enabled;
  final Color? glowColor;
  final Widget child;

  @override
  State<_PressableGlow> createState() => _PressableGlowState();
}

class _PressableGlowState extends State<_PressableGlow> {
  bool _pressed = false;

  void _setPressed(bool value) {
    if (mounted && _pressed != value) setState(() => _pressed = value);
  }

  @override
  Widget build(BuildContext context) {
    final glow = widget.glowColor;
    return Listener(
      onPointerDown: widget.enabled
          ? (_) {
              HapticFeedback.selectionClick();
              _setPressed(true);
            }
          : null,
      onPointerUp: widget.enabled ? (_) => _setPressed(false) : null,
      onPointerCancel: widget.enabled ? (_) => _setPressed(false) : null,
      child: AnimatedScale(
        scale: _pressed && widget.enabled ? 0.97 : 1.0,
        duration: const Duration(milliseconds: 110),
        curve: Curves.easeOut,
        child: AnimatedContainer(
          duration: const Duration(milliseconds: 200),
          decoration: BoxDecoration(
            borderRadius: AppRadius.button,
            boxShadow: (glow != null && widget.enabled)
                ? [
                    BoxShadow(
                      color: glow.withValues(alpha: _pressed ? 0.18 : 0.30),
                      blurRadius: _pressed ? 10 : 18,
                      offset: Offset(0, _pressed ? 3 : 8),
                    ),
                  ]
                : const [],
          ),
          child: widget.child,
        ),
      ),
    );
  }
}

class PrimaryButton extends StatelessWidget {
  final String label;
  final VoidCallback? onPressed;
  final bool isLoading;
  final double? width;
  final Color? color;
  final IconData? icon;

  const PrimaryButton({
    super.key,
    required this.label,
    required this.onPressed,
    this.isLoading = false,
    this.width,
    this.color,
    this.icon,
  });

  @override
  Widget build(BuildContext context) {
    final textStyle = Theme.of(context).textTheme.labelLarge?.copyWith(
          color: AppColors.white,
        );
    final enabled = onPressed != null && !isLoading;
    return _PressableGlow(
      enabled: enabled,
      glowColor: color ?? context.palette.primary,
      child: SizedBox(
        width: width ?? double.infinity,
        height: 56,
        child: ElevatedButton(
          onPressed: isLoading ? null : onPressed,
          style: ElevatedButton.styleFrom(
            backgroundColor: color,
            shape: const RoundedRectangleBorder(
              borderRadius: AppRadius.button,
            ),
          ),
          child: isLoading
              ? const AnimatedCarLoader(compact: true, onPrimary: true)
              : icon == null
                  ? Text(
                      label,
                      style: textStyle,
                    )
                  : Row(
                      mainAxisAlignment: MainAxisAlignment.center,
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Icon(icon, color: AppColors.white, size: 20),
                        const SizedBox(width: 8),
                        Text(
                          label,
                          style: textStyle,
                        ),
                      ],
                    ),
        ),
      ),
    );
  }
}
