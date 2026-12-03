import 'package:flutter/material.dart';

import '../theme/app_theme.dart';

/// Wraps a text field (or any focusable child) with a soft brand-colored
/// glow that fades in on focus and out on blur — a small premium touch on
/// top of the stock border-color animation every field already gets from
/// the app's [InputDecorationTheme].
class AnimatedFocusGlow extends StatefulWidget {
  const AnimatedFocusGlow({
    super.key,
    required this.focusNode,
    required this.child,
    this.borderRadius = 28,
  });

  final FocusNode focusNode;
  final Widget child;
  final double borderRadius;

  @override
  State<AnimatedFocusGlow> createState() => _AnimatedFocusGlowState();
}

class _AnimatedFocusGlowState extends State<AnimatedFocusGlow> {
  bool _focused = false;

  @override
  void initState() {
    super.initState();
    widget.focusNode.addListener(_onFocusChange);
  }

  void _onFocusChange() {
    if (mounted) setState(() => _focused = widget.focusNode.hasFocus);
  }

  @override
  void dispose() {
    widget.focusNode.removeListener(_onFocusChange);
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return AnimatedContainer(
      duration: const Duration(milliseconds: 200),
      curve: Curves.easeOut,
      decoration: BoxDecoration(
        borderRadius: BorderRadius.circular(widget.borderRadius),
        boxShadow: _focused
            ? [
                BoxShadow(
                  color: palette.primary.withValues(alpha: 0.20),
                  blurRadius: 16,
                  spreadRadius: 1,
                ),
              ]
            : const [],
      ),
      child: widget.child,
    );
  }
}
