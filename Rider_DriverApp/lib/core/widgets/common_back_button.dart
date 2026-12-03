import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

void navigateBack(BuildContext context, {String fallback = '/dashboard'}) {
  if (context.canPop()) {
    context.pop();
  } else {
    context.go(fallback);
  }
}

class CommonBackScope extends StatelessWidget {
  const CommonBackScope({
    super.key,
    required this.child,
    this.fallback = '/dashboard',
  });

  final Widget child;
  final String fallback;

  @override
  Widget build(BuildContext context) {
    final canPop = context.canPop();
    return PopScope(
      canPop: canPop,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) navigateBack(context, fallback: fallback);
      },
      child: child,
    );
  }
}

class CommonBackButton extends StatelessWidget {
  const CommonBackButton({
    super.key,
    this.fallback = '/dashboard',
    this.onPressed,
    this.color,
    this.backgroundColor,
    this.borderColor,
    this.tooltip = 'Back',
  });

  final String fallback;
  final VoidCallback? onPressed;
  final Color? color;
  final Color? backgroundColor;
  final Color? borderColor;
  final String tooltip;

  @override
  Widget build(BuildContext context) {
    return IconButton(
      tooltip: tooltip,
      onPressed: onPressed ?? () => navigateBack(context, fallback: fallback),
      style: IconButton.styleFrom(
        backgroundColor: backgroundColor,
        side: borderColor == null ? null : BorderSide(color: borderColor!),
      ),
      icon: const Icon(Icons.arrow_back_rounded),
      color: color,
    );
  }
}
