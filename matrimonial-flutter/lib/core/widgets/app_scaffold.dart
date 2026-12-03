import 'package:flutter/material.dart';

import '../theme/app_theme.dart';
import 'gradient_app_bar.dart';

class AppScaffold extends StatelessWidget {
  const AppScaffold({
    super.key,
    required this.body,
    this.title,
    this.actions,
    this.floatingActionButton,
    this.showBackButton = true,
    this.backgroundColor,
  });

  final Widget body;
  final String? title;
  final List<Widget>? actions;
  final Widget? floatingActionButton;
  final bool showBackButton;
  final Color? backgroundColor;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Scaffold(
      backgroundColor: backgroundColor ?? palette.background,
      appBar: title != null
          ? GradientAppBar(
              title: title!,
              actions: actions,
              showBackButton: showBackButton && Navigator.canPop(context),
            )
          : null,
      body: body,
      floatingActionButton: floatingActionButton,
    );
  }
}
