import 'dart:async';
import 'dart:collection';
import 'dart:convert';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:stomp_dart_client/stomp_dart_client.dart';

import '../../features/call/call_service.dart';
import '../../features/call/call_state.dart';
import '../../features/dashboard/data/dashboard_repository.dart';
import '../../features/dashboard/domain/ride_offer_window.dart';
import '../../features/dashboard/domain/ride_request_events.dart';
import '../../features/dashboard/presentation/ride_offer_strings.dart';
import '../../features/trips/domain/ride_request.dart';
import '../api/api_endpoints.dart';
import '../constants/app_constants.dart';
import '../location/active_ride_relay.dart';
import '../models/money.dart';
import '../network/token_refresh_service.dart';
import '../config/app_config.dart';
import '../notifications/in_app_notification_store.dart';
import '../notifications/notification_service.dart';
import 'ride_service_socket_client.dart';
import 'ride_cancellation.dart';
import 'ride_lifecycle_notices.dart';

final driverSocketProvider =
    StateNotifierProvider<DriverSocketNotifier, DriverSocketState>((ref) {
  return DriverSocketNotifier(ref);
});

class DriverSocketState {
  const DriverSocketState({
    this.isConnected = false,
    this.requests = const [],
    this.lastMessage,
  });

  final bool isConnected;
  final List<RideRequest> requests;
  final String? lastMessage;

  DriverSocketState copyWith({
    bool? isConnected,
    List<RideRequest>? requests,
    String? lastMessage,
  }) {
    return DriverSocketState(
      isConnected: isConnected ?? this.isConnected,
      requests: requests ?? this.requests,
      lastMessage: lastMessage ?? this.lastMessage,
    );
  }
}

class DriverSocketNotifier extends StateNotifier<DriverSocketState> {
  DriverSocketNotifier(this._ref) : super(const DriverSocketState());

  final Ref _ref;
  StompUnsubscribe? _offersUnsub;
  String? _driverId;
  Timer? _offerPoll;
  bool _pollingOffer = false;

  /// Offers that ended for this driver, newest last (bounded): never shown again.
  final LinkedHashSet<String> _endedOfferIds = LinkedHashSet<String>();
  static const int _maxRememberedEndedOffers = 50;

  /// One clean-up timer per listed offer (see [_acceptOffer]).
  final Map<String, Timer> _offerTimers = {};

  // Connection to Rider_RideService's STOMP endpoint (/ws): driver ride offers
  // (/topic/drivers/{driverId}/offers) and per-ride call/lifecycle topics.
  // Connects with a fresh token and refreshes it when the server refuses the connection (B2).
  late final RideServiceSocketClient _rideServiceClient = RideServiceSocketClient(
    websocketUrl: AppConfig.rideServiceWebsocketUrl,
    logTag: 'DriverSocket',
    tokenProvider: () => _ref.read(tokenRefreshServiceProvider).getValidAccessToken(),
    onAuthError: (failedToken) async {
      final service = _ref.read(tokenRefreshServiceProvider);
      final fresh = await service.refreshAccessToken(failedToken: failedToken);
      if (fresh == null) await service.endSession();
    },
  );
  StompUnsubscribe? _callTopicUnsub;
  String? _callTopicRideId;
  StompUnsubscribe? _lifecycleTopicUnsub;
  String? _lifecycleTopicRideId;
  final StreamController<Map<String, dynamic>> _rideEvents = StreamController<Map<String, dynamic>>.broadcast();

  /// Every frame of the subscribed ride's lifecycle topic (/topic/rides/{id}),
  /// e.g. the early-drop decision events the live trip screen waits for.
  Stream<Map<String, dynamic>> get rideEvents => _rideEvents.stream;

  final StreamController<RideCancellation> _rideCancellations = StreamController<RideCancellation>.broadcast();

  /// Rides cancelled by the customer (or ops) from any channel: the lifecycle frame, an FCM push ([reportRideCancelled])
  /// or a status read. Every trip screen listens and leaves the trip (see RideCancellationGuard).
  Stream<RideCancellation> get rideCancellations => _rideCancellations.stream;

  /// A cancellation learnt outside the socket (FCM push). Ignored for a ride the driver cancelled themselves.
  void reportRideCancelled(String? rideId, {String? reason}) {
    if (rideId == null || rideId.isEmpty || SelfCancelledRides.contains(rideId)) return;
    if (!_rideCancellations.isClosed) _rideCancellations.add(RideCancellation(rideId: rideId, reason: reason));
  }

