import '../../../core/money/money.dart';
import 'json_readers.dart';

/// Default free waiting time when the backend does not say (Config
/// `ride.waiting.freeMinutes`, docs/RIDE_FLOW_FIXES_2026-11.md section 4).
const int defaultFreeWaitingMinutes = 3;

/// Waiting facts of a ride whose driver is at the pickup: when the driver
/// arrived, how many minutes are free and the rate per started minute after
/// that. From the DRIVER_ARRIVED / DRIVER_AT_PICKUP frame or push, or the ride
/// read (`arrivedAtPickupAt`, `freeWaitingMinutes`, `waitingChargePerMin`).
class RideWaiting {
  const RideWaiting({required this.arrivedAt, this.freeMinutes = defaultFreeWaitingMinutes, this.ratePerMin});

  final DateTime arrivedAt;
  final int freeMinutes;

  /// Null when not known yet (shown without the rate).
  final double? ratePerMin;

  /// Null when [map] has no readable `arrivedAtPickupAt`.
  static RideWaiting? fromMap(Map<String, dynamic> map) {
    final arrived = readString(map['arrivedAtPickupAt']);
    final arrivedAt = arrived == null ? null : DateTime.tryParse(arrived);
    if (arrivedAt == null) return null;
    return RideWaiting(
      arrivedAt: arrivedAt,
      freeMinutes: readDouble(map['freeWaitingMinutes'])?.round() ?? defaultFreeWaitingMinutes,
      ratePerMin: readAmount(map['waitingChargePerMin']),
    );
  }

  RideWaiting withRate(double? rate) =>
      rate == null ? this : RideWaiting(arrivedAt: arrivedAt, freeMinutes: freeMinutes, ratePerMin: rate);

  /// Where the waiting stands at [now] (same rule as the ride service:
  /// `max(0, ceil(elapsed / 60 s) - freeMinutes)` charged minutes).
  WaitingSnapshot at(DateTime now) {
    var elapsed = now.difference(arrivedAt);
    if (elapsed.isNegative) elapsed = Duration.zero;
    final free = Duration(minutes: freeMinutes);
    if (elapsed <= free) {
      return WaitingSnapshot(freeLeft: free - elapsed, chargedMinutes: 0, charge: 0);
    }
    final startedMinutes = (elapsed.inMilliseconds / Duration.millisecondsPerMinute).ceil();
    final minutes = startedMinutes - freeMinutes < 0 ? 0 : startedMinutes - freeMinutes;
    final rate = ratePerMin ?? 0;
    return WaitingSnapshot(
      freeLeft: Duration.zero,
      chargedMinutes: minutes,
      charge: double.parse((minutes * rate).toStringAsFixed(2)),
    );
  }
}

/// The waiting state at one moment.
class WaitingSnapshot {
  const WaitingSnapshot({required this.freeLeft, required this.chargedMinutes, required this.charge});

  /// Free waiting time still left (zero once charging).
  final Duration freeLeft;

  /// Started minutes charged so far.
  final int chargedMinutes;

  /// chargedMinutes x rate (0 when the rate is unknown).
  final double charge;

  bool get inFreeWindow => freeLeft > Duration.zero;
}

/// Dispute statuses of a ride (`dispute_status`): null = none.
class RideDisputeStatuses {
  const RideDisputeStatuses._();

  static const String open = 'OPEN';
  static const String resolvedAccepted = 'RESOLVED_ACCEPTED';
  static const String resolvedAdjusted = 'RESOLVED_ADJUSTED';
  static const String resolvedRefunded = 'RESOLVED_REFUNDED';

  /// The RIDE_DISPUTE_RESOLVED push carries the ops `resolution` (ACCEPT|ADJUST|REFUND); mapped to the stored status.
  static const Map<String, String> byResolution = {
    'ACCEPT': resolvedAccepted,
    'ADJUST': resolvedAdjusted,
    'REFUND': resolvedRefunded,
  };
}

/// An early-drop dispute on the ride (ops review).
class RideDispute {
  const RideDispute({required this.status, this.reason, this.finalFare});

  /// [RideDisputeStatuses] code as sent (backend data, shown through labels).
  final String status;
  final String? reason;
  final Money? finalFare;

  bool get isOpen => status == RideDisputeStatuses.open;
  bool get isResolved => status.startsWith('RESOLVED');

  /// From a ride read (`disputeStatus`, `disputeReason`); null when there is none.
  static RideDispute? fromRide(Map<String, dynamic> json) {
    final status = readString(json['disputeStatus']);
    if (status == null) return null;
    return RideDispute(status: status.toUpperCase(), reason: readString(json['disputeReason']));
  }
}
