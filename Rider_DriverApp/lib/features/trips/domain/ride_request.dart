import '../../../core/constants/app_constants.dart';
import '../../../core/models/money.dart';

class RideRequest {
  const RideRequest({
    required this.rideId,
    this.userId,
    this.vehicleType,
    this.pickup,
    this.drop,
    this.pickupLat,
    this.pickupLng,
    this.dropLat,
    this.dropLng,
    this.distanceKm,
    this.fareAmount,
    this.tipAmount,
    this.amount,
    this.otp,
    this.paymentMethod,
    this.waitingCharge,
    this.offerExpiresAt,
    this.offerTtlSeconds,
  });

  final String rideId;
  final String? userId;
  final String? vehicleType;
  final String? pickup;
  final String? drop;
  final double? pickupLat;
  final double? pickupLng;
  final double? dropLat;
  final double? dropLng;
  final double? distanceKm;
  final Money? fareAmount;
  final Money? tipAmount;
  final Money? amount;
  final String? otp;
  final String? paymentMethod;

  /// Charge for waiting at the pickup beyond the free minutes (F2); null or 0 when none.
  final Money? waitingCharge;

  /// When the driver's offer of this ride closes (UTC), from the offer's `expiresAt`; null when not an offer or unknown.
  final DateTime? offerExpiresAt;

  /// The offer's time-to-live in seconds as the server sent it (`offerTtlSeconds`); null when unknown.
  final int? offerTtlSeconds;

  /// True for a cash ride, whatever casing the backend used ("Cash", "CASH").
  bool get isCash => PaymentMethods.isCash(paymentMethod);

  /// A copy with the given fields replaced; a null argument keeps the current value.
  RideRequest copyWith({
    String? userId,
    String? vehicleType,
    String? pickup,
    String? drop,
    double? pickupLat,
    double? pickupLng,
    double? dropLat,
    double? dropLng,
    double? distanceKm,
    Money? fareAmount,
    Money? tipAmount,
    Money? amount,
    String? otp,
    String? paymentMethod,
    Money? waitingCharge,
    DateTime? offerExpiresAt,
    int? offerTtlSeconds,
  }) {
    return RideRequest(
      rideId: rideId,
      userId: userId ?? this.userId,
      vehicleType: vehicleType ?? this.vehicleType,
      pickup: pickup ?? this.pickup,
      drop: drop ?? this.drop,
      pickupLat: pickupLat ?? this.pickupLat,
      pickupLng: pickupLng ?? this.pickupLng,
      dropLat: dropLat ?? this.dropLat,
      dropLng: dropLng ?? this.dropLng,
      distanceKm: distanceKm ?? this.distanceKm,
      fareAmount: fareAmount ?? this.fareAmount,
      tipAmount: tipAmount ?? this.tipAmount,
      amount: amount ?? this.amount,
      otp: otp ?? this.otp,
      paymentMethod: paymentMethod ?? this.paymentMethod,
      waitingCharge: waitingCharge ?? this.waitingCharge,
      offerExpiresAt: offerExpiresAt ?? this.offerExpiresAt,
      offerTtlSeconds: offerTtlSeconds ?? this.offerTtlSeconds,
    );
  }

  factory RideRequest.fromJson(Map<String, dynamic> json) {
    double? number(String key) => (json[key] as num?)?.toDouble();
    Money? money(String key) => Money.fromJson(json[key]);
    return RideRequest(
      rideId: (json['ride_id'] ?? json['rideId'] ?? json['id']).toString(),
      userId: (json['userId'] ?? json['customerId'])?.toString(),
      vehicleType: (json['vehicle'] ?? json['vehicleType'])?.toString(),
      pickup: (json['pickup'] ?? json['pickupAddress'])?.toString(),
      drop: (json['drop'] ?? json['dropAddress'])?.toString(),
      pickupLat: number('pickupLat') ?? number('pickup_lat'),
      pickupLng: number('pickupLng') ?? number('pickup_lng'),
      dropLat: number('dropLat') ?? number('drop_lat'),
      dropLng: number('dropLng') ?? number('drop_lng'),
      distanceKm: number('distanceKm') ?? number('distance_km') ?? number('distance'),
      fareAmount: money('fareAmount') ?? money('estimatedFare'),
      tipAmount: money('tipAmount'),
      amount: money('finalFare') ?? money('estimatedFare') ?? money('amount') ?? money('totalAmount') ?? money('fare'),
      otp: json['otp']?.toString(),
      // The offer carries the payment method (section 7.3); a blank value counts as
      // unknown so the trip summary still re-reads it from the ride.
      paymentMethod: _blankToNull((json['paymentMethod'] ?? json['payment_method'])?.toString()),
      waitingCharge: money('waitingCharge'),
      offerExpiresAt: _instant(json['expiresAt'] ?? json['offerExpiresAt']),
      offerTtlSeconds: number('offerTtlSeconds')?.round(),
    );
  }
}

String? _blankToNull(String? value) => value == null || value.trim().isEmpty ? null : value.trim();

/// An ISO-8601 instant as UTC; null when missing or unreadable.
DateTime? _instant(Object? value) {
  final text = value?.toString().trim();
  if (text == null || text.isEmpty) return null;
  return DateTime.tryParse(text)?.toUtc();
}
