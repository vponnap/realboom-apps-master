import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/notifications/in_app_notification_store.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/timezone/app_date_time.dart';
import '../../../../core/widgets/app_card.dart';
import '../../../../core/widgets/app_scroll_view.dart';
import '../../../../core/widgets/app_skeleton.dart';
import '../../../../core/widgets/app_ui.dart';
import '../../../notifications/data/notification_inbox_repository.dart';
import '../../../notifications/notification_strings.dart';
import '../widgets/driver_detail_scaffold.dart';

/// Support -> Notifications: the driver's Rider_NMS in-app inbox (every ride, payout and account message NMS sent
/// to this driver), with this session's live socket alerts on top. It used to list the ride history instead, and any
/// failure of that call replaced the whole screen with "Something went wrong"; an empty inbox now shows the empty
/// state and a failed inbox keeps the live alerts with a retry banner.
class NotificationsScreen extends ConsumerStatefulWidget {
  const NotificationsScreen({super.key});

  @override
  ConsumerState<NotificationsScreen> createState() => _NotificationsScreenState();
}

class _NotificationsScreenState extends ConsumerState<NotificationsScreen> {
  late Future<List<InboxNotification>> _future = _load();

  Future<List<InboxNotification>> _load() => ref.read(notificationInboxRepositoryProvider).fetch();

  Future<void> _refresh() async {
    final next = _load();
    setState(() => _future = next);
    try {
      await next;
    } catch (_) {
      // Shown by the builder.
    }
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final liveNotifications = ref.watch(inAppNotificationsProvider);
    return DriverDetailScaffold(
      title: NotificationStrings.title,
      subtitle: NotificationStrings.subtitle,
      icon: Icons.notifications_outlined,
      accent: palette.primary,
      actions: [
        if (liveNotifications.isNotEmpty)
          IconButton(
            tooltip: NotificationStrings.clearLive,
            onPressed: () => ref.read(inAppNotificationsProvider.notifier).clear(),
            style: IconButton.styleFrom(
              backgroundColor: palette.card,
              foregroundColor: palette.textPrimary,
              fixedSize: const Size(38, 38),
              shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(10),
                side: BorderSide(color: palette.border),
              ),
            ),
            icon: const Icon(Icons.delete_outline, size: 18),
          ),
      ],
      child: FutureBuilder<List<InboxNotification>>(
        future: _future,
        builder: (context, snapshot) {
          if (snapshot.connectionState != ConnectionState.done && liveNotifications.isEmpty) {
            return const SkeletonList(itemCount: 5, itemHeight: 84, showLeading: true);
          }
          final failed = snapshot.hasError;
          final inbox = snapshot.data ?? const <InboxNotification>[];
          if (!failed && liveNotifications.isEmpty && inbox.isEmpty) {
            return RefreshIndicator(
              onRefresh: _refresh,
              child: ListView(
                physics: const AlwaysScrollableScrollPhysics(),
                children: const [
                  Padding(
                    padding: EdgeInsets.only(top: 64),
                    child: AppEmptyState(
                      key: ValueKey(NotificationStrings.emptyStateKey),
                      icon: Icons.notifications_none_outlined,
                      title: NotificationStrings.emptyTitle,
                      subtitle: NotificationStrings.emptySubtitle,
                    ),
                  ),
                ],
              ),
            );
          }
          return RefreshIndicator(
            onRefresh: _refresh,
            child: AppScrollView(
              padding: DriverDetailScaffold.listPadding(context),
              children: [
                if (failed)
                  AppCard(
                    key: const ValueKey(NotificationStrings.loadFailedKey),
                    margin: const EdgeInsets.only(bottom: 10),
                    child: Row(
                      children: [
                        Icon(Icons.cloud_off_outlined, color: palette.warning),
                        const SizedBox(width: 12),
                        const Expanded(child: Text(NotificationStrings.loadFailed)),
                        TextButton(onPressed: _refresh, child: const Text(NotificationStrings.retry)),
                      ],
                    ),
                  ),
                for (final item in liveNotifications) _LiveNotificationItem(item: item),
                for (final item in inbox) _InboxNotificationItem(item: item),
              ],
            ),
          );
        },
      ),
    );
  }
}

class _InboxNotificationItem extends StatelessWidget {
  const _InboxNotificationItem({required this.item});

  final InboxNotification item;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final when = formatInZone(item.createdAt, NotificationStrings.timePattern);
    return AppCard(
      margin: const EdgeInsets.only(bottom: 10),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          CircleAvatar(
            radius: 20,
            backgroundColor: palette.primary.withValues(alpha: 0.12),
            child: Icon(
              item.read ? Icons.notifications_none_outlined : Icons.notifications_active_outlined,
              color: palette.primary,
              size: 20,
            ),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  item.title,
                  style: TextStyle(
                    color: palette.textPrimary,
                    fontWeight: item.read ? FontWeight.w600 : FontWeight.w800,
                    fontSize: 14,
                  ),
                ),
                const SizedBox(height: 3),
                Text(item.message, style: TextStyle(color: palette.textSecondary, fontSize: 12)),
                if (when.isNotEmpty) ...[
                  const SizedBox(height: 5),
                  Text(when, style: TextStyle(color: palette.textMuted, fontSize: 11)),
                ],
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _LiveNotificationItem extends StatelessWidget {
  const _LiveNotificationItem({required this.item});

  final InAppNotification item;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return AppCard(
      margin: const EdgeInsets.only(bottom: 10),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          CircleAvatar(
            radius: 20,
            backgroundColor: palette.primary.withValues(alpha: 0.12),
            child: Icon(
              Icons.notifications_active_outlined,
              color: palette.primary,
              size: 20,
            ),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  item.title,
                  style: TextStyle(
                    color: palette.textPrimary,
                    fontWeight: FontWeight.w700,
                    fontSize: 14,
                  ),
                ),
                const SizedBox(height: 3),
                Text(
                  item.body,
                  style: TextStyle(
                    color: palette.textSecondary,
                    fontSize: 12,
                  ),
                ),
                const SizedBox(height: 5),
                Text(
                  TimeOfDay.fromDateTime(item.createdAt).format(context),
                  style: TextStyle(
                    color: palette.textMuted,
                    fontSize: 11,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