  Future<void> connect(String driverId) async {
    // Already connecting or connected to this driver — don't tear down the in-progress connection.
    if (_driverId == driverId && _offersUnsub != null) return;
    disconnect();
    _driverId = driverId;
    _rideServiceClient.onConnected = () {
      if (!mounted || _driverId != driverId) return;
      state = state.copyWith(isConnected: true);
      unawaited(_reconcilePendingOffer(driverId));
    };
    _rideServiceClient.onDisconnected = () {
      if (!mounted) return;
      state = state.copyWith(isConnected: false);
    };
    _offerPoll = Timer.periodic(const Duration(seconds: 5), (_) => unawaited(_reconcilePendingOffer(driverId)));
    // ignore: avoid_print
    print('[DriverSocket] subscribing to offers for driver $driverId');
    // Live ride offers arrive on Rider_RideService's own socket; the
    // subscription is (re)established automatically on every reconnect.
    _offersUnsub = _rideServiceClient.subscribeWithRetry(
      destination: SocketTopics.driverOffers(driverId),
      stillWanted: () => _driverId == driverId,
      callback: _handleDriverMessage,
    );
    unawaited(_reconcilePendingOffer(driverId));
  }

  /// Recovers a ride offer this driver may have missed while disconnected —
  /// the original WS push (and FCM fallback) are both fire-and-forget with no
  /// retry, so any offer sent during a connectivity gap is otherwise lost for
  /// good even though it's still open server-side until it expires.
  Future<void> _reconcilePendingOffer(String driverId) async {
    if (_pollingOffer) return;
    _pollingOffer = true;
    try {
      final ride = await _ref
          .read(dashboardRepositoryProvider)
          .fetchPendingOffer(driverId);
      if (ride != null) addExternalRideRequest(ride);
    } catch (_) {
      // Best-effort — the next reconnect (or the live socket, if it was this
      // check that was the fluke) will get another chance.
    } finally {
      _pollingOffer = false;
    }
  }

  void _handleDriverMessage(StompFrame frame) {
    // ignore: avoid_print
    print('[DriverSocket] message received: ${frame.body}');
    final body = frame.body;
    if (body == null || body.isEmpty) return;
    final Object? data;
    try {
      data = jsonDecode(body);
    } catch (_) {
      return;
    }
    if (data is! Map) return;

    final map = Map<String, dynamic>.from(data);
    final event = map['event']?.toString();
    // Anything other than a ride offer (or an untagged payload, treated as one)
    // that isn't handled below is ignored.
    if (event != null && !RideOfferFrames.handled.contains(event)) return;
    if (event != null && RideOfferFrames.ending.contains(event)) {
      final rideId = map['rideId']?.toString();
      if (rideId == null || rideId.isEmpty) return;
      unsubscribeFromRideCallEvents(rideId);
      unawaited(NotificationService.cancelRideRequestNotification(rideId));
      if (event == RideOfferFrames.expired) {
        // The driver's own countdown normally closed it already; this is the server's word for it.
        endOffer(rideId, message: RideOfferStrings.expiredMessage);
        return;
      }
      final taken = event == RideOfferFrames.taken;
      final body = taken ? RideOfferStrings.takenBody : RideOfferStrings.withdrawnBody(map['reason']?.toString());
      endOffer(rideId, message: taken ? RideOfferStrings.takenMessage : body);
      _addInAppNotification(
        title: taken ? RideOfferStrings.takenTitle : RideOfferStrings.cancelledTitle,
        body: body,
        rideId: rideId,
        event: event,
      );
      unawaited(NotificationService.showRideEventNotification(
        title: taken ? RideOfferStrings.takenNotificationTitle : RideOfferStrings.cancelledNotificationTitle,
        body: taken ? RideOfferStrings.takenNotificationBody : body,
        rideId: rideId,
      ));
      return;
    }

    final ride = RideRequest.fromJson(map);
    if (!_acceptOffer(ride)) return;
    _addInAppNotification(
      title: 'New ride request',
      body:
          '${Money.formatOrZero(ride.amount, decimalDigits: 0)} - ${ride.pickup ?? 'Pickup'} to ${ride.drop ?? 'Drop'}',
      rideId: ride.rideId,
      event: 'new_ride',
    );
    unawaited(NotificationService.showRideRequestNotification(
      rideId: ride.rideId,
      pickup: ride.pickup ?? 'Unknown pickup',
      drop: ride.drop ?? 'Unknown drop',
      amount: ride.amount,
    ));
  }

  /// Merges a ride request that arrived via a channel other than the STOMP
  /// socket (currently: FCM push, which fires while the socket may be
  /// disconnected — e.g. app backgrounded) into the same [requests] list the
  /// socket path populates. Without this, the driver got the push
  /// notification but the ride never appeared on screen, because the
  /// request dialog/list only ever read state written by [_handleDriverMessage].
  void addExternalRideRequest(RideRequest ride) {
    if (!_acceptOffer(ride)) return;
    _addInAppNotification(
      title: 'New ride request',
      body:
          '${Money.formatOrZero(ride.amount, decimalDigits: 0)} - ${ride.pickup ?? 'Pickup'} to ${ride.drop ?? 'Drop'}',
      rideId: ride.rideId,
      event: 'new_ride',
    );
  }

