import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../theme/app_theme.dart';

/// Wraps a button with a brand-colored glow shadow and a subtle press-scale
/// (via [Listener], which observes pointer events without stealing the
/// gesture from the button beneath it) — the same premium "lift" every
/// input field already gets from [AnimatedFocusGlow], applied to buttons.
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

class CommonPrimaryButton extends StatelessWidget {
  const CommonPrimaryButton({
    super.key,
    required this.label,
    required this.onPressed,
    this.isLoading = false,
    this.width,
    this.color,
    this.icon,
  });

  final String label;
  final VoidCallback? onPressed;
  final bool isLoading;
  final double? width;
  final Color? color;
  final IconData? icon;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final enabled = onPressed != null && !isLoading;
    return _PressableGlow(
      enabled: enabled,
      glowColor: color ?? palette.primary,
      child: SizedBox(
        width: width ?? double.infinity,
        height: 56,
        child: FilledButton(
          onPressed: isLoading ? null : onPressed,
          style: FilledButton.styleFrom(
            backgroundColor: color,
            shape: RoundedRectangleBorder(borderRadius: AppRadius.button),
          ),
          child: isLoading
              ? const SizedBox(
                  height: 22,
                  width: 22,
                  child: CircularProgressIndicator(strokeWidth: 2.4, color: Colors.white),
                )
              : Row(
                  mainAxisAlignment: MainAxisAlignment.center,
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    if (icon != null) ...[
                      Icon(icon, color: Colors.white, size: 20),
                      const SizedBox(width: 8),
                    ],
                    Text(
                      label,
                      style: Theme.of(context).textTheme.labelLarge?.copyWith(
                            color: Colors.white,
                            fontWeight: FontWeight.w700,
                          ),
                    ),
                  ],
                ),
        ),
      ),
    );
  }
}

class CommonSecondaryButton extends StatelessWidget {
  const CommonSecondaryButton({
    super.key,
    required this.label,
    required this.onPressed,
    this.icon,
  });

  final String label;
  final VoidCallback? onPressed;
  final Widget? icon;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return _PressableGlow(
      enabled: onPressed != null,
      glowColor: null,
      child: SizedBox(
        height: 52,
        child: OutlinedButton(
          onPressed: onPressed,
          style: OutlinedButton.styleFrom(
            foregroundColor: palette.textPrimary,
            backgroundColor: palette.card,
            disabledForegroundColor: palette.textMuted,
            side: BorderSide(color: palette.border),
            shape: RoundedRectangleBorder(borderRadius: AppRadius.button),
            padding: const EdgeInsets.symmetric(horizontal: 16),
            textStyle: Theme.of(context).textTheme.labelLarge?.copyWith(
                  fontWeight: FontWeight.w600,
                ),
          ),
          child: Row(
            children: [
              SizedBox(width: 24, height: 24, child: Center(child: icon ?? const SizedBox.shrink())),
              Expanded(child: Text(label, textAlign: TextAlign.center)),
              const SizedBox(width: 24),
            ],
          ),
        ),
      ),
    );
  }
}
