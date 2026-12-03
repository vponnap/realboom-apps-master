import 'package:flutter/material.dart';

import '../theme/app_theme.dart';

/// Shimmering placeholder block for content-heavy screens.
///
/// Per design system baseline: skeletons for content screens, spinners only
/// for short transactional operations (see [AnimatedDriverLoader]).
class SkeletonBox extends StatefulWidget {
  const SkeletonBox({
    super.key,
    this.width,
    this.height = 14,
    this.borderRadius,
  }) : _isCircle = false;

  const SkeletonBox.circle({super.key, required double size})
      : width = size,
        height = size,
        borderRadius = null,
        _isCircle = true;

  final double? width;
  final double height;
  final BorderRadius? borderRadius;
  final bool _isCircle;

  @override
  State<SkeletonBox> createState() => _SkeletonBoxState();
}

class _SkeletonBoxState extends State<SkeletonBox>
    with SingleTickerProviderStateMixin {
  late final AnimationController _controller = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 1100),
  )..repeat(reverse: true);

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final base = palette.border.withValues(alpha: 0.55);
    final highlight = palette.border.withValues(alpha: 0.18);

    return AnimatedBuilder(
      animation: _controller,
      builder: (context, _) {
        return Container(
          width: widget.width,
          height: widget.height,
          decoration: BoxDecoration(
            color: Color.lerp(base, highlight, _controller.value),
            shape: widget._isCircle ? BoxShape.circle : BoxShape.rectangle,
            borderRadius:
                widget._isCircle ? null : (widget.borderRadius ?? BorderRadius.circular(6)),
          ),
        );
      },
    );
  }
}

/// Skeleton for a single line of text.
class SkeletonLine extends StatelessWidget {
  const SkeletonLine({super.key, this.width, this.height = 14});

  final double? width;
  final double height;

  @override
  Widget build(BuildContext context) {
    return SkeletonBox(width: width, height: height, borderRadius: BorderRadius.circular(6));
  }
}

/// Skeleton placeholder shaped like an [AppCard], for list/dashboard loading.
class SkeletonCard extends StatelessWidget {
  const SkeletonCard({
    super.key,
    this.height = 88,
    this.margin,
    this.showLeading = false,
  });

  final double height;
  final EdgeInsetsGeometry? margin;
  final bool showLeading;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      height: height,
      margin: margin,
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: AppRadius.cardLarge,
        border: Border.all(color: palette.border),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          if (showLeading) ...[
            const SkeletonBox.circle(size: 40),
            const SizedBox(width: 12),
          ],
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                const SkeletonLine(width: 140),
                const SizedBox(height: 10),
                SkeletonLine(width: MediaQuery.sizeOf(context).width * 0.4),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

/// A vertical list of [SkeletonCard]s, for screens loading a list/feed.
class SkeletonList extends StatelessWidget {
  const SkeletonList({
    super.key,
    this.itemCount = 4,
    this.itemHeight = 88,
    this.showLeading = false,
  });

  final int itemCount;
  final double itemHeight;
  final bool showLeading;

  @override
  Widget build(BuildContext context) {
    return ListView.separated(
      padding: const EdgeInsets.all(16),
      itemCount: itemCount,
      separatorBuilder: (_, __) => const SizedBox(height: 12),
      itemBuilder: (_, __) => SkeletonCard(height: itemHeight, showLeading: showLeading),
    );
  }
}