  /// Adds a new offer to [DriverSocketState.requests], with its closing instant fixed at arrival
  /// ([RideOfferWindow.stamp]) and a clean-up timer, so an offer can never outlive its window even when no dialog is
  /// on screen. False (and nothing changes) for a blank id, an offer already listed, or one this driver already
  /// answered or saw end: the pending-offer poll can return an offer for a moment after the driver declined it.
  bool _acceptOffer(RideRequest ride) {
    if (ride.rideId.isEmpty || ride.rideId == 'null') return false;
    if (_endedOfferIds.contains(ride.rideId)) return false;
    if (state.requests.any((item) => item.rideId == ride.rideId)) return false;
    final stamped = RideOfferWindow.stamp(ride, DateTime.now());
    final closesIn = stamped.offerExpiresAt!.difference(DateTime.now().toUtc()) + RideOfferWindow.cleanupGrace;
    _offerTimers.remove(ride.rideId)?.cancel();
    _offerTimers[ride.rideId] = Timer(closesIn.isNegative ? Duration.zero : closesIn, () {
      _offerTimers.remove(ride.rideId);
      if (state.requests.any((item) => item.rideId == ride.rideId)) {
        endOffer(ride.rideId, message: RideOfferStrings.expiredMessage);
      }
    });
    state = state.copyWith(requests: [...state.requests, stamped]);
    return true;
  }

  /// Ends the driver's open offer of [rideId] (timed out, declined, taken by another driver, cancelled or withdrawn):
  /// drops it from [DriverSocketState.requests], which closes its dialog, and remembers it so a late poll or push
  /// cannot show it again.
  void endOffer(String rideId, {String? message}) {
    _rememberEnded(rideId);
    _offerTimers.remove(rideId)?.cancel();
    state = state.copyWith(
      requests: state.requests.where((ride) => ride.rideId != rideId).toList(),
      lastMessage: message,
    );
  }

  void removeRequest(String rideId) => endOffer(rideId);

  void clearAllRequests() {
    for (final ride in state.requests) {
      _rememberEnded(ride.rideId);
    }
    for (final timer in _offerTimers.values) {
      timer.cancel();
    }
    _offerTimers.clear();
    state = state.copyWith(requests: []);
  }

