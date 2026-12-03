import 'dart:convert';
import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../../core/theme/app_theme.dart';
import '../../core/widgets/app_card.dart';
import '../../core/widgets/app_back_navigation.dart';
import '../../core/widgets/app_loading.dart';
import '../../core/widgets/app_screen_header.dart';
import '../../core/widgets/app_ui.dart';

class NotificationInboxScreen extends StatefulWidget {
  const NotificationInboxScreen({super.key});

  @override
  State<NotificationInboxScreen> createState() =>
      _NotificationInboxScreenState();
}

class _NotificationInboxScreenState extends State<NotificationInboxScreen> {
  List<Map<String, dynamic>> _notifications = [];
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    final prefs = await SharedPreferences.getInstance();
    final stored = prefs.getStringList('notification_inbox') ?? [];
    setState(() {
      _notifications = stored
          .map((s) => Map<String, dynamic>.from(jsonDecode(s) as Map))
          .toList();
      _loading = false;
    });
  }

  Future<void> _markAllRead() async {
    final prefs = await SharedPreferences.getInstance();
    final stored = prefs.getStringList('notification_inbox') ?? [];
    final updated = stored.map((s) {
      final m = Map<String, dynamic>.from(jsonDecode(s) as Map);
      m['read'] = true;
      return jsonEncode(m);
    }).toList();
    await prefs.setStringList('notification_inbox', updated);
    setState(() {
      for (final n in _notifications) {
        n['read'] = true;
      }
    });
  }

  IconData _iconFor(String type) => switch (type) {
        'DRIVER_ASSIGNED' => Icons.directions_car_rounded,
        'DRIVER_EN_ROUTE' => Icons.directions_car_rounded,
        'DRIVER_ARRIVED' => Icons.pin_drop_rounded,
        'RIDE_STARTED' => Icons.play_circle_rounded,
        'RIDE_COMPLETED' => Icons.check_circle_rounded,
        'RIDE_CANCELLED_BY_DRIVER' => Icons.cancel_rounded,
        'NO_DRIVER_FOUND' => Icons.cancel_rounded,
        _ => Icons.notifications_rounded,
      };

  Color _colorFor(String type) => switch (type) {
        'DRIVER_ASSIGNED' => AppColors.primary,
        'DRIVER_EN_ROUTE' => AppColors.primary,
        'DRIVER_ARRIVED' => AppColors.primary,
        'RIDE_COMPLETED' => AppColors.success,
        'RIDE_CANCELLED_BY_DRIVER' => AppColors.error,
        'NO_DRIVER_FOUND' => AppColors.error,
        _ => AppColors.textSecondary,
      };

  @override
  Widget build(BuildContext context) {
    final unreadCount =
        _notifications.where((n) => n['read'] == false).length;

    return AppBackScope(
      child: Scaffold(
        backgroundColor: context.palette.background,
        body: Column(
          children: [
            AppScreenHeader(
              title: 'Notifications',
              subtitle: unreadCount == 0
                  ? 'You are all caught up'
                  : '$unreadCount unread',
              showNotificationAction: false,
              actions: [
                Material(
                  color: context.palette.textOnPrimary.withValues(alpha: 0.14),
                  shape: const CircleBorder(),
                  child: IconButton(
                    tooltip: 'Mark all as read',
                    onPressed: unreadCount == 0 ? null : _markAllRead,
                    color: context.palette.textOnPrimary,
                    disabledColor:
                        context.palette.textOnPrimary.withValues(alpha: 0.48),
                    icon: const Icon(Icons.done_all_rounded, size: 21),
                  ),
                ),
              ],
            ),
          Expanded(
            child: _loading
                ? const AppLoadingState(label: 'Loading notifications...')
                : _notifications.isEmpty
                    ? const AppEmptyState(
                        icon: Icons.notifications_none_rounded,
                        title: 'No notifications yet',
                        subtitle: 'Ride updates will appear here',
                      )
                    : ListView.separated(
                        keyboardDismissBehavior:
                            ScrollViewKeyboardDismissBehavior.onDrag,
                        physics: const AlwaysScrollableScrollPhysics(),
                        padding: const EdgeInsets.all(16),
                        itemCount: _notifications.length,
                        separatorBuilder: (_, __) =>
                            const SizedBox(height: 8),
                        itemBuilder: (context, index) {
                          final n = _notifications[index];
                          final type = n['type'] as String? ?? '';
                          final isUnread = n['read'] == false;
                          return AppCard(
                            child: ListTile(
                              leading: CircleAvatar(
                                backgroundColor:
                                    _colorFor(type).withValues(alpha: 0.12),
                                child: Icon(_iconFor(type),
                                    color: _colorFor(type), size: 20),
                              ),
                              title: Text(
                                n['title'] as String? ?? '',
                                style: TextStyle(
                                  fontWeight: isUnread
                                      ? FontWeight.w800
                                      : FontWeight.w500,
                                ),
                              ),
                              subtitle: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Text(n['body'] as String? ?? '',
                                      style: TextStyle(fontSize: 13)),
                                  const SizedBox(height: 2),
                                  Text(
                                    _formatTime(
                                        n['timestamp'] as String? ?? ''),
                                    style: TextStyle(
                                        fontSize: 11,
                                        color: context.palette.textSecondary),
                                  ),
                                ],
                              ),
                              isThreeLine: true,
                              trailing: isUnread
                                  ? CircleAvatar(
                                      radius: 5,
                                      backgroundColor: AppColors.primary)
                                  : null,
                            ),
                          );
                        },
                      ),
          ),
          ],
        ),
      ),
    );
  }

  String _formatTime(String iso) {
    try {
      final dt = DateTime.parse(iso).toLocal();
      final now = DateTime.now();
      final diff = now.difference(dt);
      if (diff.inMinutes < 1) return 'Just now';
      if (diff.inHours < 1) return '${diff.inMinutes}m ago';
      if (diff.inDays < 1) return '${diff.inHours}h ago';
      return '${diff.inDays}d ago';
    } catch (_) {
      return '';
    }
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// IRCTC gradient header
// ─────────────────────────────────────────────────────────────────────────────

class _NotificationHeader extends StatelessWidget {
  const _NotificationHeader({
    required this.unreadCount,
    required this.onMarkAllRead,
  });

  final int unreadCount;
  final VoidCallback onMarkAllRead;

  @override
  Widget build(BuildContext context) {
    final hasUnread = unreadCount > 0;
    return Container(
      decoration: BoxDecoration(
        gradient: LinearGradient(
          colors: [AppColors.primaryDark, AppColors.primary],
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
        ),
      ),
      child: SafeArea(
        bottom: false,
        child: Padding(
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 20),
          child: Row(
            children: [
              GestureDetector(
                onTap: () => navigateBack(context),
                child: Container(
                  width: 38,
                  height: 38,
                  decoration: BoxDecoration(
                    color: AppColors.white.withValues(alpha: 0.15),
                    shape: BoxShape.circle,
                  ),
                  child: Icon(Icons.arrow_back_rounded,
                      color: AppColors.white, size: 18),
                ),
              ),
              const SizedBox(width: 12),
              Container(
                width: 38,
                height: 38,
                decoration: BoxDecoration(
                  color: AppColors.white.withValues(alpha: 0.15),
                  borderRadius: BorderRadius.circular(10),
                ),
                child: Icon(Icons.notifications_rounded,
                    color: AppColors.white, size: 20),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Text(
                      'Notifications',
                      style: TextStyle(
                        color: AppColors.white,
                        fontSize: 16,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    Text(
                      unreadCount > 0
                          ? '$unreadCount unread'
                          : 'All caught up',
                      style: TextStyle(
                        color: AppColors.white.withValues(alpha: 0.65),
                        fontSize: 11,
                        fontWeight: FontWeight.w500,
                      ),
                    ),
                  ],
                ),
              ),
              if (hasUnread)
                TextButton(
                  onPressed: onMarkAllRead,
                  style: TextButton.styleFrom(
                    foregroundColor: AppColors.white,
                    backgroundColor: AppColors.white.withValues(alpha: 0.15),
                    padding: const EdgeInsets.symmetric(
                        horizontal: 10, vertical: 6),
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(8),
                    ),
                    minimumSize: Size.zero,
                    tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                  ),
                  child: Text(
                    'Mark read',
                    style: TextStyle(fontSize: 12, fontWeight: FontWeight.w700),
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }
}
