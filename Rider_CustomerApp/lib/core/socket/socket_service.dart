import 'dart:async';
import 'dart:convert';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:stomp_dart_client/stomp_dart_client.dart';

import '../../features/cab_booking/cab_booking_constants.dart';
import '../../features/cab_booking/data/booking_repository.dart';
import '../../features/cab_booking/domain/map_models.dart';
import '../../features/cab_booking/providers/booking_flow_provider.dart';
import '../../features/cab_booking/services/active_ride_restorer.dart';
import '../../features/call/call_service.dart';
import '../../features/call/call_state.dart';
import '../api/api_endpoints.dart';
import '../money/money.dart';
import '../constants/app_constants.dart';
import '../config/app_config.dart';
import '../network/token_refresh_service.dart';
import '../notifications/fcm_message_type.dart';
import '../notifications/in_app_notification_store.dart';
import '../notifications/notification_service.dart';
import '../notifications/ride_lifecycle_alerts.dart';
import '../storage/secure_storage.dart';
import 'ride_service_socket_client.dart';

final socketServiceProvider = Provider<SocketService>((ref) {
  final service = SocketService(ref);
  ref.onDispose(service.dispose);
  return service;
});

class SocketService {
  SocketService(Ref ref)
      : _ref = ref,
        _rideServiceClient = RideServiceSocketClient(
          websocketUrl: AppConfig.rideServiceWebsocketUrl,
          logTag: 'CustomerSocket',
          tokenProvider: () => ref.read(tokenRefreshServiceProvider).getValidAccessToken(),
        ) {
    _rideServiceClient.onConnected = () => unawaited(_reconcileActiveRide());
    final refresher = _ref.read(tokenRefreshServiceProvider);
    // A STOMP/WebSocket error (usually an expired token): refresh; the refresh event below reconnects.
    _rideServiceClient.onAuthFailure = () => unawaited(_recoverAuth(refresher));
    // After any successful refresh (REST 401, proactive, socket) reconnect so the socket carries the new token.
    _tokenRefreshedSub = refresher.tokenRefreshed.listen((_) {
      if (_userId != null) _rideServiceClient.reconnect();
    });
  }

  final Ref _ref;
  String? _userId;
  StreamSubscription<String>? _tokenRefreshedSub;

  // Connection to Rider_RideService's STOMP endpoint (/api/v1/ride/ws): every ride topic (lifecycle,
  // location, chat, call) lives there. Opened at login and kept open (cheap: one idle socket).
  final RideServiceSocketClient _rideServiceClient;

  Future<void> _recoverAuth(TokenRefreshService refresher) async {
    if (_userId == null) return;
    final String? token;
    try {
      token = await refresher.refreshAccessToken();
    } catch (_) {
      // UAM unreachable: the socket's own reconnect loop tries again later.
      return;
    }
    if (token == null) {
      // UAM refused the refresh token: the session is over (same rule as the REST interceptor).
      await _ref.read(secureStorageProvider).clearAll();
      refresher.notifySessionExpired();
    }
  }

  void dispose() {
    _tokenRefreshedSub?.cancel();
  }

  StompUnsubscribe? _callTopicUnsub;
  String? _callTopicRideId;
  StompUnsubscribe? _locationTopicUnsub;
  StompUnsubscribe? _lifecycleTopicUnsub;
  bool _reconcilingRide = false;
  bool _rideReconcilePending = false;
  String? _lifecycleTopicRideId;

  /// Opens the RideService socket for this user. Ride updates arrive per ride on the lifecycle topic
  /// (see [subscribeToRideLifecycleEvents]); on every (re)connect the active ride is re-fetched so
  /// nothing missed while offline is lost.
  Future<void> connect(String userId) async {
    if (_rideServiceClient.connected && _userId == userId) return;
    _userId = userId;
    _rideServiceClient.connect();
    unawaited(_reconcileActiveRide());
  }

