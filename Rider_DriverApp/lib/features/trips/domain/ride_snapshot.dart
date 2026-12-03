import '../../../core/models/money.dart';
import 'trip_action_constants.dart';
import 'waiting_charge.dart';

/// The parts of Rider_RideService's `RideResponse` the trip screens react to
/// (status, early-drop times, payment method, waiting at the pickup, dispute).
class RideSnapshot {
  const RideSnapshot({
    required this.rideId,
    required this.status,
    this.earlyDropRequestedAt,
    this.earlyDropExpiresAt,
    this.paymentMethod,
    this.paymentStatus,
    this.estimatedFare,
    this.finalFare,
    this.waiting,
    this.waitingMinutes,
    this.waitingCharge,
    this.disputeStatus,
  });

  final String rideId;
  final String status;
  final DateTime? earlyDropRequestedAt;
  final DateTime? earlyDropExpiresAt;
  final String? paymentMethod;
  final String? paymentStatus;
  final Money? estimatedFare;
  final Money? finalFare;

  /// Arrival time, free minutes and rate once the driver is at the pickup.
  final WaitingInfo? waiting;
  final int? waitingMinutes;
  final Money? waitingCharge;

  /// `OPEN` while ops review an escalated early drop; null when there is no dispute.
  final String? disputeStatus;

  bool get isEarlyDropRequested => status == TripStatusGroups.earlyDropRequested;
  bool get isFinished => TripStatusGroups.finished.contains(status);
  bool get isCancelled => status == TripStatusGroups.cancelled;
  bool get isAtOrPastPickup => TripStatusGroups.atOrPastPickup.contains(status);
  bool get hasOpenDispute => disputeStatus == DisputeStatuses.open;

  factory RideSnapshot.fromJson(Map<String, dynamic> json) {
    DateTime? time(String key) {
      final raw = json[key]?.toString();
      return raw == null ? null : DateTime.tryParse(raw);
    }

    return RideSnapshot(
      rideId: (json['id'] ?? json['rideId'] ?? '').toString(),
      status: (json['status'] ?? '').toString(),
      earlyDropRequestedAt: time('earlyDropRequestedAt'),
      earlyDropExpiresAt: time('earlyDropExpiresAt'),
      paymentMethod: json['paymentMethod']?.toString(),
      paymentStatus: json['paymentStatus']?.toString(),
      estimatedFare: Money.fromJson(json['estimatedFare']),
      finalFare: Money.fromJson(json['finalFare']),
      waiting: WaitingInfo.fromMap(json),
      waitingMinutes: (json['waitingMinutes'] as num?)?.toInt(),
      waitingCharge: Money.fromJson(json['waitingCharge']),
      disputeStatus: json['disputeStatus']?.toString(),
    );
  }

  /// A ride body as returned by GET /rides/{id} (bare) or by the action
  /// endpoints (`{status: true, object: RideResponse}`). Null when the body
  /// is not a ride.
  static RideSnapshot? fromResponse(dynamic data) {
    if (data is! Map) return null;
    final inner = data['object'];
    if (inner is Map) return RideSnapshot.fromJson(Map<String, dynamic>.from(inner));
    final status = data['status'];
    // A bare RideResponse has a string status; the envelope's status is a boolean.
    if (status is String && (data.containsKey('id') || data.containsKey('rideId'))) {
      return RideSnapshot.fromJson(Map<String, dynamic>.from(data));
    }
    return null;
  }
}
