import 'dart:math';

import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/api/api_endpoints.dart';
import '../../../core/constants/app_constants.dart';
import '../../../core/money/money.dart';
import '../../../core/network/dio_client.dart';
import '../domain/payment_models.dart';

final paymentRepositoryProvider = Provider<PaymentRepository>((ref) {
  return PaymentRepository(ref.watch(bookingDioProvider), ref.watch(paymentServiceDioProvider));
});

class PaymentRepository {
  PaymentRepository(this._dio, this._walletDio);

  final Dio _dio;

  /// Rider_PaymentService's real, gateway-verified wallet top-up surface
  /// (createTopupSession/getTopupStatus/getBalance/getUserTransactions) — kept
  /// separate from `_dio` above, which still serves the monolith-only booking-
  /// order methods below (createBookingOrder/verifyBookingPayment), a distinct
  /// feature with no extracted-service equivalent yet.
  final Dio _walletDio;

  /// Lets the backend's @Idempotent aspect dedupe a request that's actually
  /// retried at the transport layer. Not cryptographically unique; avoids a
  /// new `uuid` package dependency for something this low-stakes.
  static Options _idempotentOptions() => Options(headers: {
        kIdempotencyKeyHeader:
            '${DateTime.now().microsecondsSinceEpoch}-${Random().nextInt(4294967296)}',
      });

  /// Starts a real, gateway-verified wallet top-up (POST /wallet/topup on
  /// Rider_PaymentService). Returns the checkout-session details needed to
  /// open the gateway's own checkout — the wallet is credited only once the
  /// gateway confirms (webhook, or the status-poll job for PayU/Toucan/
  /// PineLabs), never from the client's own success callback — see
  /// getTopupStatus.
  Future<WalletTopupSessionResponse> createTopupSession({
    required String customerId,
    required double amount,
  }) async {
    final idempotencyKey =
        '${DateTime.now().microsecondsSinceEpoch}-${Random().nextInt(4294967296)}';
    final response = await _walletDio.post(PaymentServiceEndpoints.walletTopup(), data: {
      'customerId': customerId,
      'amount': Money.of(amount).toJson(),
      'idempotencyKey': idempotencyKey,
    });
    final obj = Map<String, dynamic>.from(
        (response.data as Map)['object'] as Map);
    return WalletTopupSessionResponse.fromJson(obj);
  }

  /// GET /wallet/topup/{topupId} — poll this after the checkout SDK reports
  /// success until status is CAPTURED (or FAILED/EXPIRED); the client-side
  /// SDK callback is never itself proof the gateway actually captured funds.
  Future<WalletTopupSessionResponse> getTopupStatus(String topupId) async {
    final response = await _walletDio.get(PaymentServiceEndpoints.walletTopupStatus(topupId));
    final obj = Map<String, dynamic>.from(
        (response.data as Map)['object'] as Map);
    return WalletTopupSessionResponse.fromJson(obj);
  }

  Future<CreateOrderResponse> createBookingOrder({
    required String userId,
    required double amount,
    required String referenceId,
    required String category,
    String? description,
  }) async {
    final response = await _dio.post('/wallet/create-booking-order', data: {
      'userId': userId,
      'amount': amount,
      'referenceId': referenceId,
      'category': category,
      if (description != null) 'description': description,
    }, options: _idempotentOptions());
    final obj = Map<String, dynamic>.from((response.data as Map)['object'] as Map);
    return CreateOrderResponse.fromJson(obj);
  }

  Future<void> verifyBookingPayment({
    required String userId,
    required String transactionId,
    required String razorpayOrderId,
    required String razorpayPaymentId,
    required String razorpaySignature,
  }) async {
    await _dio.post('/wallet/verify-booking-payment', data: {
      'userId': userId,
      'transactionId': transactionId,
      'razorpayOrderId': razorpayOrderId,
      'razorpayPaymentId': razorpayPaymentId,
      'razorpaySignature': razorpaySignature,
    }, options: _idempotentOptions());
  }

  /// Returns the current wallet balance for [userId].
  Future<Money> getBalance(String userId) async {
    final response = await _walletDio.get(PaymentServiceEndpoints.walletBalance(userId));
    final obj = Map<String, dynamic>.from(
        (response.data as Map)['object'] as Map);
    return Money.fromJsonOrZero(obj['balance']);
  }

  /// Returns the 50 most recent wallet transactions for [userId].
  Future<List<WalletTransaction>> getUserTransactions(String userId, {String category = 'ALL'}) async {
    final response = await _walletDio.get(PaymentServiceEndpoints.walletTransactions(userId), queryParameters: {
      if (category != 'ALL') 'category': category,
    });
    final list = (response.data as Map)['object'] as List? ?? [];
    return list
        .whereType<Map>()
        .map((item) =>
            WalletTransaction.fromJson(Map<String, dynamic>.from(item)))
        .toList();
  }
}
