import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

void navigateBack(BuildContext context, {String fallback = '/home'}) {
  if (context.canPop()) {
    context.pop();
  } else {
    context.go(fallback);
  }
}

class AppBackScope extends StatelessWidget {
  const AppBackScope({
    super.key,
    required this.child,
    this.fallback = '/home',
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

class AppBackButton extends StatelessWidget {
  const AppBackButton({
    super.key,
    this.fallback = '/home',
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
      onPressed:
          onPressed ?? () => navigateBack(context, fallback: fallback),
      style: IconButton.styleFrom(
        backgroundColor: backgroundColor,
        side: borderColor == null ? null : BorderSide(color: borderColor!),
      ),
      icon: Icon(Icons.arrow_back_rounded),
      color: color,
    );
  }
}
