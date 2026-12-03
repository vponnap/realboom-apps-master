import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../notifications/in_app_notification_store.dart';
import '../socket/driver_socket_service.dart';
import '../theme/app_theme.dart';

class CommonNotificationIcon extends ConsumerWidget {
  const CommonNotificationIcon({
    super.key,
    this.onPressed,
    this.iconColor,
    this.backgroundColor,
  });

  final VoidCallback? onPressed;
  final Color? iconColor;
  final Color? backgroundColor;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    final count = ref.watch(inAppNotificationsProvider).length +
        ref.watch(driverSocketProvider).requests.length;

    final bgColor = backgroundColor ?? palette.card;
    final fgColor = iconColor ?? palette.textPrimary;

    return Material(
      color: bgColor,
      shape: const CircleBorder(),
      elevation: 2,
      shadowColor: Colors.black.withValues(alpha: 0.12),
      child: Stack(
        clipBehavior: Clip.none,
        children: [
          IconButton(
            tooltip: 'Notifications',
            onPressed: onPressed ?? () => context.push('/detail/notifications'),
            icon: Icon(Icons.notifications_rounded, color: fgColor),
          ),
          if (count > 0)
            Positioned(
              right: 4,
              top: 4,
              child: Container(
                constraints: const BoxConstraints(minWidth: 17),
                padding:
                    const EdgeInsets.symmetric(horizontal: 4, vertical: 2),
                decoration: BoxDecoration(
                  color: palette.error,
                  shape: BoxShape.circle,
                ),
                child: Text(
                  count > 9 ? '9+' : '$count',
                  textAlign: TextAlign.center,
                  style: const TextStyle(
                    color: Colors.white,
                    fontSize: 9,
                    fontWeight: FontWeight.w900,
                    height: 1,
                  ),
                ),
              ),
            ),
        ],
      ),
    );
  }
}
