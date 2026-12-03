import 'package:flutter/material.dart';

import '../theme/app_theme.dart';

class AnimatedDriverLoader extends StatefulWidget {
  const AnimatedDriverLoader({
    super.key,
    this.label,
    this.compact = false,
  });

  final String? label;
  final bool compact;

  @override
  State<AnimatedDriverLoader> createState() => _AnimatedDriverLoaderState();
}

class _AnimatedDriverLoaderState extends State<AnimatedDriverLoader>
    with SingleTickerProviderStateMixin {
  late final AnimationController _controller = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 900),
  )..repeat(reverse: true);

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final size = widget.compact ? 40.0 : 88.0;

    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        AnimatedBuilder(
          animation: _controller,
          builder: (context, child) {
            final scale = 0.90 + (_controller.value * 0.10);
            final opacity = 0.65 + (_controller.value * 0.35);
            return Transform.scale(
              scale: scale,
              child: Opacity(opacity: opacity, child: child),
            );
          },
          child: Image.asset(
            'assets/images/railcab-loader.png',
            width: size,
            height: size,
            fit: BoxFit.contain,
          ),
        ),
        if (!widget.compact) ...[
          const SizedBox(height: 10),
          Text(
            widget.label ?? 'Loading',
            style: Theme.of(context).textTheme.bodySmall?.copyWith(
                  color: palette.textMuted,
                  fontWeight: FontWeight.w500,
                  fontStyle: FontStyle.italic,
                ),
          ),
        ],
      ],
    );
  }
}
