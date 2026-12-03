import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../features/auth/providers/auth_provider.dart';
import '../../features/call/call_state.dart';
import '../../features/subscription/subscription_constants.dart';
import '../../features/trips/domain/ride_request.dart';
import '../location/active_ride_relay.dart';
import '../models/money.dart';
import '../socket/driver_socket_service.dart';
import '../socket/ride_lifecycle_notices.dart';
import 'fcm_message_type.dart';
import 'fcm_payloads.dart';
import 'notification_service.dart';

class FcmMessageRouter {
  // Set from main() before runApp so foreground call invites can update Riverpod state.
  static ProviderContainer? container;

  static Future<void> setup() async {
    await NotificationService.requestFcmPermission();
    FirebaseMessaging.onMessage.listen(handle);
    FirebaseMessaging.onMessageOpenedApp.listen(handle);
    final initial = await FirebaseMessaging.instance.getInitialMessage();
    if (initial != null) await handle(initial);
  }

  static Future<void> handle(RemoteMessage message) async {
    final type = FcmMessageType.fromString(message.data['type'] as String?);

    switch (type) {
      case FcmMessageType.newRideRequest:
        final p = RideRequestPayload.fromMap(message.data);
        await NotificationService.showRideRequestNotification(
          rideId: p.rideId,
          pickup: p.pickup,
          drop: p.drop,
          amount: p.amount,
        );
        // Foreground: also merge into driverSocketProvider so the ride
        // actually shows up in the request dialog/list — the STOMP socket
        // may be disconnected (app was backgrounded) when this push
        // arrives, so it can't be relied on to deliver the same event.
        container?.read(driverSocketProvider.notifier).addExternalRideRequest(
              RideRequest(
                rideId: p.rideId,
                pickup: p.pickup,
                drop: p.drop,
                amount: p.amount,
                distanceKm: p.distanceKm,
                paymentMethod: p.paymentMethod,
                // The push carries the server's offer window, so the countdown matches the live offer's.
                offerExpiresAt: p.offerExpiresAt,
                offerTtlSeconds: p.offerTtlSeconds,
              ),
            );

      case FcmMessageType.rideCancelledByCustomer:
        final p = RideCancelledPayload.fromMap(message.data);
        // Foreground: the open trip screen leaves the trip (the STOMP frame may have been missed).
        container?.read(driverSocketProvider.notifier).reportRideCancelled(
              p.rideId,
              reason: p.reason.isEmpty ? null : p.reason,
            );
        await NotificationService.showRideEventNotification(
          title: 'Ride Cancelled',
          body: p.reason.isNotEmpty
              ? 'Customer cancelled: ${p.reason}'
              : 'Customer has cancelled the ride.',
          rideId: p.rideId,
        );

      case FcmMessageType.rideCompleted:
        final p = RideCompletedPayload.fromMap(message.data);
        await NotificationService.showRideEventNotification(
          title: 'Ride Completed',
          body: 'Fare collected: ${Money.formatOrZero(p.fare, decimalDigits: 0)}',
          rideId: p.rideId,
        );

      case FcmMessageType.chatMessage:
        final p = ChatPayload.fromMap(message.data);
        await NotificationService.showChatMessageNotification(
          title: p.senderName,
          body: p.message,
          // ChatPayload itself has no rideId field, but the server sends it
          // alongside the same key every other ride-scoped push uses.
          rideId: message.data['rideId'] as String?,
          senderName: p.senderName,
        );

      case FcmMessageType.driverApproved:
        await NotificationService.showRideEventNotification(
          title: "You're approved!",
          body: 'Your documents are verified — go online and start earning.',
        );
        // Foreground: refresh onboarding status now so the pending-approval
        // screen (or router redirect) picks up ACTIVE immediately.
        await container
            ?.read(authStateProvider.notifier)
            .refreshOnboardingStatus();

      case FcmMessageType.driverRejected:
        await NotificationService.showRideEventNotification(
          title: 'Action needed on your documents',
          body: 'Some documents were rejected. Please review and re-upload.',
        );
        await container
            ?.read(authStateProvider.notifier)
            .refreshOnboardingStatus();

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

      case FcmMessageType.rideDisputeOpened:
      case FcmMessageType.rideDisputeResolved:
      case FcmMessageType.paymentCompleted:
        final event = (message.data['type'] as String).toUpperCase();
        final notice = RideLifecycleNotices.textFor(event);
        if (notice != null) {
          await NotificationService.showRideEventNotification(
            title: message.notification?.title ?? notice.title,
            body: message.notification?.body ?? notice.body,
            rideId: message.data['rideId'] as String?,
          );
        }

      case FcmMessageType.rideClosed:
        ActiveRideRelay.notifyEnded(message.data['rideId'] as String?);

      case FcmMessageType.driverSubscriptionReminder:
        // Tapping it opens "My subscription" (NotificationService payload type, routed in main.dart).
        await NotificationService.showSubscriptionReminder(
          title: message.notification?.title ?? SubscriptionStrings.reminderTitle,
          body: message.notification?.body ?? SubscriptionStrings.reminderBody,
        );

      case FcmMessageType.unknown:
        // Gracefully ignore unknown types — future-proof for new server events
        break;

      default:
        // Driver app doesn't handle customer-side events (driverAssigned etc.)
        break;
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
}
