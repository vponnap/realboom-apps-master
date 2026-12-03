import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../theme/app_theme.dart';
import 'app_back_navigation.dart';

abstract final class AppHeaderTokens {
  static const double height = 72;
  static const EdgeInsets padding = EdgeInsets.symmetric(horizontal: 16);
}

class AppScreenHeader extends StatelessWidget {
  const AppScreenHeader({
    super.key,
    required this.title,
    this.subtitle,
    this.showBackButton = true,
    this.showNotificationAction = true,
    this.onBack,
    this.actions = const [],
  });

  final String title;
  final String? subtitle;
  final bool showBackButton;
  final bool showNotificationAction;
  final VoidCallback? onBack;
  final List<Widget> actions;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final hasNotificationAction =
        actions.any((action) => action is AppNotificationButton);
    // No fill/border of its own — it blends straight into whatever
    // background the screen underneath is already using instead of reading
    // as a separate colored block stacked on top of the page.
    return SafeArea(
      bottom: false,
      child: SizedBox(
        height: AppHeaderTokens.height,
        child: Padding(
          padding: AppHeaderTokens.padding,
          child: Row(
            children: [
              if (showBackButton) ...[
                AppBackButton(
                  onPressed: onBack,
                  color: palette.textPrimary,
                  backgroundColor: palette.backgroundSoft,
                ),
                const SizedBox(width: 12),
              ],
              Expanded(
                child: Column(
                  mainAxisAlignment: MainAxisAlignment.center,
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      title,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: Theme.of(context).textTheme.titleMedium?.copyWith(
                            color: palette.textPrimary,
                            fontWeight: FontWeight.w800,
                          ),
                    ),
                    if (subtitle != null) ...[
                      const SizedBox(height: 2),
                      Text(
                        subtitle!,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: Theme.of(context).textTheme.bodySmall?.copyWith(
                              color: palette.textSecondary,
                            ),
                      ),
                    ],
                  ],
                ),
              ),
              if (actions.isNotEmpty) ...[
                const SizedBox(width: 10),
                ...actions,
              ],
              if (showNotificationAction && !hasNotificationAction) ...[
                if (actions.isEmpty) const SizedBox(width: 10),
                AppNotificationButton(
                  onPressed: () => context.push('/notifications'),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}

class AppNotificationButton extends StatelessWidget {
  const AppNotificationButton({
    super.key,
    required this.onPressed,
  });

  final VoidCallback onPressed;

  @override
  Widget build(BuildContext context) {
    return Material(
      color: AppColors.white,
      shape: const CircleBorder(),
      elevation: 2,
      shadowColor: AppColors.black.withValues(alpha: 0.18),
      child: IconButton(
        tooltip: 'Notifications',
        onPressed: onPressed,
        color: AppColors.uiFFFFB426,
        icon: const Icon(Icons.notifications_active_rounded),
      ),
    );
  }
}
