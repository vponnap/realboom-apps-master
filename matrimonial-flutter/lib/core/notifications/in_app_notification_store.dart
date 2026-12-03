import 'package:riverpod_annotation/riverpod_annotation.dart';

part 'in_app_notification_store.g.dart';

class InAppNotification {
  const InAppNotification({
    required this.id,
    required this.title,
    required this.body,
    required this.createdAt,
    this.data,
  });

  final String id;
  final String title;
  final String body;
  final DateTime createdAt;
  final Map<String, dynamic>? data;
}

/// Local, in-memory notification feed — populated by whichever live source
/// fires first for a given user (an FCM foreground message once Firebase is
/// configured, or a STOMP `/user/queue/errors`/message event) so the inbox
/// screen has something to show even before push is fully wired up.
@riverpod
class InAppNotifications extends _$InAppNotifications {
  @override
  List<InAppNotification> build() => const [];

  void add({
    required String title,
    required String body,
    Map<String, dynamic>? data,
  }) {
    final notification = InAppNotification(
      id: DateTime.now().microsecondsSinceEpoch.toString(),
      title: title,
      body: body,
      createdAt: DateTime.now(),
      data: data,
    );
    state = [notification, ...state];
  }

  void clear() => state = const [];
}
