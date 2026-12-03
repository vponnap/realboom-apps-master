import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../features/cab_booking/domain/map_models.dart';
import '../../features/cab_booking/providers/booking_flow_provider.dart';
import '../../features/call/call_state.dart';
import 'fcm_message_type.dart';
import 'fcm_payloads.dart';
import 'ride_lifecycle_alerts.dart';
import 'notification_service.dart';

class FcmMessageRouter {
  /// Applies a ride lifecycle push (early drop, payment result) to the booking
  /// flow like the matching socket frame, then re-reads the ride, because the
  /// socket may be down when the push arrives (7.3). Without a [container]
  /// (background isolate) there is no state to update. A failed re-read is
  /// left to the ride screens' own polling.
  static Future<void> applyRideLifecyclePush(ProviderContainer? container, Map<String, dynamic> data) async {
    if (container == null) return;
    final type = FcmMessageType.fromString(data['type'] as String?);
    if (!type.isRideLifecycleFrame) return;
    final notifier = container.read(bookingFlowProvider.notifier);
    notifier.applyLifecycleFrame({...data, 'event': data['type']});
    try {
      await notifier.refreshRideStatus();
    } catch (_) {
      // The ride screens re-read the ride every few seconds.
    }
  }

  // Set from main() before runApp so foreground call invites can update Riverpod state.
  static ProviderContainer? container;

  /// Set from main(): the user opened the app from a ride push (background or
  /// cold start), so the active ride is restored and its screen opened.
  static void Function(String? rideId)? onRidePushOpened;

  /// Shows a ride update notification (replaceable in tests).
  static Future<void> Function({required String title, required String body, String? rideId}) showRideUpdate =
      NotificationService.showRideUpdateNotification;

  static Future<void> setup() async {
    await NotificationService.requestFcmPermission();
    FirebaseMessaging.onMessage.listen((m) => handle(m, delivery: FcmDelivery.foreground));
    FirebaseMessaging.onMessageOpenedApp.listen((m) => handle(m, delivery: FcmDelivery.opened));
    // Handle the FCM message that cold-launched the app (terminated → tapped notification).
    final initial = await FirebaseMessaging.instance.getInitialMessage();
    if (initial != null) await handle(initial, delivery: FcmDelivery.opened);
  }

  /// Whether this delivery needs a local notification: in the foreground the
  /// system shows none; in the background it shows the push's own notification,
  /// so only a data-only push needs one; an opened push was already seen.
  static bool shouldShowLocal(FcmDelivery delivery, RemoteMessage message) => switch (delivery) {
        FcmDelivery.foreground => true,
        FcmDelivery.background => message.notification == null,
        FcmDelivery.opened => false,
      };

  static Future<void> handle(RemoteMessage message, {FcmDelivery delivery = FcmDelivery.background}) async {
    final type = FcmMessageType.fromString(message.data['type'] as String?);

    switch (type) {
      case FcmMessageType.driverAssigned:
        final p = DriverAssignedPayload.fromMap(message.data);
        await NotificationService.showDriverAssignedNotification(
          driverName: p.driverName,
          vehicleNumber: p.vehicleNumber,
        );
        // Foreground: also merge into bookingFlowProvider so the "driver on
        // the way" screen actually updates — the STOMP socket may be
        // disconnected (app backgrounded) when this push arrives.
        container?.read(bookingFlowProvider.notifier).assignDriver(
              DriverAssignment(
                rideId: p.rideId,
                driverId: '',
                driverName: p.driverName,
                vehicleNumber: p.vehicleNumber,
              ),
            );

      case FcmMessageType.driverEnRoute:
        await NotificationService.showDriverEnRouteNotification();
        // Foreground state merge — same reasoning as driverAssigned above.
        container?.read(bookingFlowProvider.notifier).handleRideEvent({
          'event': 'driver_en_route',
          'rideId': message.data['rideId'],
        });

      case FcmMessageType.driverArrived:
        await NotificationService.showDriverArrivedNotification();

      case FcmMessageType.rideStarted:
        await NotificationService.showRideStartedNotification();

      case FcmMessageType.rideCancelledByDriver:
        await NotificationService.showRideCancelledByDriverNotification();
        await _refreshRide();

      case FcmMessageType.noDriverFound:
        await NotificationService.showNoDriverFoundNotification();
        container?.read(bookingFlowProvider.notifier).handleRideEvent({
          'event': 'no_driver_found',
          'rideId': message.data['rideId'],
        });

      case FcmMessageType.chatMessage:
        final p = ChatPayload.fromMap(message.data);
        await NotificationService.showChatMessageNotification(
          title: p.senderName,
          body: p.message,
        );

      case FcmMessageType.callInvite:
        final p = CallInvitePayload.fromMap(message.data);
        if (container != null) {
          // Foreground: update Riverpod state directly so the overlay appears.
          container!.read(callInviteProvider.notifier).state = CallInvite(
            rideId: p.rideId,
            callerRole: p.callerRole,
          );
        } else {
          // Background isolate: show a notification the user can tap to open the app.
          await NotificationService.showCallInviteNotification(
            rideId: p.rideId,
            callerRole: p.callerRole,
          );
        }

      default:
        // Ride lifecycle pushes are handled below; driver-side and unknown types are ignored.
        break;
    }

    if (type.isRideLifecycleFrame) {
      final alert = rideLifecycleAlert(
        type,
        message.data,
        title: message.notification?.title ?? message.data['title'] as String?,
        body: message.notification?.body ?? message.data['body'] as String?,
      );
      if (alert != null && shouldShowLocal(delivery, message)) {
        await showRideUpdate(title: alert.title, body: alert.body, rideId: message.data['rideId'] as String?);
      }
      await applyRideLifecyclePush(container, message.data);
    }

    final isRidePush = message.data['entityType'] == 'RIDE' || message.data['rideId'] != null;
    if (delivery == FcmDelivery.opened && isRidePush && type != FcmMessageType.callInvite) {
      onRidePushOpened?.call(message.data['rideId'] as String?);
    }

    await NotificationService.storeNotification(
      title: message.data['title'] as String? ??
          message.notification?.title ??
          '',
      body: message.data['body'] as String? ??
          message.notification?.body ??
          '',
      type: message.data['type'] as String? ?? '',
      data: message.data,
    );
  }

  static Future<void> _refreshRide() async {
    try {
      await container?.read(bookingFlowProvider.notifier).refreshRideStatus();
    } catch (_) {
      // The ride screens re-read the ride every few seconds.
    }
  }
}

/// How a push reached the app.
enum FcmDelivery {
  /// onMessage: the app is in the foreground.
  foreground,

  /// The background isolate handler.
  background,

  /// The user tapped the push (onMessageOpenedApp or the cold-start message).
  opened,
}
