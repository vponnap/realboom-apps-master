import 'package:flutter/material.dart';

import '../theme/app_theme.dart';
import 'common_app_header.dart';

class AppScaffold extends StatelessWidget {
  final Widget body;
  final String? title;
  final List<Widget>? actions;
  final Widget? floatingActionButton;
  final bool showBackButton;
  final Color? backgroundColor;
  final String? subtitle;

  const AppScaffold({
    super.key,
    required this.body,
    this.title,
    this.actions,
    this.floatingActionButton,
    this.showBackButton = true,
    this.backgroundColor,
    this.subtitle,
  });

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Scaffold(
      backgroundColor: backgroundColor ?? palette.background,
      body: title == null
          ? body
          : Column(
              children: [
                CommonAppHeader(
                  title: title!,
                  subtitle: subtitle,
                  showBackButton: showBackButton,
                  actions: actions ?? const [],
                ),
                Expanded(child: body),
              ],
            ),
      floatingActionButton: floatingActionButton,
    );
  }
}
