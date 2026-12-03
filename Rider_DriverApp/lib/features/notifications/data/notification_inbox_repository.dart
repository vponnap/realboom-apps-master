import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/api/api_endpoints.dart';
import '../../../core/network/dio_client.dart';

final notificationInboxRepositoryProvider = Provider<NotificationInboxRepository>((ref) {
  return NotificationInboxRepository(ref.watch(nmsDioProvider));
});

/// One message of the signed-in driver's Rider_NMS in-app inbox.
class InboxNotification {
  const InboxNotification({
    required this.id,
    required this.title,
    required this.message,
    required this.read,
    this.createdAt,
  });

  factory InboxNotification.fromJson(Map<String, dynamic> json) => InboxNotification(
        id: json['id']?.toString() ?? '',
        title: json['title']?.toString() ?? '',
        message: (json['message'] ?? json['body'])?.toString() ?? '',
        read: json['read'] == true,
        createdAt: json['createdAt']?.toString(),
      );

  final String id;
  final String title;
  final String message;
  final bool read;

  /// As NMS sends it (ISO text); formatted for display with the app's timezone helpers.
  final String? createdAt;
}

/// GET `/api/v1/nms/in-app/notifications` (privilege NMS_IN_APP_NOTIFICATION_LIST, granted to the DRIVER role):
/// `{success, responseObject: {content: [...], ...}}`, newest first, the caller taken from the token. An empty inbox is
/// an empty list, never an error.
class NotificationInboxRepository {
  NotificationInboxRepository(this._dio);

  static const int pageSize = 50;

  final Dio _dio;

  Future<List<InboxNotification>> fetch({int page = 0}) async {
    final response = await _dio.get<dynamic>(
      NmsServiceEndpoints.inAppNotifications(),
      queryParameters: {'page': page, 'size': pageSize},
    );
    return parse(response.data);
  }

  Future<void> markAllRead() => _dio.patch<dynamic>(NmsServiceEndpoints.inAppNotificationsReadAll());

  /// Reads the NMS envelope; anything unexpected (no page, no content) is an empty inbox.
  static List<InboxNotification> parse(Object? body) {
    if (body is! Map) return const [];
    final page = body['responseObject'];
    final content = page is Map ? page['content'] : (page is List ? page : null);
    if (content is! List) return const [];
    return content
        .whereType<Map>()
        .map((item) => InboxNotification.fromJson(Map<String, dynamic>.from(item)))
        .toList();
  }
}