  void _rememberEnded(String rideId) {
    _endedOfferIds.remove(rideId);
    _endedOfferIds.add(rideId);
    while (_endedOfferIds.length > _maxRememberedEndedOffers) {
      _endedOfferIds.remove(_endedOfferIds.first);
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

  /// Subscribes to a ride's call-signaling topic (/topic/rides/{rideId}/call)
  /// on Rider_RideService's own socket, for the lifetime of the active trip —
  /// call this once the driver accepts/starts a ride (see trip_details_screen's
  /// initState) and [unsubscribeFromRideCallEvents] once it ends.
  void subscribeToRideCallEvents(String rideId) {
    if (_callTopicRideId == rideId && _callTopicUnsub != null) return;
    unsubscribeFromRideCallEvents(_callTopicRideId);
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

  void unsubscribeFromRideCallEvents([String? onlyIfRideId]) {
    if (onlyIfRideId != null && _callTopicRideId != onlyIfRideId) return;
    _callTopicUnsub?.call();
    _callTopicUnsub = null;
    _callTopicRideId = null;
  }

  /// Subscribes to Rider_RideService's base lifecycle topic
  /// (/topic/rides/{rideId} — RideEventMessage{event,rideId,status,message,
  /// finalFare}) for the active trip. The driver app drives most transitions
  /// itself (accept/arrive/start/complete), but a customer-initiated
  /// cancellation (RIDE_CANCELLED) is server-driven and, like the call topic,
  /// was never wired here — the old monolith socket's ride_cancelled_by_user
  /// handling never fires for rides created via the migrated booking flow.
  /// Call this at the same point as [subscribeToRideCallEvents] (trip
  /// acceptance) and [unsubscribeFromRideLifecycleEvents] once the trip ends.
  void subscribeToRideLifecycleEvents(String rideId) {
    if (_lifecycleTopicRideId == rideId && _lifecycleTopicUnsub != null) return;
    unsubscribeFromRideLifecycleEvents(_lifecycleTopicRideId);
    _lifecycleTopicRideId = rideId;
    _lifecycleTopicUnsub = _rideServiceClient.subscribeWithRetry(
      destination: SocketTopics.rideLifecycle(rideId),
      stillWanted: () => _lifecycleTopicRideId == rideId,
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
        _handleRideLifecycleEvent(Map<String, dynamic>.from(data));
      },
    );
  }

  void unsubscribeFromRideLifecycleEvents([String? onlyIfRideId]) {
    if (onlyIfRideId != null && _lifecycleTopicRideId != onlyIfRideId) return;
    _lifecycleTopicUnsub?.call();
    _lifecycleTopicUnsub = null;
    _lifecycleTopicRideId = null;
  }

  /// RideEventMessage payload carries only a bare status string — no
  /// cancelledBy actor. The driver only needs to react when it did NOT
  /// initiate the cancellation itself (self-driven cancels are handled
  /// locally at the point the driver taps cancel), so treat any
  /// RIDE_CANCELLED the same as the old ride_cancelled_by_user socket event.
  void _handleRideLifecycleEvent(Map<String, dynamic> map) {
    if (!_rideEvents.isClosed) _rideEvents.add(map);
    final event = map['event']?.toString();
    if (event != null && RideLifecycleNotices.handles(event)) {
      _handleRideNotice(event, map);
      return;
    }
    if (!RideCancellationEvents.isCancellation(event)) return;
    final rideId = map['rideId']?.toString();
    final selfCancelled = SelfCancelledRides.contains(rideId);
    if (rideId != null) {
      unsubscribeFromRideCallEvents(rideId);
      unsubscribeFromRideLifecycleEvents(rideId);
    }
    ActiveRideRelay.notifyEnded(rideId);
    final reason = map['message']?.toString();
    // The driver's own cancel echoes back as RIDE_CANCELLED: nothing to announce, the trip screen already left.
    if (selfCancelled) return;
    reportRideCancelled(rideId, reason: (reason == null || reason.isEmpty) ? null : reason);
    final cancellationBody = reason == null || reason.isEmpty
        ? 'The customer cancelled this ride.'
        : 'The customer cancelled this ride. Reason: $reason';
    state = state.copyWith(
      requests: rideId == null
          ? state.requests
          : state.requests.where((ride) => ride.rideId != rideId).toList(),
      lastMessage: cancellationBody,
    );
    if (rideId != null) {
      unawaited(NotificationService.cancelRideRequestNotification(rideId));
    }
    _addInAppNotification(
      title: 'Ride cancelled',
      body: cancellationBody,
      rideId: rideId,
      event: event,
    );
    unawaited(NotificationService.showRideEventNotification(
      title: 'Ride Cancelled',
      body: cancellationBody,
      rideId: rideId,
    ));
  }

  /// Dispute and closing frames of the trip (F3, B4): told to the driver in the inbox and as a notification; a closed
  /// ride also ends the background relay.
  void _handleRideNotice(String event, Map<String, dynamic> map) {
    final rideId = map['rideId']?.toString();
    if (event == RideLifecycleNotices.rideClosed) {
      ActiveRideRelay.notifyEnded(rideId);
      return;
    }
    final notice = RideLifecycleNotices.textFor(event);
    if (notice == null) return;
    _addInAppNotification(title: notice.title, body: notice.body, rideId: rideId, event: event);
    unawaited(NotificationService.showRideEventNotification(title: notice.title, body: notice.body, rideId: rideId));
  }

  /// Handles a Rider_RideService call-signaling event (CallEventMessage: event/
  /// rideId/actorRole) exactly like the monolith-socket call_invite/
  /// call_answered/call_declined/call_ended branches used to, just fed from
  /// the new per-ride topic instead.
  void _handleCallEvent(Map<String, dynamic> map) {
    final event = map['event']?.toString();
    final rideId = map['rideId']?.toString() ?? '';
    final actorRole = map['actorRole']?.toString() ?? ActorRoles.customer;
    if (event == 'call_invite') {
      // Ignore echoed invite when this app initiated the call.
      if (actorRole == ActorRoles.driver) return;
      if (rideId.isNotEmpty) {
        state = state.copyWith(lastMessage: 'call_invite:$rideId');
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
      // Close the call screen if it's open (e.g., customer declined/ended the call)
      CallService.instance.notifyRemoteEnd();
    }
  }

  void disconnect() {
    _offerPoll?.cancel();
    _offerPoll = null;
    for (final timer in _offerTimers.values) {
      timer.cancel();
    }
    _offerTimers.clear();
    _offersUnsub?.call();
    _offersUnsub = null;
    _driverId = null;
    _rideServiceClient.dispose();
    _callTopicUnsub = null;
    _callTopicRideId = null;
    _lifecycleTopicUnsub = null;
    _lifecycleTopicRideId = null;
    state = const DriverSocketState();
  }

  @override
  void dispose() {
    disconnect();
    _rideEvents.close();
    _rideCancellations.close();
    super.dispose();
  }
}
