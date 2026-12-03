import '../cab_booking_constants.dart';

/// One entry of Rider_RideService's `GET /api/v1/ride/cancellation-reasons` catalog
/// (`{code, label, appliesTo: RIDER | DRIVER | BOTH}`).
class CancellationReason {
  const CancellationReason({required this.code, required this.label, this.appliesTo});

  factory CancellationReason.fromJson(Map<String, dynamic> json) => CancellationReason(
        code: (json['code'] ?? json['key'] ?? '').toString(),
        label: (json['label'] ?? json['code'] ?? json['key'] ?? '').toString(),
        appliesTo: json['appliesTo']?.toString(),
      );

  final String code;
  final String label;
  final String? appliesTo;

  bool get isOther => code == CancelRideConfig.otherCode;

  /// The value sent as `cancellationReason`: the catalog code, or for "Other" the customer's own words.
  static String reasonValue(CancellationReason reason, String? otherText) {
    if (reason.isOther) return (otherText ?? '').trim();
    return reason.code;
  }
}

/// The reasons a customer may pick: the catalog entries for riders (RIDER or BOTH, or untagged), de-duplicated, with
/// exactly one "Other" last (added when the catalog has none).
List<CancellationReason> customerCancellationReasons(List<CancellationReason> catalog) {
  final seen = <String>{};
  final reasons = <CancellationReason>[];
  for (final reason in catalog) {
    if (reason.code.isEmpty || reason.isOther || !seen.add(reason.code)) continue;
    final audience = reason.appliesTo?.toUpperCase();
    if (audience != null && !CancelRideConfig.customerAudiences.contains(audience)) continue;
    reasons.add(reason);
  }
  reasons.add(const CancellationReason(
    code: CancelRideConfig.otherCode,
    label: CancelRideStrings.otherLabel,
  ));
  return reasons;
}

/// What a customer cancel answered: the fee charged (0 or null when none).
class CancelRideOutcome {
  const CancelRideOutcome({this.fee});

  final double? fee;

  bool get hasFee => (fee ?? 0) > 0;
}
