import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import '../../../../core/timezone/app_date_time.dart';

import '../../../../core/notifications/in_app_notification_store.dart';
import '../../../../core/notifications/notification_target.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_scaffold.dart';
import '../../../../core/widgets/empty_state.dart';
import '../../../../l10n/generated/app_localizations.dart';

class NotificationInboxScreen extends ConsumerWidget {
  const NotificationInboxScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final notifications = ref.watch(inAppNotificationsProvider);
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);

    return AppScaffold(
      title: l10n.notificationInboxTitle,
      actions: [
        if (notifications.isNotEmpty)
          TextButton(
            onPressed: () =>
                ref.read(inAppNotificationsProvider.notifier).clear(),
            child: Text(l10n.notificationInboxClearAll),
          ),
      ],
      body: notifications.isEmpty
          ? AppEmptyState(
              icon: PhosphorIconsBold.bell,
              title: l10n.notificationInboxEmptyTitle,
              subtitle: l10n.notificationInboxEmptySubtitle,
            )
          : ListView.separated(
              padding: const EdgeInsets.all(16),
              itemCount: notifications.length,
              separatorBuilder: (_, _) => const SizedBox(height: 8),
              itemBuilder: (context, index) {
                final item = notifications[index];
                // Same routing as a tap on the OS notification — one mapping
                // for both, so the inbox can't disagree with the tray.
                final target = notificationTargetFor(item.data ?? const {});
                return InkWell(
                  borderRadius: BorderRadius.circular(18),
                  onTap: () =>
                      context.push(target.location, extra: target.extra),
                  child: Container(
                    padding: const EdgeInsets.all(14),
                    decoration: BoxDecoration(
                      color: palette.card,
                      borderRadius: BorderRadius.circular(18),
                      border: Border.all(color: palette.border),
                      boxShadow: [
                        BoxShadow(
                          color: Colors.black.withValues(alpha: 0.03),
                          blurRadius: 12,
                          offset: const Offset(0, 4),
                        ),
                      ],
                    ),
                    child: Row(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Container(
                          width: 40,
                          height: 40,
                          decoration: BoxDecoration(
                            gradient: LinearGradient(
                              begin: Alignment.topLeft,
                              end: Alignment.bottomRight,
                              colors: [palette.kumkum, palette.pasupu],
                            ),
                            shape: BoxShape.circle,
                          ),
                          child: const Icon(
                            PhosphorIconsBold.heart,
                            color: Colors.white,
                            size: 18,
                          ),
                        ),
                        const SizedBox(width: 14),
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                item.title,
                                style: Theme.of(context).textTheme.titleSmall
                                    ?.copyWith(fontWeight: FontWeight.w700),
                              ),
                              const SizedBox(height: 3),
                              Text(
                                item.body,
                                style: Theme.of(context).textTheme.bodyMedium
                                    ?.copyWith(color: palette.textSecondary),
                              ),
                            ],
                          ),
                        ),
                        const SizedBox(width: 8),
                        Text(
                          formatInZone(item.createdAt, 'Hm'),
                          style: TextStyle(
                            fontSize: 11,
                            fontWeight: FontWeight.w600,
                            color: palette.kumkum,
                          ),
                        ),
                        const SizedBox(width: 4),
                        Icon(
                          PhosphorIconsBold.caretRight,
                          size: 14,
                          color: palette.textMuted,
                        ),
                      ],
                    ),
                  ),
                );
              },
            ),
    );
  }
}
