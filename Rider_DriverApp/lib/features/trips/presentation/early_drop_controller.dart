import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../domain/ride_snapshot.dart';
import '../domain/trip_action_constants.dart';

/// [escalated]: nobody accepted in time (or the customer disputed it on the call), so the server completed the trip at
/// the chargeable fare with an OPEN dispute for ops to review (RIDE_DISPUTE_OPENED, docs/RIDE_FLOW_FIXES_2026-11.md F3).
enum EarlyDropPhase { waiting, accepted, declined, cancelled, escalated }

class EarlyDropState {
  const EarlyDropState({
    required this.phase,
    this.expiresAt,
    this.remaining,
    this.byTimeout = false,
    this.snapshot,
  });

  final EarlyDropPhase phase;
  final DateTime? expiresAt;

  /// Time left to the customer's answer; null when the deadline is unknown.
  final Duration? remaining;

  /// The decision was the server's timeout action, not the customer's.
  final bool byTimeout;

  /// The latest ride read while waiting.
  final RideSnapshot? snapshot;

  bool get isFinal => phase != EarlyDropPhase.waiting;
  bool get timeIsUp => remaining != null && remaining == Duration.zero;

  EarlyDropState copyWith({
    EarlyDropPhase? phase,
    DateTime? expiresAt,
    Duration? remaining,
    bool? byTimeout,
    RideSnapshot? snapshot,
  }) =>
      EarlyDropState(
        phase: phase ?? this.phase,
        expiresAt: expiresAt ?? this.expiresAt,
        remaining: remaining ?? this.remaining,
        byTimeout: byTimeout ?? this.byTimeout,
        snapshot: snapshot ?? this.snapshot,
      );
}

/// Waits for the customer's answer to an early-drop request (section 7.3):
/// listens to the ride's `/topic/rides/{id}` events and also re-reads
/// GET /rides/{id} every [pollInterval], so a lost WebSocket frame never
/// blocks the driver. After the deadline it keeps polling: the server's
/// timeout sweep decides (accept or reject) and the next read shows it.
class EarlyDropController extends StateNotifier<EarlyDropState> {
  EarlyDropController({
    required this.rideId,
    required Future<RideSnapshot?> Function() fetchRide,
    Stream<Map<String, dynamic>>? events,
    DateTime? expiresAt,
    DateTime Function()? now,
    Duration pollInterval = TripActionConfig.earlyDropPollInterval,
  })  : _fetchRide = fetchRide,
        _now = now ?? DateTime.now,
        super(EarlyDropState(phase: EarlyDropPhase.waiting, expiresAt: expiresAt)) {
    state = state.copyWith(remaining: _remainingNow());
    _eventSub = events?.listen(_onEvent);
    _pollTimer = Timer.periodic(pollInterval, (_) => poll());
    _tickTimer = Timer.periodic(TripActionConfig.countdownTick, (_) => _tick());
  }

  final String rideId;

  /// The current state, for widgets that hold the controller itself.
  EarlyDropState get current => state;

  final Future<RideSnapshot?> Function() _fetchRide;
  final DateTime Function() _now;
  StreamSubscription<Map<String, dynamic>>? _eventSub;
  Timer? _pollTimer;
  Timer? _tickTimer;
  bool _polling = false;

  Duration? _remainingNow() {
    final at = state.expiresAt;
    if (at == null) return null;
    final left = at.difference(_now());
    return left.isNegative ? Duration.zero : left;
  }

  void _tick() {
    if (!mounted || state.isFinal) return;
    final left = _remainingNow();
    if (left != null) state = state.copyWith(remaining: left);
  }

  /// Re-reads the ride once. Read errors are ignored: the next poll retries.
  Future<void> poll() async {
    if (_polling || !mounted || state.isFinal) return;
    _polling = true;
    try {
      final ride = await _fetchRide();
      if (ride != null && mounted) _applySnapshot(ride);
    } catch (_) {
      // Offline for a moment; keep waiting.
    } finally {
      _polling = false;
    }
  }

  void _applySnapshot(RideSnapshot ride) {
    if (state.isFinal) return;
    final timedOut = state.timeIsUp;
    if (ride.isEarlyDropRequested) {
      state = state.copyWith(snapshot: ride, expiresAt: ride.earlyDropExpiresAt);
      _tick();
    } else if (ride.isFinished && ride.hasOpenDispute) {
      _finish(EarlyDropPhase.escalated, byTimeout: timedOut, snapshot: ride);
    } else if (ride.isFinished) {
      _finish(EarlyDropPhase.accepted, byTimeout: timedOut, snapshot: ride);
    } else if (ride.isCancelled) {
      _finish(EarlyDropPhase.cancelled, snapshot: ride);
    } else if (TripStatusGroups.inTrip.contains(ride.status)) {
      _finish(EarlyDropPhase.declined, byTimeout: timedOut, snapshot: ride);
    }
  }

  void _onEvent(Map<String, dynamic> event) {
    if (!mounted || state.isFinal) return;
    final eventRide = event['rideId']?.toString();
    if (eventRide != null && eventRide.isNotEmpty && eventRide != rideId) return;
    switch (event['event']?.toString()) {
      case EarlyDropEvents.accepted:
        _finish(EarlyDropPhase.accepted);
      case EarlyDropEvents.rideCompleted:
        final disputed = event['disputeStatus']?.toString() == DisputeStatuses.open;
        _finish(disputed ? EarlyDropPhase.escalated : EarlyDropPhase.accepted);
      case EarlyDropEvents.disputeOpened:
        _finish(EarlyDropPhase.escalated, byTimeout: state.timeIsUp);
      case EarlyDropEvents.autoAccepted:
        _finish(EarlyDropPhase.accepted, byTimeout: true);
      case EarlyDropEvents.declined:
        _finish(EarlyDropPhase.declined);
      case EarlyDropEvents.autoDeclined:
        _finish(EarlyDropPhase.declined, byTimeout: true);
      case EarlyDropEvents.rideCancelled:
        _finish(EarlyDropPhase.cancelled);
      case EarlyDropEvents.requested:
        final raw = event['earlyDropExpiresAt']?.toString();
        final at = raw == null ? null : DateTime.tryParse(raw);
        if (at != null) {
          state = state.copyWith(expiresAt: at);
          _tick();
        }
    }
  }

  void _finish(EarlyDropPhase phase, {bool byTimeout = false, RideSnapshot? snapshot}) {
    _stop();
    state = state.copyWith(phase: phase, byTimeout: byTimeout, snapshot: snapshot);
  }

  void _stop() {
    _pollTimer?.cancel();
    _tickTimer?.cancel();
    _eventSub?.cancel();
    _pollTimer = null;
    _tickTimer = null;
    _eventSub = null;
  }

  @override
  void dispose() {
    _stop();
    super.dispose();
  }
}
