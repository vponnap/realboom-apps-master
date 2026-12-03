import 'package:latlong2/latlong.dart';

import '../../../core/money/money.dart';
import 'json_readers.dart';

/// The driver's pending request to end the trip before the drop
/// (docs/RIDE_COMPLETION_SHARING_SUPPORT_CASH.md 7.3). Built from the
/// EARLY_DROP_REQUESTED socket frame / push (`earlyDropExpiresAt`, `dropLat`,
/// `dropLng`, `finalFare`) or from the ride re-read (`earlyDropExpiresAt`,
/// `actualDropLat/Lng`). Every field is optional: a lost frame or an older
/// backend must never block the customer's answer.
class EarlyDropRequest {
  const EarlyDropRequest({this.expiresAt, this.point, this.fare});

  /// Until when the customer may answer; after that the ride service applies its timeout action.
  final DateTime? expiresAt;

  /// Where the driver wants to end the trip.
  final LatLng? point;

  /// What will be charged: the original estimate (decision 0.1), never recomputed.
  final Money? fare;

  /// From an EARLY_DROP_REQUESTED frame or push data (values may arrive as strings in a push).
  factory EarlyDropRequest.fromFrame(Map<String, dynamic> frame) {
    final lat = readDouble(frame['dropLat']) ?? readDouble(frame['actualDropLat']);
    final lng = readDouble(frame['dropLng']) ?? readDouble(frame['actualDropLng']);
    final expires = readString(frame['earlyDropExpiresAt']);
    return EarlyDropRequest(
      expiresAt: expires == null ? null : DateTime.tryParse(expires),
      point: lat == null || lng == null ? null : LatLng(lat, lng),
      fare: readMoney(frame['finalFare']) ?? readMoney(frame['estimatedFare']),
    );
  }

  /// Keeps what this request knows and fills the gaps from [other].
  EarlyDropRequest mergedWith(EarlyDropRequest other) => EarlyDropRequest(
        expiresAt: expiresAt ?? other.expiresAt,
        point: point ?? other.point,
        fare: fare ?? other.fare,
      );

  /// Time left to answer at [now]; null when the expiry is unknown, zero once passed.
  Duration? remaining(DateTime now) {
    final expiry = expiresAt;
    if (expiry == null) return null;
    final left = expiry.difference(now);
    return left.isNegative ? Duration.zero : left;
  }
}

/// Outcome of the customer's answer to an early-drop request.
enum EarlyDropAnswerResult {
  /// The answer was taken.
  done,

  /// The request had already been decided (the other answer or the timeout); the ride was re-read.
  alreadyDecided,
}
