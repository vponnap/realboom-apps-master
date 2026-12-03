import '../../trips/domain/ride_request.dart';

/// How long a driver has to answer a ride offer, and when it closes.
///
/// The server (Rider_DispatchService, `dispatch.offerTtlSeconds`, default 20 s) sends `offerTtlSeconds` and `expiresAt`
/// with every offer. The app counts down to `expiresAt`, unless the phone's clock disagrees with the server's (the
/// instant is in the past, or further away than the offer's own time-to-live): then it counts the time-to-live from the
/// moment the offer arrived, so a wrong phone clock can neither close every offer at once nor keep one open for long.
class RideOfferWindow {
  const RideOfferWindow._();

  /// Time to answer when the offer carries no time-to-live (matches the server default).
  static const int defaultSeconds = 20;

  /// How much later than "arrival + time-to-live" a server instant may be and still be trusted (network delay).
  static const Duration clockTolerance = Duration(seconds: 5);

  /// Extra time after an offer closes before the request list drops it on its own (when no dialog closed it).
  static const Duration cleanupGrace = Duration(seconds: 2);

  /// The offer's time-to-live, or [defaultSeconds] when it carries none (or a nonsense value).
  static int ttlSecondsOf(RideRequest ride) {
    final ttl = ride.offerTtlSeconds;
    return ttl == null || ttl <= 0 ? defaultSeconds : ttl;
  }

  /// When an offer that arrived at [receivedAt] closes, in UTC (see the class comment).
  static DateTime closesAt(RideRequest ride, DateTime receivedAt) {
    final received = receivedAt.toUtc();
    final ttl = Duration(seconds: ttlSecondsOf(ride));
    final local = received.add(ttl);
    final server = ride.offerExpiresAt?.toUtc();
    if (server == null) return local;
    final lead = server.difference(received);
    if (lead.isNegative || lead > ttl + clockTolerance) return local;
    return server;
  }

  /// [ride] with its closing instant fixed at arrival ([closesAt]), so every screen counts down to the same moment.
  static RideRequest stamp(RideRequest ride, DateTime receivedAt) =>
      ride.copyWith(offerExpiresAt: closesAt(ride, receivedAt), offerTtlSeconds: ttlSecondsOf(ride));

  /// Whole seconds left until [closes] at [now] (rounded up, never negative).
  static int secondsLeft(DateTime closes, DateTime now) {
    final millis = closes.toUtc().difference(now.toUtc()).inMilliseconds;
    if (millis <= 0) return 0;
    return (millis + 999) ~/ 1000;
  }
}
