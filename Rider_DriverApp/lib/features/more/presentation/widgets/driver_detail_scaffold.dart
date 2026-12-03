import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/common_app_header.dart';

class DriverDetailScaffold extends StatelessWidget {
  const DriverDetailScaffold({
    super.key,
    required this.title,
    required this.subtitle,
    required this.icon,
    required this.child,
    this.accent,
    this.actions,
    this.fallbackRoute = '/more',
  });

  final String title;
  final String subtitle;
  final IconData icon;
  final Widget child;
  final Color? accent;
  final List<Widget>? actions;
  final String fallbackRoute;

  // This screen is always a child of DriverShell's ShellRoute, whose outer
  // Scaffold already reserves space above its bottomNavigationBar for the
  // body — padding for that height again here just doubles up into dead
  // space at the bottom of every list that uses it.
  static EdgeInsets listPadding(BuildContext context) =>
      const EdgeInsets.fromLTRB(16, 12, 16, 24);

  @override
  Widget build(BuildContext context) {
    void onBack() {
      if (context.canPop()) {
        context.pop();
      } else {
        context.go(fallbackRoute);
      }
    }

    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) onBack();
      },
      child: Scaffold(
        backgroundColor: context.palette.background,
        body: SafeArea(
          bottom: false,
          child: Column(
            children: [
              _DriverDetailHeader(
                title: title,
                subtitle: subtitle,
                icon: icon,
                accent: accent ?? context.palette.primary,
                actions: actions,
                onBack: onBack,
              ),
              Expanded(
                child: Focus(
                  autofocus: true,
                  child: child,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _DriverDetailHeader extends StatelessWidget {
  const _DriverDetailHeader({
    required this.title,
    required this.subtitle,
    required this.icon,
    required this.accent,
    required this.onBack,
    this.actions,
  });

  final String title;
  final String subtitle;
  final IconData icon;
  final Color accent;
  final VoidCallback onBack;
  final List<Widget>? actions;

  @override
  Widget build(BuildContext context) {
    return CommonSecondaryHeader(
      title: title,
      subtitle: subtitle,
      icon: icon,
      accent: accent,
      onBack: onBack,
      actions: actions,
      fallback: '/more',
    );
  }
}