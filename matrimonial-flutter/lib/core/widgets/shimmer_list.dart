import 'package:flutter/material.dart';
import 'package:shimmer/shimmer.dart';

import '../theme/app_theme.dart';

/// Solid placeholder block for shimmer skeletons — the shimmer sweep reads
/// whatever color its child paints, so keep this a flat neutral fill.
class _SkeletonBlock extends StatelessWidget {
  const _SkeletonBlock({this.width, this.height = 14, this.circle = false});

  final double? width;
  final double height;
  final bool circle;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      width: width,
      height: height,
      decoration: BoxDecoration(
        color: palette.border,
        shape: circle ? BoxShape.circle : BoxShape.rectangle,
        borderRadius: circle ? null : BorderRadius.circular(6),
      ),
    );
  }
}

/// A shimmering skeleton list matching the avatar-plus-two-lines shape
/// shared by [ProfileResultCard] and the conversations list row — shown
/// while the real list loads so the layout doesn't jump once data arrives,
/// and "loading" reads as a deliberate design choice rather than a bare
/// spinner. Always shrink-wrapped with no physics of its own, so it drops
/// into either a full-screen body or an embedded section (e.g. home's
/// "Suggested for you") without fighting an ancestor scrollable.
class AppSkeletonList extends StatelessWidget {
  const AppSkeletonList({
    super.key,
    this.itemCount = 6,
    this.avatarSize = 68,
    this.padding = const EdgeInsets.all(16),
  });

  final int itemCount;
  final double avatarSize;
  final EdgeInsets padding;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Shimmer.fromColors(
      baseColor: palette.border,
      highlightColor: palette.card,
      child: ListView.separated(
        padding: padding,
        shrinkWrap: true,
        physics: const NeverScrollableScrollPhysics(),
        itemCount: itemCount,
        separatorBuilder: (_, _) => const SizedBox(height: 12),
        itemBuilder: (_, _) => Container(
          padding: const EdgeInsets.all(14),
          decoration: BoxDecoration(
            color: palette.card,
            borderRadius: BorderRadius.circular(22),
          ),
          child: Row(
            children: [
              _SkeletonBlock(
                width: avatarSize,
                height: avatarSize,
                circle: true,
              ),
              const SizedBox(width: 14),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    const _SkeletonBlock(width: 140, height: 16),
                    const SizedBox(height: 8),
                    const _SkeletonBlock(width: 90, height: 12),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
