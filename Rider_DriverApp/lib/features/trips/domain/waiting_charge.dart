import '../../../core/models/money.dart';

/// Waiting at the pickup (docs/RIDE_FLOW_FIXES_2026-11.md, F2): free minutes after the driver arrives, then a charge
/// per started minute. The server computes the real charge on start; this only mirrors it for the live display.
class WaitingInfo {
  const WaitingInfo({required this.arrivedAt, required this.freeMinutes, this.ratePerMin});

  /// When the driver marked arrived (UTC).
  final DateTime arrivedAt;
  final int freeMinutes;

  /// Charge per started minute after the free ones; null when the server sent none.
  final Money? ratePerMin;

  /// Free minutes when the server does not say (contract default `ride.waiting.freeMinutes`).
  static const int defaultFreeMinutes = 3;

  /// Reads `arrivedAtPickupAt`, `freeWaitingMinutes`, `waitingChargePerMin` from a ride body, a STOMP frame or push
  /// data (where every value is a string). Null without an arrival time.
  static WaitingInfo? fromMap(Map<dynamic, dynamic> map) {
    final rawAt = map['arrivedAtPickupAt']?.toString();
    final at = rawAt == null ? null : DateTime.tryParse(rawAt);
    if (at == null) return null;
    return WaitingInfo(
      arrivedAt: at.toUtc(),
      freeMinutes: _int(map['freeWaitingMinutes']) ?? defaultFreeMinutes,
      ratePerMin: Money.fromJson(map['waitingChargePerMin']),
    );
  }

  /// Merges a newer partial frame into this one (a frame may carry only the rate).
  WaitingInfo merge(Map<dynamic, dynamic> map) {
    final next = fromMap(map);
    return WaitingInfo(
      arrivedAt: next?.arrivedAt ?? arrivedAt,
      freeMinutes: _int(map['freeWaitingMinutes']) ?? freeMinutes,
      ratePerMin: Money.fromJson(map['waitingChargePerMin']) ?? ratePerMin,
    );
  }

  /// Time left of the free waiting at [now]; zero once it is over.
  Duration freeRemaining(DateTime now) => WaitingChargeMath.freeRemaining(
        arrivedAt: arrivedAt,
        now: now,
        freeMinutes: freeMinutes,
      );

  /// Chargeable minutes at [now].
  int chargeableMinutes(DateTime now) => WaitingChargeMath.chargeableMinutes(
        arrivedAt: arrivedAt,
        now: now,
        freeMinutes: freeMinutes,
      );

  static int? _int(Object? value) => value is num ? value.toInt() : int.tryParse(value?.toString() ?? '');
}

/// The minute math of the waiting charge, the same rule the ride service applies on start:
/// `max(0, ceil(elapsed / 60 s) - freeMinutes)`.
class WaitingChargeMath {
  const WaitingChargeMath._();

  static int chargeableMinutes({required DateTime arrivedAt, required DateTime now, required int freeMinutes}) {
    final elapsedSeconds = now.difference(arrivedAt).inSeconds;
    if (elapsedSeconds <= 0) return 0;
    final startedMinutes = (elapsedSeconds + 59) ~/ 60;
    final chargeable = startedMinutes - freeMinutes;
    return chargeable < 0 ? 0 : chargeable;
  }

  static Duration freeRemaining({required DateTime arrivedAt, required DateTime now, required int freeMinutes}) {
    final left = arrivedAt.add(Duration(minutes: freeMinutes)).difference(now);
    return left.isNegative ? Duration.zero : left;
  }

  /// Charge for [minutes] at [ratePerMin], rounded half-up to 2 decimals.
  static double charge(int minutes, double ratePerMin) => (minutes * ratePerMin * 100).roundToDouble() / 100;
}
