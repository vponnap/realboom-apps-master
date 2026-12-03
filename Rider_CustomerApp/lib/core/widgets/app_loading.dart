import 'dart:math' as math;

import 'package:flutter/material.dart';

import '../theme/app_theme.dart';

class AnimatedCarLoader extends StatefulWidget {
  const AnimatedCarLoader({
    super.key,
    this.label,
    this.compact = false,
    this.onPrimary = false,
  });

  final String? label;
  final bool compact;
  final bool onPrimary;

  @override
  State<AnimatedCarLoader> createState() => _AnimatedCarLoaderState();
}

class _AnimatedCarLoaderState extends State<AnimatedCarLoader>
    with SingleTickerProviderStateMixin {
  late final AnimationController _controller = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 1500),
  )..repeat();

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final color = widget.onPrimary ? AppColors.white : palette.primary;
    final muted = widget.onPrimary
        ? AppColors.white.withValues(alpha: 0.72)
        : palette.textSecondary;
    final width = widget.compact ? 46.0 : 116.0;

    return Semantics(
      label: widget.label ?? 'Loading',
      liveRegion: true,
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          SizedBox(
            width: width,
            height: widget.compact ? 28 : 48,
            child: AnimatedBuilder(
              animation: _controller,
              builder: (context, child) {
                final progress = Curves.easeInOut.transform(_controller.value);
                final travel = widget.compact ? 12.0 : 54.0;
                final bounce =
                    math.sin(_controller.value * math.pi * 4) * 1.5;
                return Stack(
                  alignment: Alignment.bottomLeft,
                  children: [
                    if (widget.compact)
                      Positioned(
                        left: 0,
                        right: 0,
                        bottom: 2,
                        child: Container(
                          height: 2,
                          color: color.withValues(alpha: 0.16),
                        ),
                      ),
                    Transform.translate(
                      offset: Offset(progress * travel, bounce),
                      child: Image.asset(
                        'assets/images/railcab-loader.png',
                        width: widget.compact ? 34 : 62,
                        height: widget.compact ? 22 : 38,
                        fit: BoxFit.contain,
                      ),
                    ),
                  ],
                );
              },
            ),
          ),
          if (!widget.compact) ...[
            const SizedBox(height: 8),
            Text(
              widget.label ?? 'Loading',
              style: Theme.of(context).textTheme.bodySmall?.copyWith(
                    color: muted,
                    fontWeight: FontWeight.w500,
                    fontStyle: FontStyle.italic,
                  ),
            ),
          ],
        ],
      ),
    );
  }
}

class AppLoadingState extends StatelessWidget {
  const AppLoadingState({
    super.key,
    this.label = 'Getting things ready...',
  });

  final String label;

  @override
  Widget build(BuildContext context) {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(32),
        child: AnimatedCarLoader(label: label),
      ),
    );
  }
}
