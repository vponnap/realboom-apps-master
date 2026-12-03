import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../../core/theme/app_theme.dart';
import '../../core/widgets/app_card.dart';
import '../../core/widgets/app_skeleton.dart';
import '../../core/widgets/app_ui.dart';
import '../../core/widgets/staggered_fade_in.dart';

class NotificationInboxScreen extends ConsumerStatefulWidget {
  const NotificationInboxScreen({super.key});

  @override
  ConsumerState<NotificationInboxScreen> createState() =>
      _NotificationInboxScreenState();
}

class _NotificationInboxScreenState
    extends ConsumerState<NotificationInboxScreen> {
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

  IconData _iconFor(String type) {
    return switch (type) {
      'NEW_RIDE_REQUEST' => Icons.directions_car_rounded,
      'RIDE_CANCELLED_BY_USER' => Icons.cancel_rounded,
      _ => Icons.notifications_rounded,
    };
  }

  Color _colorFor(String type) {
    return switch (type) {
      'NEW_RIDE_REQUEST' => AppColors.primary,
      'RIDE_CANCELLED_BY_USER' => AppColors.error,
      _ => AppColors.textSecondary,
    };
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Scaffold(
      appBar: AppBar(
        title: const Text('Notifications'),
        backgroundColor: Colors.transparent,
        flexibleSpace: Container(
          decoration: BoxDecoration(
            gradient: LinearGradient(
              colors: [palette.primaryDark, palette.primary],
              begin: Alignment.topLeft,
              end: Alignment.bottomRight,
            ),
          ),
        ),
        foregroundColor: Colors.white,
        elevation: 0,
        scrolledUnderElevation: 0,
        actions: [
          if (_notifications.any((n) => n['read'] == false))
            TextButton(
              onPressed: _markAllRead,
              style: TextButton.styleFrom(foregroundColor: Colors.white),
              child: const Text('Mark all read'),
            ),
        ],
      ),
      body: _loading
          ? const SkeletonList(showLeading: true, itemHeight: 76)
          : _notifications.isEmpty
              ? const AppEmptyState(
                  icon: Icons.notifications_none_rounded,
                  title: 'No notifications yet',
                  subtitle: 'Ride requests and account updates will show up here.',
                )
              : ListView.separated(
                  padding: const EdgeInsets.all(16),
                  itemCount: _notifications.length,
                  separatorBuilder: (_, __) => const SizedBox(height: 8),
                  itemBuilder: (context, index) {
                    final n = _notifications[index];
                    final type = n['type'] as String? ?? '';
                    final isUnread = n['read'] == false;
                    return StaggeredFadeIn(
                      delay: Duration(milliseconds: 35 * index.clamp(0, 10)),
                      child: AppCard(
                      padding: EdgeInsets.zero,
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
                                style: const TextStyle(fontSize: 13)),
                            const SizedBox(height: 2),
                            Text(
                              _formatTime(n['timestamp'] as String? ?? ''),
                              style: TextStyle(
                                  fontSize: 11,
                                  color: AppColors.textSecondary),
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
                    ),
                    );
                  },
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
