import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/api/api_endpoints.dart';
import '../../../core/constants/app_constants.dart';
import '../../../core/models/money.dart';
import '../../../core/network/dio_client.dart';
import '../domain/payment_models.dart';

final driverPaymentRepositoryProvider = Provider<DriverPaymentRepository>((ref) {
  return DriverPaymentRepository(
    rideDio: ref.watch(rideServiceDioProvider),
    earningsDio: ref.watch(driverEarningsServiceDioProvider),
  );
});

class DriverPaymentRepository {
  DriverPaymentRepository({required Dio rideDio, required Dio earningsDio})
      : _rideDio = rideDio,
        _earningsDio = earningsDio;

  final Dio _rideDio;
  final Dio _earningsDio;

  /// The driver's payments from Rider_DriverEarningsService (bare JSON list of
  /// {id, rideId, amount, createdAt}). The endpoint is not paged, so any
  /// [page] above 0 yields an empty list; [status] cannot be filtered
  /// server-side and every returned payment is a completed one.
  Future<List<DriverPaymentTransaction>> getTransactions(
    String driverId, {
    int page = 0,
    String? status,
  }) async {
    if (page > 0) return const [];
    final response = await _earningsDio.get(DriverEarningsServiceEndpoints.payments(driverId));
    final data = response.data;
    final body = data is Map && data.containsKey('object') ? data['object'] : data;
    final list = body is List ? body : const [];
    return list
        .whereType<Map>()
        .map((item) => _fromEarningsPayment(Map<String, dynamic>.from(item)))
        .where((tx) => status == null || tx.normalizedStatus == status.toUpperCase())
        .toList();
  }

  /// Reads the ride record (GET /v1/ride/rides/{id}). RideService answers with
  /// a bare `RideResponse`; the older `{object: ...}` envelope is accepted too.
  /// Returns null when the body is not a ride object. Errors propagate.
  Future<RidePaymentInfo?> fetchRidePayment(String rideId) async {
    final response = await _rideDio.get(RideServiceEndpoints.ride(rideId));
    final ride = _rideBody(response.data);
    return ride == null ? null : RidePaymentInfo.fromRideJson(ride);
  }

  /// Checks payment status for a ride from the ride record itself. Returns a
  /// transaction when the ride's payment is settled (or failed), or null while
  /// the payment has not been made yet (or the ride could not be read).
  Future<DriverPaymentTransaction?> checkPaymentByRideId(String rideId) async {
    try {
      final response = await _rideDio.get(RideServiceEndpoints.ride(rideId));
      final ride = _rideBody(response.data);
      if (ride == null) return null;
      final info = RidePaymentInfo.fromRideJson(ride);
      final String status;
      if (info.isSettled) {
        status = 'SUCCESS';
      } else if (PaymentStatuses.isFailed(info.paymentStatus)) {
        status = 'FAILED';
      } else {
        return null;
      }
      return DriverPaymentTransaction(
        id: ride['id']?.toString() ?? rideId,
        gateway: info.paymentMethod ?? '',
        invoiceNumber: '',
        transactionId: '',
        rrn: '',
        transactionAmount: info.amount,
        status: status,
        paymentMode: info.paymentMethod ?? '',
        createdAt: ride['updatedAt']?.toString() ?? ride['createdAt']?.toString(),
      );
    } on DioException {
      return null;
    }
  }

  /// The ride object of a GET /rides/{id} body: bare, or inside `object`.
  Map<String, dynamic>? _rideBody(dynamic data) {
    if (data is! Map) return null;
    final inner = data['object'];
    if (inner is Map) return Map<String, dynamic>.from(inner);
    return data.containsKey('id') || data.containsKey('status') ? Map<String, dynamic>.from(data) : null;
  }

  /// There is no overall payment summary service any more; the summary is
  /// computed from the driver's own payments list.
  Future<PaymentSummary> getDashboardSummary(String driverId) async {
    final payments = await getTransactions(driverId);
    final amounts = payments.map((tx) => tx.transactionAmount).whereType<Money>().toList();
    final total = amounts.isEmpty
        ? null
        : amounts.skip(1).fold<Money>(amounts.first, (sum, amount) => sum + amount);
    return PaymentSummary(
      totalTransactions: payments.length,
      successCount: payments.length,
      totalAmount: total,
      successAmount: total,
      successRate: payments.isEmpty ? 0 : 100,
    );
  }

  DriverPaymentTransaction _fromEarningsPayment(Map<String, dynamic> json) {
    return DriverPaymentTransaction(
      id: json['id']?.toString() ?? '',
      gateway: '',
      invoiceNumber: json['rideId']?.toString() ?? '',
      transactionId: json['id']?.toString() ?? '',
      rrn: '',
      transactionAmount: Money.fromJson(json['amount']),
      status: 'SUCCESS',
      paymentMode: '',
      createdAt: json['createdAt']?.toString(),
    );
  }
}
