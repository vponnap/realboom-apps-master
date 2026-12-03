import '../../../core/constants/app_constants.dart';
import '../../../core/models/money.dart';

class DriverPaymentTransaction {
  final String id;
  final String gateway;
  final String invoiceNumber;
  final String transactionId;
  final String rrn;
  final Money? transactionAmount;
  final String status;
  final String paymentMode;
  final String? customerName;
  final String? createdAt;
  final String? refundStatus;
  final Money? refundAmount;

  DriverPaymentTransaction({
    required this.id,
    required this.gateway,
    required this.invoiceNumber,
    required this.transactionId,
    required this.rrn,
    this.transactionAmount,
    required this.status,
    required this.paymentMode,
    this.customerName,
    this.createdAt,
    this.refundStatus,
    this.refundAmount,
  });

  factory DriverPaymentTransaction.fromJson(Map<String, dynamic> json) {
    // A legacy number is read in the old separate `transactionCurrency` (the object carries its own code).
    final legacyCode = json['transactionCurrency']?.toString();
    return DriverPaymentTransaction(
      id: json['id']?.toString() ?? '',
      gateway: json['gateway']?.toString() ?? 'RAZORPAY',
      invoiceNumber: json['invoiceNumber']?.toString() ?? '',
      transactionId: json['transactionId']?.toString() ?? '',
      rrn: json['rrn']?.toString() ?? '',
      transactionAmount: Money.fromJson(json['transactionAmount'], defaultCode: legacyCode),
      status: json['status']?.toString() ?? '',
      paymentMode: json['paymentMode']?.toString() ?? '',
      customerName: json['customerName']?.toString(),
      createdAt: json['createdAt']?.toString() ?? json['saleDateTime']?.toString(),
      refundStatus: json['refundStatus']?.toString(),
      refundAmount: Money.fromJson(json['refundAmount'], defaultCode: legacyCode),
    );
  }

  String get normalizedStatus => status.toUpperCase();
  bool get isSuccess => normalizedStatus == 'SUCCESS';
  bool get isFailed => normalizedStatus == 'FAILED';
  bool get isNotFound => normalizedStatus == 'NOT_FOUND';
}

class PaymentSummary {
  final int totalTransactions;
  final int successCount;
  final Money? totalAmount;
  final Money? successAmount;
  final double successRate;

  PaymentSummary({
    required this.totalTransactions,
    required this.successCount,
    this.totalAmount,
    this.successAmount,
    required this.successRate,
  });

  factory PaymentSummary.fromJson(Map<String, dynamic> json) {
    return PaymentSummary(
      totalTransactions: (json['totalTransactions'] as num?)?.toInt() ?? 0,
      successCount: (json['successCount'] as num?)?.toInt() ?? 0,
      totalAmount: Money.fromJson(json['totalAmount']),
      successAmount: Money.fromJson(json['successAmount']),
      successRate: (json['successRate'] as num?)?.toDouble() ?? 0,
    );
  }
}

/// Payment facts of one ride as Rider_RideService's `RideResponse` carries them.
class RidePaymentInfo {
  const RidePaymentInfo({this.status, this.paymentMethod, this.paymentStatus, this.amount});

  factory RidePaymentInfo.fromRideJson(Map<String, dynamic> json) {
    return RidePaymentInfo(
      status: json['status']?.toString(),
      paymentMethod: json['paymentMethod']?.toString(),
      paymentStatus: json['paymentStatus']?.toString(),
      amount: Money.fromJson(json['finalFare']) ?? Money.fromJson(json['estimatedFare']),
    );
  }

  /// Ride status (e.g. PAYMENT_PENDING, CLOSED).
  final String? status;
  final String? paymentMethod;
  final String? paymentStatus;
  final Money? amount;

  bool get isCash => PaymentMethods.isCash(paymentMethod);

  /// A cash or UPI ride: paid to the driver directly, who confirms it.
  bool get isDirectCollection => PaymentMethods.isDirectCollection(paymentMethod);

  /// The payment is settled: paymentStatus says so, or the ride already moved past payment.
  bool get isSettled =>
      PaymentStatuses.isSettled(paymentStatus) ||
      status == RideStatuses.paymentCompleted ||
      status == RideStatuses.closed;
}
