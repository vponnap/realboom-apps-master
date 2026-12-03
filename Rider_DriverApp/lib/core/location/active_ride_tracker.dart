/// Messages the main isolate sends to the background location task (through
/// `FlutterForegroundTask.sendDataToTask`) when the driver's active ride
/// changes. Not user-visible.
class ActiveRideMessages {
  ActiveRideMessages._();

  static const String typeKey = 'type';
  static const String rideIdKey = 'rideId';
  static const String rideActive = 'activeRide.started';
  static const String rideEnded = 'activeRide.ended';

  static Map<String, Object?> started(String rideId) =>
      {typeKey: rideActive, rideIdKey: rideId};

  static Map<String, Object?> ended(String? rideId) =>
      {typeKey: rideEnded, rideIdKey: rideId};
}

/// What the background location task knows about the driver's active ride,
/// so it does not have to ask Rider_RideService (`driver-active`) on every
/// 5-second tick.
///
/// * Active ride known (from the app's own ride events, or a lookup): relay
///   straight to it, no lookup.
/// * Known to be idle: no lookup, except one safety re-check every
///   [idleRecheck] (covers a ride assigned while the app's main isolate was
///   not running, such as an admin reassignment).
/// * Unknown (task just started, or the server refused a relay): look up on
///   every tick, as before.
class ActiveRideTracker {
  ActiveRideTracker({
    DateTime Function()? now,
    this.idleRecheck = const Duration(seconds: 60),
  }) : _now = now ?? DateTime.now;

  final DateTime Function() _now;
  final Duration idleRecheck;

  String? _rideId;
  DateTime? _idleConfirmedAt;

  /// The active ride to relay to, or null when there is none or it is unknown.
  String? get rideId => _rideId;

  /// True when the task should ask the server which ride is active.
  bool get needsLookup {
    if (_rideId != null) return false;
    final idleAt = _idleConfirmedAt;
    if (idleAt == null) return true;
    return _now().difference(idleAt) >= idleRecheck;
  }

  /// A ride became the driver's active ride.
  void rideStarted(String rideId) {
    if (rideId.isEmpty) return;
    _rideId = rideId;
    _idleConfirmedAt = null;
  }

  /// The driver's ride ended. A message about another ride than the one held
  /// is ignored (it is stale).
  void rideEnded([String? rideId]) {
    if (rideId != null && _rideId != null && rideId != _rideId) return;
    _rideId = null;
    _idleConfirmedAt = _now();
  }

  /// The server answered a lookup: [rideId] is the active ride, or null for none.
  void lookupAnswered(String? rideId) {
    if (rideId == null || rideId.isEmpty) {
      rideEnded();
    } else {
      rideStarted(rideId);
    }
  }

  /// The server refused a relay for the held ride (no longer active or no
  /// longer this driver's): forget it and look up again on the next tick.
  void relayRejected() {
    _rideId = null;
    _idleConfirmedAt = null;
  }

  /// Applies a message from the main isolate; anything else is ignored.
  void handleMessage(Object? data) {
    if (data is! Map) return;
    final type = data[ActiveRideMessages.typeKey];
    final rideId = data[ActiveRideMessages.rideIdKey]?.toString();
    if (type == ActiveRideMessages.rideActive && rideId != null) {
      rideStarted(rideId);
    } else if (type == ActiveRideMessages.rideEnded) {
      rideEnded(rideId);
    }
  }
}
