import '../../../core/money/money.dart';

/// Response from POST /wallet/create-booking-order (the monolith-only booking-order flow —
/// distinct from wallet top-up, still on _dio, not the payment-service wallet surface).
class CreateOrderResponse {
  final String transactionId;
  final String razorpayOrderId;
  final int amountInPaise;
  final String currency;
  final String keyId;

  CreateOrderResponse({
    required this.transactionId,
    required this.razorpayOrderId,
    required this.amountInPaise,
    required this.currency,
    required this.keyId,
  });

  factory CreateOrderResponse.fromJson(Map<String, dynamic> json) {
    return CreateOrderResponse(
      transactionId: json['transactionId']?.toString() ?? '',
      razorpayOrderId: json['razorpayOrderId']?.toString() ?? '',
      amountInPaise: (json['amountInPaise'] as num?)?.toInt() ?? 0,
      currency: json['currency']?.toString() ?? 'INR',
      keyId: json['keyId']?.toString() ?? '',
    );
  }
}

/// Response from POST /wallet/topup and GET /wallet/topup/{id} — Rider_PaymentService's real,
/// gateway-verified wallet top-up flow (WalletTopupResponse). status is INITIATED until the
/// gateway confirms (webhook, or the status-poll job for PayU/Toucan/PineLabs) — never assume
/// CAPTURED just because the client-side checkout SDK reported success.
class WalletTopupSessionResponse {
  final String topupId;
  final String status;
  final String gateway;
  final String? providerOrderId;

  /// Populated ONLY for gateway=RAZORPAY — the fields razorpay_flutter's checkout needs.
  final String? razorpayOrderId;
  final int? razorpayAmountInPaise;
  final String? razorpayCurrency;
  final String? razorpayKeyId;

  WalletTopupSessionResponse({
    required this.topupId,
    required this.status,
    required this.gateway,
    this.providerOrderId,
    this.razorpayOrderId,
    this.razorpayAmountInPaise,
    this.razorpayCurrency,
    this.razorpayKeyId,
  });

  factory WalletTopupSessionResponse.fromJson(Map<String, dynamic> json) {
    final razorpayOrder = json['razorpayOrder'];
    final order = razorpayOrder is Map ? razorpayOrder : null;
    return WalletTopupSessionResponse(
      topupId: json['topupId']?.toString() ?? '',
      status: json['status']?.toString() ?? '',
      gateway: json['gateway']?.toString() ?? '',
      providerOrderId: json['providerOrderId']?.toString(),
      razorpayOrderId: order?['orderId']?.toString(),
      razorpayAmountInPaise: (order?['amountInPaise'] as num?)?.toInt(),
      razorpayCurrency: order?['currency']?.toString(),
      razorpayKeyId: order?['keyId']?.toString(),
    );
  }

  bool get isCaptured => status == 'CAPTURED';
  bool get isFailed => status == 'FAILED' || status == 'EXPIRED';
}

/// Single wallet transaction — maps to backend WalletTransactionResponse
class WalletTransaction {
  final String id;

  /// CREDIT or DEBIT
  final String type;

  /// TOPUP | RIDE_PAYMENT | REFUND | PROMO
  final String source;

  final String? referenceId;
  final Money amount;

  /// PENDING | SUCCESS | FAILED
  final String status;

  final String? description;
  final String? createdAt;

  WalletTransaction({
    required this.id,
    required this.type,
    required this.source,
    this.referenceId,
    required this.amount,
    required this.status,
    this.description,
    this.createdAt,
  });

  factory WalletTransaction.fromJson(Map<String, dynamic> json) {
    return WalletTransaction(
      id: json['id']?.toString() ?? '',
      type: json['type']?.toString() ?? '',
      source: json['source']?.toString() ?? '',
      referenceId: json['referenceId']?.toString(),
      amount: Money.fromJsonOrZero(json['amount']),
      status: json['status']?.toString() ?? '',
      description: json['description']?.toString(),
      createdAt: json['createdAt']?.toString(),
    );
  }

  bool get isCredit => type == 'CREDIT';
  bool get isSuccess => status == 'SUCCESS';
  bool get isFailed => status == 'FAILED';
  bool get isPending => status == 'PENDING';
  bool get isTrain => source == 'TRAIN_PAYMENT';
  bool get isCab => source == 'RIDE_PAYMENT';
}