  /// Recovers ride status this customer may have missed while disconnected —
  /// the WS pushes for driver_assigned/otp_verified/ride_completed are all
  /// fire-and-forget with no retry, so any that fired during a connectivity
  /// gap are otherwise lost for good even though the ride moved on server-side.
  Future<void> _reconcileActiveRide() async {
    final rideId = _ref.read(bookingFlowProvider).rideId;
    if (rideId == null || rideId.isEmpty) {
      // No ride known locally (app killed, fresh login): ask the ride service for the active one (seeds + subscribes;
      // the app shell decides about navigation).
      await _ref.read(activeRideRestorerProvider).restore();
      return;
    }
    try {
      final booking =
          await _ref.read(bookingRepositoryProvider).fetchRideStatus(rideId);
      _ref.read(bookingFlowProvider.notifier).reconcileRideStatus(booking);
      if (RideStatuses.ended.contains(booking.status)) return;
      _subscribeToRideCallEvents(rideId);
      _subscribeToRideLifecycleEvents(rideId);
    } catch (_) {
      // Best-effort — the next reconnect gets another chance.
    }
  }

  /// Raises the in-app and local notifications for a RideService lifecycle event (RideEventMessage:
  /// event, rideId, status, message, finalFare). The ride state itself is refreshed from REST by the
  /// caller; these are only the user-visible alerts the old monolith socket used to drive.
  void _notifyLifecycleEvent(Map<String, dynamic> map) {
    final event = map['event']?.toString();
    final rideId = map['rideId']?.toString();
    switch (event) {
      case 'DRIVER_ASSIGNED':
        _addInAppNotification(
          title: 'Driver assigned',
          body: 'Your driver is on the way.',
          rideId: rideId,
          event: 'driver_assigned',
        );
        unawaited(NotificationService.showDriverAssignedNotification(
          driverName: 'Your driver',
          vehicleNumber: '',
        ));
      case 'DRIVER_ARRIVING':
        _addInAppNotification(
          title: 'Driver on the way',
          body: 'Your driver is heading to your pickup location.',
          rideId: rideId,
          event: 'driver_en_route',
        );
        unawaited(NotificationService.showDriverEnRouteNotification());
      case 'DRIVER_ARRIVED':
        _addInAppNotification(
          title: 'Driver has arrived',
          body: 'Your driver is waiting at the pickup location.',
          rideId: rideId,
          event: 'driver_arrived',
        );
        unawaited(NotificationService.showDriverArrivedNotification());
      case 'RIDE_STARTED':
        _addInAppNotification(
          title: 'Ride started',
          body: 'Your trip is underway.',
          rideId: rideId,
          event: 'otp_verified',
        );
        unawaited(NotificationService.showRideStartedNotification());
      case 'RIDE_COMPLETED':
        final fare = Money.fromJson(map['finalFare'])?.doubleValue;
        _addInAppNotification(
          title: 'Ride completed',
          body: fare == null
              ? 'You have arrived at your destination.'
              : 'You have arrived. Fare: Rs ${fare.toStringAsFixed(0)}.',
          rideId: rideId,
          event: 'ride_completed',
        );
        unawaited(NotificationService.showRideCompletedNotification(fare: fare));
      case RideLifecycleEvents.earlyDropRequested:
        _addInAppNotification(
          title: EarlyDropStrings.notificationTitle,
          body: EarlyDropStrings.notificationBody,
          rideId: rideId,
          event: 'early_drop_requested',
        );
        unawaited(NotificationService.showRideAlertNotification(
          title: EarlyDropStrings.notificationTitle,
          body: EarlyDropStrings.notificationBody,
        ));
      case 'NO_DRIVER':
        _addInAppNotification(
          title: 'No drivers available',
          body: "We couldn't find a driver for your ride. Please try again.",
          rideId: rideId,
          event: 'no_driver_found',
        );
        unawaited(NotificationService.showNoDriverFoundNotification());
      case RideLifecycleEvents.driverNearby ||
            RideLifecycleEvents.waitingChargeStarted ||
            RideLifecycleEvents.paymentPending ||
            RideLifecycleEvents.paymentCompleted ||
            RideLifecycleEvents.rideClosed ||
            RideLifecycleEvents.disputeOpened ||
            RideLifecycleEvents.disputeResolved:
        // In-app entry only: the matching push raises the system notification (no duplicate in the foreground).
        final alert = rideLifecycleAlert(FcmMessageType.fromString(event), map);
        if (alert != null) {
          _addInAppNotification(title: alert.title, body: alert.body, rideId: rideId, event: event?.toLowerCase());
        }
    }
  }

