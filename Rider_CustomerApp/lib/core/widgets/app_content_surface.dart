import 'package:flutter/material.dart';

import '../theme/app_theme.dart';

class AppContentSurface extends StatelessWidget {
  const AppContentSurface({
    super.key,
    required this.child,
    this.padding = EdgeInsets.zero,
    this.margin = EdgeInsets.zero,
    this.borderRadius = const BorderRadius.vertical(
      top: Radius.circular(28),
    ),
  });

  final Widget child;
  final EdgeInsetsGeometry padding;
  final EdgeInsetsGeometry margin;
  final BorderRadiusGeometry borderRadius;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Padding(
      padding: margin,
      child: Material(
        color: palette.card,
        shape: RoundedRectangleBorder(
          borderRadius: borderRadius,
          side: BorderSide(
            color: palette.border.withValues(alpha: 0.7),
          ),
        ),
        clipBehavior: Clip.antiAlias,
        elevation: 2,
        shadowColor: AppColors.black.withValues(alpha: 0.12),
        child: Padding(
          padding: padding,
          child: child,
        ),
      ),
    );
  }
}
