import 'package:flutter/material.dart';
import '../theme/app_theme.dart';
import 'app_back_navigation.dart';
import 'app_screen_header.dart';

class AppScaffold extends StatelessWidget {
  final Widget body;
  final String? title;
  final List<Widget>? actions;
  final Widget? floatingActionButton;
  final bool showBackButton;
  final Color? backgroundColor;

  const AppScaffold({
    super.key,
    required this.body,
    this.title,
    this.actions,
    this.floatingActionButton,
    this.showBackButton = true,
    this.backgroundColor,
  });

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Scaffold(
      backgroundColor: backgroundColor ?? palette.background,
      appBar: title != null
          ? AppBar(
              backgroundColor: palette.primary,
              elevation: 0,
              scrolledUnderElevation: 0,
              title: Text(
                title!,
                style: Theme.of(context).textTheme.titleMedium?.copyWith(
                  color: palette.textOnPrimary,
                  fontWeight: FontWeight.w800,
                ),
              ),
              automaticallyImplyLeading: false,
              leading: showBackButton
                  ? Padding(
                      padding: const EdgeInsets.all(8),
                      child: AppBackButton(
                        backgroundColor:
                            palette.textOnPrimary.withValues(alpha: 0.14),
                        color: palette.textOnPrimary,
                      ),
                    )
                  : null,
              actions: actions,
              toolbarHeight: AppHeaderTokens.height,
            )
          : null,
      body: body,
      floatingActionButton: floatingActionButton,
    );
  }
}