  /// Handles a Rider_RideService call-signaling event (CallEventMessage: event/
  /// rideId/actorRole — see _subscribeToRideCallEvents) exactly like the
  /// monolith-socket call_invite/call_answered/call_declined/call_ended branches
  /// above used to, just fed from the new per-ride topic instead.
  void _handleCallEvent(Map<String, dynamic> map) {
    final event = map['event']?.toString();
    final rideId = map['rideId']?.toString() ?? '';
    final actorRole = map['actorRole']?.toString() ?? ActorRoles.driver;
    if (event == 'call_invite') {
      // Ignore echoed invite when this app initiated the call.
      if (actorRole == ActorRoles.customer) return;
      if (rideId.isNotEmpty) {
        _ref.read(callInviteProvider.notifier).state =
            CallInvite(rideId: rideId, callerRole: actorRole);
      }
      return;
    }
    if (event == 'call_answered') {
      _ref.read(callAnsweredProvider.notifier).state = true;
      return;
    }
    if (event == 'call_declined' || event == 'call_ended') {
      _ref.read(callInviteProvider.notifier).state = null;
      _ref.read(callAnsweredProvider.notifier).state = false;
      // Close the call screen if it's open (e.g., driver declined/ended the call)
      CallService.instance.notifyRemoteEnd();
    }
  }

  void _addInAppNotification({
    required String title,
    required String body,
    String? rideId,
    String? event,
  }) {
    _ref.read(inAppNotificationsProvider.notifier).add(
          title: title,
          body: body,
          rideId: rideId,
          event: event,
        );
  }

  /// Subscribes to a ride's chat topic on Rider_RideService's own socket
  /// (/topic/rides/{rideId}/chat — a plain "/"-separated destination; unlike
  /// the monolith socket above, this broker is Rider_RideService's in-process
  /// simple broker, not relayed through RabbitMQ, so it has no restriction on
  /// embedded "/" in topic names). Connects that socket lazily on first use.
  StompUnsubscribe subscribeToRideChat(
    String rideId,
    void Function(Map<String, dynamic>) onMessage,
  ) {
    return _rideServiceClient.subscribeWithRetry(
      destination: SocketTopics.rideChat(rideId),
      callback: (frame) {
        final body = frame.body;
        if (body == null || body.isEmpty) return;
        final Object? data;
        try {
          data = jsonDecode(body);
        } catch (_) {
          return;
        }
        if (data is! Map) return;
        onMessage(Map<String, dynamic>.from(data));
      },
    );
  }

  /// Subscribes to a ride's call-signaling topic (/topic/rides/{rideId}/call)
  /// for the lifetime of that ride — unlike chat's screen-scoped subscription,
  /// an incoming call must be deliverable regardless of which screen is open,
  /// so this is opened as soon as a driver is assigned (see 'driver_assigned'
  /// above) and closed on ride completion/cancellation, not on screen dispose.
  void _subscribeToRideCallEvents(String rideId) {
    if (_callTopicRideId == rideId && _callTopicUnsub != null) return;
    _unsubscribeFromRideCallEvents();
    _callTopicRideId = rideId;
    _callTopicUnsub = _rideServiceClient.subscribeWithRetry(
      destination: SocketTopics.rideCall(rideId),
      stillWanted: () => _callTopicRideId == rideId,
      callback: (frame) {
        final body = frame.body;
        if (body == null || body.isEmpty) return;
        final Object? data;
        try {
          data = jsonDecode(body);
        } catch (_) {
          return;
        }
        if (data is! Map) return;
        _handleCallEvent(Map<String, dynamic>.from(data));
      },
    );
  }

  void _unsubscribeFromRideCallEvents() {
    _callTopicUnsub?.call();
    _callTopicUnsub = null;
    _callTopicRideId = null;
  }

