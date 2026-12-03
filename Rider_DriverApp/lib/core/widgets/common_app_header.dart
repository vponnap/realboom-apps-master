import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../theme/app_theme.dart';
import 'common_back_button.dart';
import 'common_notification_icon.dart';

abstract final class CommonHeaderTokens {
  static const double height = 72;
  static const EdgeInsets padding = EdgeInsets.symmetric(horizontal: 16);
}

class CommonAppHeader extends StatelessWidget {
  const CommonAppHeader({
    super.key,
    required this.title,
    this.subtitle,
    this.showBackButton = true,
    this.showNotificationAction = false,
    this.onBack,
    this.actions = const [],
    this.fallback = '/dashboard',
  });

  final String title;
  final String? subtitle;
  final bool showBackButton;
  final bool showNotificationAction;
  final VoidCallback? onBack;
  final List<Widget> actions;
  final String fallback;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final hasNotificationAction =
        actions.any((action) => action is CommonNotificationIcon);
    return DecoratedBox(
      decoration: BoxDecoration(
        color: palette.card,
        border: Border(bottom: BorderSide(color: palette.border)),
      ),
      child: SafeArea(
        bottom: false,
        child: SizedBox(
          height: CommonHeaderTokens.height,
          child: Padding(
            padding: CommonHeaderTokens.padding,
            child: Row(
              children: [
                if (showBackButton) ...[
                  CommonBackButton(
                    onPressed: onBack,
                    fallback: fallback,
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
                          style:
                              Theme.of(context).textTheme.bodySmall?.copyWith(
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
                  CommonNotificationIcon(
                    onPressed: () => context.push('/detail/notifications'),
                    iconColor: palette.textPrimary,
                    backgroundColor: palette.backgroundSoft,
                  ),
                ],
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class CommonSecondaryHeader extends StatelessWidget {
  const CommonSecondaryHeader({
    super.key,
    required this.title,
    required this.subtitle,
    required this.icon,
    this.accent,
    this.actions,
    this.onBack,
    this.fallback = '/more',
    this.showNotificationIcon = true,
  });

  final String title;
  final String subtitle;
  final IconData icon;
  final Color? accent;
  final List<Widget>? actions;
  final VoidCallback? onBack;
  final String fallback;
  final bool showNotificationIcon;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return DecoratedBox(
      decoration: BoxDecoration(
        color: palette.card,
        border: Border(bottom: BorderSide(color: palette.border)),
      ),
      child: SafeArea(
        bottom: false,
        child: SizedBox(
          height: CommonHeaderTokens.height,
          child: Padding(
            padding: CommonHeaderTokens.padding,
            child: Row(
              children: [
                CommonBackButton(
                  onPressed: onBack,
                  fallback: fallback,
                  color: palette.textPrimary,
                  backgroundColor: palette.backgroundSoft,
                ),
                const SizedBox(width: 10),
                Container(
                  width: 42,
                  height: 42,
                  decoration: BoxDecoration(
                    color: palette.primarySoft,
                    borderRadius: BorderRadius.circular(AppRadius.md),
                  ),
                  child: Icon(icon, color: palette.primary, size: 20),
                ),
                const SizedBox(width: 10),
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
                      Text(
                        subtitle,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: Theme.of(context).textTheme.bodySmall?.copyWith(
                              color: palette.textSecondary,
                            ),
                      ),
                    ],
                  ),
                ),
                if (actions != null) ...[
                  const SizedBox(width: 8),
                  ...actions!,
                ],
                if (showNotificationIcon) ...[
                  const SizedBox(width: 8),
                  CommonNotificationIcon(
                    iconColor: palette.textPrimary,
                    backgroundColor: palette.backgroundSoft,
                  ),
                ],
              ],
            ),
          ),
        ),
      ),
    );
  }
}
