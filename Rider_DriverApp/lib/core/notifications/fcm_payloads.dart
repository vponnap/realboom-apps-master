import '../constants/app_constants.dart';
import '../models/money.dart';

class RideRequestPayload {
  final String rideId;
  final String pickup;
  final String drop;
  /// The offer's fare; push data is all strings, so it arrives as a number text or the JSON text of `{code, value}`.
  final Money? amount;
  final double distanceKm;

  /// CASH, UPI, CARD, WALLET... as the offer carries it (null on older pushes).
  final String? paymentMethod;

  /// When the offer closes (UTC), from the push variable `offerExpiresAt`; null on older pushes.
  final DateTime? offerExpiresAt;

  /// The offer's time-to-live in seconds (`offerTtlSeconds`); null on older pushes.
  final int? offerTtlSeconds;

  const RideRequestPayload({
    required this.rideId,
    required this.pickup,
    required this.drop,
    this.amount,
    required this.distanceKm,
    this.paymentMethod,
    this.offerExpiresAt,
    this.offerTtlSeconds,
  });

  factory RideRequestPayload.fromMap(Map<String, dynamic> d) =>
      RideRequestPayload(
        rideId: d['rideId'] as String? ?? '',
        pickup: d['pickup'] as String? ?? '',
        drop: d['drop'] as String? ?? '',
        amount: Money.fromJson(d['amount']),
        distanceKm: double.tryParse(d['distanceKm']?.toString() ?? '') ?? 0,
        paymentMethod: _nonEmpty(d['paymentMethod'] ?? d['payment_method']),
        offerExpiresAt: DateTime.tryParse(_nonEmpty(d['offerExpiresAt'] ?? d['expiresAt']) ?? '')?.toUtc(),
        offerTtlSeconds: int.tryParse(_nonEmpty(d['offerTtlSeconds']) ?? ''),
      );
}

String? _nonEmpty(Object? value) {
  final text = value?.toString().trim();
  return text == null || text.isEmpty ? null : text;
}

class RideCompletedPayload {
  final String rideId;
  final Money? fare;

  const RideCompletedPayload({required this.rideId, this.fare});

  factory RideCompletedPayload.fromMap(Map<String, dynamic> d) =>
      RideCompletedPayload(
        rideId: d['rideId'] as String? ?? '',
        fare: Money.fromJson(d['fare']),
      );
}

class RideCancelledPayload {
  final String rideId;
  final String reason;

  const RideCancelledPayload({required this.rideId, required this.reason});

  factory RideCancelledPayload.fromMap(Map<String, dynamic> d) =>
      RideCancelledPayload(
        rideId: d['rideId'] as String? ?? '',
        reason: d['reason'] as String? ?? '',
      );
}

class ChatPayload {
  final String senderId;
  final String senderName;
  final String message;

  const ChatPayload({
    required this.senderId,
    required this.senderName,
    required this.message,
  });

  factory ChatPayload.fromMap(Map<String, dynamic> d) => ChatPayload(
        senderId: d['senderId'] as String? ?? '',
        senderName: d['senderName'] as String? ?? 'Passenger',
        message: d['message'] as String? ?? '',
      );
}

class CallInvitePayload {
  final String rideId;
  final String callerRole;

  const CallInvitePayload({required this.rideId, required this.callerRole});

  factory CallInvitePayload.fromMap(Map<String, dynamic> d) => CallInvitePayload(
        rideId: d['rideId'] as String? ?? '',
        callerRole: d['callerRole'] as String? ?? ActorRoles.customer,
      );
}
