/// A ride the customer (or ops) cancelled while this driver had it, from any channel: the ride's STOMP lifecycle frame,
/// an FCM push, or the ride status read back when the app returns to the foreground.
class RideCancellation {
  const RideCancellation({required this.rideId, this.reason});

  final String rideId;
  final String? reason;
}

/// Event names that mean "this ride was cancelled by someone other than the driver" (docs/RIDE_FLOW_FIXES_2026-11.md
/// section 3: `BOOKING_CANCELLED` is the alias of a cancelled ride).
class RideCancellationEvents {
  const RideCancellationEvents._();

  static const String rideCancelled = 'RIDE_CANCELLED';
  static const String bookingCancelled = 'BOOKING_CANCELLED';
  static const String rideCancelledByCustomer = 'RIDE_CANCELLED_BY_CUSTOMER';
  static const String rideCancelledByDriver = 'RIDE_CANCELLED_BY_DRIVER';
  static const String cancelledStatus = 'CANCELLED';

  /// True for every cancellation name except the driver's own (`RIDE_CANCELLED_BY_DRIVER`).
  static bool isCancellation(String? event) {
    final name = event?.toUpperCase();
    if (name == null || name == rideCancelledByDriver) return false;
    return name == rideCancelled || name == bookingCancelled || name.startsWith('$rideCancelled' '_');
  }
}

/// Rides this driver cancelled from the app. Their RIDE_CANCELLED frame carries no actor, so without this the
/// driver's own cancel would be announced as "cancelled by customer".
class SelfCancelledRides {
  SelfCancelledRides._();

  static final Set<String> _ids = <String>{};

  static void mark(String rideId) => _ids.add(rideId);

  static bool contains(String? rideId) => rideId != null && _ids.contains(rideId);

  static void clear() => _ids.clear();
}

/// User-visible text of the cancellation shown on the trip screens.
class RideCancellationStrings {
  const RideCancellationStrings._();

  static const String title = 'Ride cancelled by customer';
  static const String body = 'The customer cancelled this ride. You can go online for the next request.';
  static String bodyWithReason(String reason) => 'The customer cancelled this ride. Reason: $reason';
  static const String backHome = 'Back to Home';

  static const String dialogKey = 'ride-cancelled-dialog';
}