  /// Subscribes to Rider_RideService's base lifecycle topic
  /// (/topic/rides/{rideId} — RideEventMessage{event,rideId,status,message,
  /// finalFare}) for a ride created via the migrated booking flow. RideService
  /// never publishes to the old monolith socket, so without this a ride
  /// created here gets no live updates at all (driver-assigned banner, live
  /// tracking, etc.) until the next reconnect-triggered REST poll happens to
  /// catch up — see _reconcileActiveRide.
  ///
  /// The payload is deliberately lean (a bare status string, no driver/otp/
  /// location), so on every event this re-fetches the full ride via REST and
  /// feeds it through the existing reconcileRideStatus path rather than
  /// hand-rolling a second state-update mechanism from the WS payload alone.
  void subscribeToRideLifecycleEvents(String rideId) =>
      _subscribeToRideLifecycleEvents(rideId);

  void _subscribeToRideLifecycleEvents(String rideId) {
    if (_lifecycleTopicRideId == rideId && _lifecycleTopicUnsub != null) return;
    _unsubscribeFromRideLifecycleEvents();
    _lifecycleTopicRideId = rideId;
    _subscribeToRideCallEvents(rideId);
    _locationTopicUnsub = _rideServiceClient.subscribeWithRetry(
      destination: '/topic/rides/$rideId/location',
      stillWanted: () => _lifecycleTopicRideId == rideId,
      callback: (frame) {
        try {
          final map = Map<String, dynamic>.from(jsonDecode(frame.body ?? '{}') as Map);
          _ref.read(bookingFlowProvider.notifier).updateDriverLocation(DriverLocation.fromJson(map));
        } catch (_) { /* Ignore malformed location frames; next ping replaces them. */ }
      },
    );
    _lifecycleTopicUnsub = _rideServiceClient.subscribeWithRetry(
      destination: SocketTopics.rideLifecycle(rideId),
      stillWanted: () => _lifecycleTopicRideId == rideId,
      callback: (frame) {
        final body = frame.body;
        if (body == null || body.isEmpty) return;
        try {
          final data = jsonDecode(body);
          if (data is Map) {
            final map = Map<String, dynamic>.from(data);
            // Early-drop and payment frames carry facts of their own (expiry, point, paymentStatus): apply them now so
            // the sheet / payment card react at once, then re-read the ride below as for every frame.
            _ref.read(bookingFlowProvider.notifier).applyLifecycleFrame(map);
            _notifyLifecycleEvent(map);
          }
        } catch (_) {
          // Malformed frame: the REST reconcile below still refreshes the ride.
        }
        unawaited(_reconcileRideFromLifecycleEvent(rideId));
      },
    );
  }

  Future<void> _reconcileRideFromLifecycleEvent(String rideId) async {
    if (_reconcilingRide) {
      _rideReconcilePending = true;
      return;
    }
    _reconcilingRide = true;
    try {
      do {
        _rideReconcilePending = false;
        try {
          final booking =
              await _ref.read(bookingRepositoryProvider).fetchRideStatus(rideId);
          _ref.read(bookingFlowProvider.notifier).reconcileRideStatus(booking);
          // Stay subscribed through RIDE_COMPLETED / PAYMENT_PENDING: a cash ride's RIDE_CLOSED event arrives only
          // after the driver confirms the cash. Stop once the ride can no longer change.
          if (RideStatuses.ended.contains(booking.status)) {
            _unsubscribeFromRideCallEvents();
            _unsubscribeFromRideLifecycleEvents();
          }
        } catch (_) {
          // The next lifecycle event or reconnect retries reconciliation.
        }
      } while (_rideReconcilePending && _lifecycleTopicRideId == rideId);
    } catch (_) {
      // Best-effort — the next event or reconnect gets another chance.
    } finally {
      _reconcilingRide = false;
    }
  }

  void _unsubscribeFromRideLifecycleEvents() {
    _locationTopicUnsub?.call();
    _locationTopicUnsub = null;
    _lifecycleTopicUnsub?.call();
    _lifecycleTopicUnsub = null;
    _lifecycleTopicRideId = null;
  }

  void disconnect() {
    _userId = null;
    _rideServiceClient.dispose();
    _callTopicUnsub = null;
    _callTopicRideId = null;
    _lifecycleTopicUnsub = null;
    _lifecycleTopicRideId = null;
  }

  bool get isConnected => _rideServiceClient.connected;
}
