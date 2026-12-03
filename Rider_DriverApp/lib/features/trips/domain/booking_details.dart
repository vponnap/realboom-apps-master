import '../../../core/constants/app_constants.dart';
import '../../../core/models/money.dart';
import 'trip_action_constants.dart';
import 'ride_request.dart';

class BookingDetails {
  const BookingDetails({
    required this.rideId,
    required this.status,
    this.userId,
    this.pickupLocation,
    this.dropLocation,
    this.pickupLat,
    this.pickupLng,
    this.dropLat,
    this.dropLng,
    this.distanceKm,
    this.vehicleType,
    this.vehicleNumber,
    this.vehicleModel,
    this.fareAmount,
    this.tipAmount,
    this.totalAmount,
    this.otp,
    this.paymentMethod,
    this.paymentStatus,
    this.createdAt,
  });

  final String rideId;
  final String status;
  final String? userId;
  final String? pickupLocation;
  final String? dropLocation;
  final double? pickupLat;
  final double? pickupLng;
  final double? dropLat;
  final double? dropLng;
  final double? distanceKm;
  final String? vehicleType;
  final String? vehicleNumber;
  final String? vehicleModel;
  final Money? fareAmount;
  final Money? tipAmount;
  final Money? totalAmount;
  final String? otp;
  final String? paymentMethod;
  final String? paymentStatus;

  /// When the ride was booked, as the ride service sends it (ISO text); orders the list newest first.
  final String? createdAt;

  /// A ride the driver is still working on (Rider_RideService status vocabulary).
  bool get isActive => _activeStatuses.contains(status);

  /// A finished cash or UPI ride (paid to the driver directly) whose payment the driver has not confirmed yet (left
  /// with "Back to Home" / "Not yet").
  bool get isCashPaymentPending =>
      status == RideStatuses.paymentPending && PaymentMethods.isDirectCollection(paymentMethod);

  /// The customer is on board (started, or waiting for an early-drop answer).
  bool get isInTrip => TripStatusGroups.inTrip.contains(status);

  /// Where "resume" goes: the live trip once the trip started, else the
  /// accepted-ride screen (arrive, then OTP).
  String get resumeRoute => isInTrip ? '/live-trip' : '/trip-details';

  static const Set<String> _activeStatuses = {
    RideStatuses.driverAssigned,
    RideStatuses.driverAccepted,
    RideStatuses.driverArriving,
    RideStatuses.driverAtPickup,
    RideStatuses.rideStarted,
    RideStatuses.earlyDropRequested,
  };

  RideRequest toRideRequest() => RideRequest(
        rideId: rideId,
        userId: userId,
        vehicleType: vehicleType,
        pickup: pickupLocation,
        drop: dropLocation,
        pickupLat: pickupLat,
        pickupLng: pickupLng,
        dropLat: dropLat,
        dropLng: dropLng,
        distanceKm: distanceKm,
        fareAmount: fareAmount,
        tipAmount: tipAmount,
        amount: totalAmount,
        otp: otp,
        paymentMethod: paymentMethod,
      );

  /// Builds a booking from Rider_RideService's `RideResponse` JSON.
  factory BookingDetails.fromRideJson(Map<String, dynamic> json) {
    double? number(String key) => (json[key] as num?)?.toDouble();
    final fare = Money.fromJson(json['finalFare']) ?? Money.fromJson(json['estimatedFare']);
    return BookingDetails(
      rideId: (json['id'] ?? '').toString(),
      status: (json['status'] ?? 'PENDING').toString(),
      userId: json['customerId']?.toString(),
      pickupLocation: json['pickupAddress']?.toString(),
      dropLocation: json['dropAddress']?.toString(),
      pickupLat: number('pickupLat'),
      pickupLng: number('pickupLng'),
      dropLat: number('dropLat'),
      dropLng: number('dropLng'),
      vehicleType: json['vehicleType']?.toString(),
      fareAmount: fare,
      totalAmount: fare,
      otp: json['otp']?.toString(),
      paymentMethod: json['paymentMethod']?.toString(),
      paymentStatus: json['paymentStatus']?.toString(),
      createdAt: json['createdAt']?.toString(),
    );
  }

  factory BookingDetails.fromJson(Map<String, dynamic> json) {
    double? number(String key) => (json[key] as num?)?.toDouble();
    return BookingDetails(
      rideId: (json['rideId'] ?? '').toString(),
      status: (json['status'] ?? 'PENDING').toString(),
      userId: json['userId']?.toString(),
      pickupLocation: json['pickupLocation']?.toString(),
      dropLocation: json['dropLocation']?.toString(),
      pickupLat: number('pickupLat'),
      pickupLng: number('pickupLng'),
      dropLat: number('dropLat'),
      dropLng: number('dropLng'),
      distanceKm: number('distanceKm'),
      vehicleType: json['vehicleType']?.toString(),
      vehicleNumber: json['vehicleNumber']?.toString(),
      vehicleModel: json['vehicleModel']?.toString(),
      fareAmount: Money.fromJson(json['fareAmount']),
      tipAmount: Money.fromJson(json['tipAmount']),
      totalAmount: Money.fromJson(json['totalAmount']),
      otp: json['otp']?.toString(),
      paymentMethod: json['paymentMethod']?.toString(),
      paymentStatus: json['paymentStatus']?.toString(),
    );
  }
}

class BookingList {
  const BookingList({
    required this.activeBookings,
    required this.tripHistory,
  });

  final List<BookingDetails> activeBookings;
  final List<BookingDetails> tripHistory;

  /// Splits Rider_RideService rides into those still in progress and the rest.
  factory BookingList.fromRides(List<dynamic> rides) {
    final all = rides
        .whereType<Map>()
        .map((item) => BookingDetails.fromRideJson(Map<String, dynamic>.from(item)))
        .toList();
    sortNewestFirst(all);
    return BookingList(
      activeBookings: all.where((b) => b.isActive).toList(),
      tripHistory: all.where((b) => !b.isActive).toList(),
    );
  }

  /// Newest booking first (the server sorts too; this keeps the order if an older server does not). Rides without a
  /// readable createdAt go last, in the order received.
  static void sortNewestFirst(List<BookingDetails> rides) {
    final indexed = rides.asMap().entries.toList();
    indexed.sort((a, b) {
      final ta = DateTime.tryParse(a.value.createdAt ?? '');
      final tb = DateTime.tryParse(b.value.createdAt ?? '');
      if (ta == null && tb == null) return a.key.compareTo(b.key);
      if (ta == null) return 1;
      if (tb == null) return -1;
      final byTime = tb.compareTo(ta);
      return byTime != 0 ? byTime : a.key.compareTo(b.key);
    });
    rides
      ..clear()
      ..addAll(indexed.map((e) => e.value));
  }

  factory BookingList.fromJson(Map<String, dynamic> json) {
    List<BookingDetails> parse(String key) {
      return (json[key] as List? ?? const [])
          .whereType<Map>()
          .map((item) => BookingDetails.fromJson(Map<String, dynamic>.from(item)))
          .toList();
    }

    return BookingList(
      activeBookings: parse('activeBookings'),
      tripHistory: parse('tripHistory'),
    );
  }
}
