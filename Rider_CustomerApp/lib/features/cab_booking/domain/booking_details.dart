import '../../../core/constants/app_constants.dart';
import '../../../core/money/money.dart';
import 'json_readers.dart';
import 'ride_waiting.dart';

class BookingDetails {
  const BookingDetails({
    required this.rideId,
    required this.status,
    this.userId,
    this.driverId,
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
    this.otpVerified,
    this.createdAt,
    this.completedAt,
    this.driverName,
    this.driverPhone,
    this.driverRating,
    this.scheduledAt,
    this.cityCode,
    this.longPickupFee,
    this.paymentStatus,
    this.paymentMethod,
    this.earlyDropRequestedAt,
    this.earlyDropExpiresAt,
    this.actualDropLat,
    this.actualDropLng,
    this.waiting,
    this.waitingMinutes,
    this.waitingCharge,
    this.dispute,
    this.driverUpiId,
  });

  final String rideId;
  final String status;
  final String? userId;
  final String? driverId;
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
  final bool? otpVerified;
  final DateTime? createdAt;
  final DateTime? completedAt;
  final String? driverName;
  final String? driverPhone;
  final double? driverRating;
  final DateTime? scheduledAt;

  /// Pickup city code (backend data, shown as-is); null on older rides.
  final String? cityCode;

  /// Fee added once to the fare because the assigned driver was far from
  /// the pickup; null or 0 when none applies.
  final Money? longPickupFee;

  /// RideResponse.paymentStatus (e.g. PENDING, COMPLETED, FAILED); backend data, shown only through labels.
  final String? paymentStatus;

  /// RideResponse.paymentMethod as sent (upper case: CASH, UPI, CARD, WALLET, ...); compare case-insensitively.
  final String? paymentMethod;

  /// When the driver asked to end the trip early, and until when the customer may answer (7.3).
  final DateTime? earlyDropRequestedAt;
  final DateTime? earlyDropExpiresAt;

  /// The point where the driver wants to end the trip (early drop).
  final double? actualDropLat;
  final double? actualDropLng;

  /// Driver-at-pickup waiting facts (arrivedAtPickupAt, freeWaitingMinutes, waitingChargePerMin); null before arrival.
  final RideWaiting? waiting;

  /// Charged waiting minutes and amount, fixed when the ride starts (already inside the fare).
  final int? waitingMinutes;
  final Money? waitingCharge;

  /// Early-drop dispute under ops review, or its outcome; null when none.
  final RideDispute? dispute;

  /// The driver's own UPI id, sent only to the ride's customer while a cash or UPI ride awaits payment (to pay the
  /// driver directly); null otherwise.
  final String? driverUpiId;

  bool get hasWaitingCharge => waitingCharge?.isPositive ?? false;

  bool get hasLongPickupFee => longPickupFee?.isPositive ?? false;

  /// The fare has been settled: the ride moved past payment, or its payment status says so.
  bool get isPaid =>
      RideStatuses.paid.contains(status) ||
      paymentStatus?.toUpperCase() == RidePaymentStatuses.completed;

  /// The trip is over (paid or not yet paid).
  bool get isCompleted => RideStatuses.completed.contains(status);

  /// The trip is over and the fare is still due (PAYMENT_PENDING, PAYMENT_FAILED).
  bool get isPaymentDue => RideStatuses.paymentDue.contains(status) && !isPaid;

  bool get isActive =>
      status == RideStatuses.localPending ||
      status == RideStatuses.scheduled ||
      status == RideStatuses.created ||
      status == RideStatuses.searching ||
      status == RideStatuses.driverAssigned ||
      status == RideStatuses.driverAccepted ||
      status == RideStatuses.driverArriving ||
      status == RideStatuses.driverAtPickup ||
      status == RideStatuses.rideStarted ||
      status == RideStatuses.earlyDropRequested;

  /// Parses Rider_RideService's RideResponse shape — {id, status, customerId,
  /// driverId, driverSummary:{name,phoneNumber,vehicleNumber,vehicleModel,
  /// rating}, pickupAddress, dropAddress, estimatedFare, finalFare, otp,
  /// otpVerified, createdAt, scheduledAt, ...}. `driverSummary` is only ever
  /// populated on the single-ride GET /rides/{rideId} read (never on
  /// GET /rides/history's list rows — see RideResponse's own javadoc), so
  /// driverName/driverPhone/vehicleNumber/vehicleModel/driverRating are null
  /// for history-list rows by design, not a parsing gap. `distanceKm`,
  /// `tipAmount`, and `completedAt` have no field on RideResponse at all
  /// (RideService's schema has no home for any of the three yet) and are
  /// always null/0 here — a known, accepted narrower shape than the
  /// monolith's, not a bug.
  factory BookingDetails.fromJson(Map<String, dynamic> json) {
    DateTime? date(String key) {
      final value = json[key]?.toString();
      return value == null || value.isEmpty ? null : DateTime.tryParse(value);
    }

    double? number(String key) => (json[key] as num?)?.toDouble();

    final driverSummary = json['driverSummary'] is Map
        ? Map<String, dynamic>.from(json['driverSummary'] as Map)
        : null;

    return BookingDetails(
      rideId: (json['id'] ?? json['rideId'] ?? '').toString(),
      status: (json['status'] ?? RideStatuses.localPending).toString(),
      userId: (json['customerId'] ?? json['userId'])?.toString(),
      driverId: json['driverId']?.toString(),
      pickupLocation: (json['pickupAddress'] ?? json['pickupLocation'])?.toString(),
      dropLocation: (json['dropAddress'] ?? json['dropLocation'])?.toString(),
      pickupLat: number('pickupLat'),
      pickupLng: number('pickupLng'),
      dropLat: number('dropLat'),
      dropLng: number('dropLng'),
      distanceKm: number('distanceKm'),
      vehicleType: json['vehicleType']?.toString(),
      vehicleNumber: (driverSummary?['vehicleNumber'] ?? json['vehicleNumber'])?.toString(),
      vehicleModel: (driverSummary?['vehicleModel'] ?? json['vehicleModel'])?.toString(),
      fareAmount: readMoney(json['fareAmount']) ?? readMoney(json['estimatedFare']),
      tipAmount: readMoney(json['tipAmount']),
      totalAmount: readMoney(json['totalAmount']) ??
          readMoney(json['finalFare']) ??
          readMoney(json['estimatedFare']),
      otp: json['otp']?.toString(),
      otpVerified: json['otpVerified'] as bool?,
      createdAt: date('createdAt'),
      completedAt: date('completedAt'),
      driverName: (driverSummary?['name'] ?? json['driverName'])?.toString(),
      driverPhone: (driverSummary?['phoneNumber'] ?? json['driverPhone'])?.toString(),
      driverRating: (driverSummary?['rating'] as num?)?.toDouble() ?? number('driverRating'),
      scheduledAt: date('scheduledAt'),
      cityCode: readString(json['cityCode']),
      longPickupFee: readMoney(json['longPickupFee']),
      paymentStatus: readString(json['paymentStatus']),
      paymentMethod: readString(json['paymentMethod']),
      earlyDropRequestedAt: date('earlyDropRequestedAt'),
      earlyDropExpiresAt: date('earlyDropExpiresAt'),
      actualDropLat: readDouble(json['actualDropLat']),
      actualDropLng: readDouble(json['actualDropLng']),
      waiting: RideWaiting.fromMap(json),
      waitingMinutes: readDouble(json['waitingMinutes'])?.round(),
      waitingCharge: readMoney(json['waitingCharge']),
      dispute: RideDispute.fromRide(json),
      driverUpiId: readString(driverSummary?['upiId']),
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
