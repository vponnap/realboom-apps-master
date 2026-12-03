import 'package:flutter_riverpod/flutter_riverpod.dart';

/// Where a tapped notification should land, resolved from the FCM `data`
/// payload alone — see matrimonial-api's push senders (`InterestService`,
/// `MessagingService`), which always attach `type` plus the counterpart's
/// `profileId`/`fullName` and either `interestId` or `conversationId`.
class NotificationTarget {
  const NotificationTarget(this.location, {this.extra});

  final String location;

  /// go_router `extra` — only the chat route needs it (the other party's name,
  /// so the app bar isn't blank while the conversation loads).
  final Object? extra;

  @override
  bool operator ==(Object other) =>
      other is NotificationTarget && other.location == location;

  @override
  int get hashCode => location.hashCode;
}

/// The single mapping from a push payload to a route. Both push entry points
/// (a tap on the OS notification, and a tap in the in-app inbox) go through
/// this, so the two can't drift apart.
///
/// An unrecognized or incomplete payload falls back to the notification inbox
/// rather than nowhere: the app still visibly responds to the tap.
NotificationTarget notificationTargetFor(Map<String, dynamic> data) {
  final type = data['type']?.toString();
  final profileId = data['profileId']?.toString();
  final fullName = data['fullName']?.toString();

  switch (type) {
    case 'NEW_MESSAGE':
      // conversationId is in the payload too, but ChatScreen is keyed by the
      // other party's profileId (it lazily resolves/creates the conversation).
      if (profileId != null && profileId.isNotEmpty) {
        return NotificationTarget(
          '/chat/$profileId',
          extra: <String, dynamic>{'otherProfileName': fullName ?? 'Chat'},
        );
      }
      return const NotificationTarget('/messages');

    case 'NEW_INTEREST':
      // Straight to the received-interests list, which is where it can
      // actually be accepted or declined.
      return const NotificationTarget('/interests');

    case 'INTEREST_ACCEPTED':
    case 'NEW_MATCH':
      if (profileId != null && profileId.isNotEmpty) {
        return NotificationTarget('/profile/$profileId');
      }
      return const NotificationTarget('/matches');

    default:
      return const NotificationTarget('/notifications');
  }
}

/// A tap can arrive long before the app is in a state to honour it — from a
/// cold start (the router is still on `/splash`, auth hasn't resolved) or
/// while signed out. The target is parked here and replayed once the app is
/// actually ready, instead of being pushed into a redirect that throws it
/// away.
class PendingNotificationTargetNotifier extends Notifier<NotificationTarget?> {
  @override
  NotificationTarget? build() => null;

  void set(NotificationTarget target) => state = target;

  /// Read-and-clear: a parked target is honoured exactly once.
  NotificationTarget? take() {
    final target = state;
    state = null;
    return target;
  }
}

final pendingNotificationTargetProvider =
    NotifierProvider<PendingNotificationTargetNotifier, NotificationTarget?>(
      PendingNotificationTargetNotifier.new,
    );
