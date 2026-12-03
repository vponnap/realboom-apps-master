import 'package:flutter_riverpod/flutter_riverpod.dart';

final inAppNotificationsProvider = StateNotifierProvider<
    InAppNotificationsNotifier, List<InAppNotification>>((ref) {
  return InAppNotificationsNotifier();
});

class InAppNotification {
  const InAppNotification({
    required this.id,
    required this.title,
    required this.body,
    required this.createdAt,
    this.rideId,
    this.event,
  });

  final String id;
  final String title;
  final String body;
  final DateTime createdAt;
  final String? rideId;
  final String? event;
}

class InAppNotificationsNotifier
    extends StateNotifier<List<InAppNotification>> {
  InAppNotificationsNotifier() : super(const []);

  void add({
    required String title,
    required String body,
    String? rideId,
    String? event,
  }) {
    final now = DateTime.now();
    state = [
      InAppNotification(
        id: '${now.microsecondsSinceEpoch}-$event-$rideId',
        title: title,
        body: body,
        createdAt: now,
        rideId: rideId,
        event: event,
      ),
      ...state,
    ].take(50).toList();
  }

  void clear() {
    state = const [];
  }
}
