import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_call.dart';
import '../../../core/network/dio_client.dart';
import '../../../core/network/paged_result.dart';
import '../domain/payment_transaction.dart';

final paymentsRepositoryProvider = Provider<PaymentsRepository>((ref) {
  return PaymentsRepository(ref.watch(dioProvider));
});

/// Read side of the payment lifecycle. Fulfilment (confirm) stays on
/// `MonetizationRepository`, matching how the backend splits these.
class PaymentsRepository {
  PaymentsRepository(this._dio);

  final Dio _dio;

  Future<PagedResult<PaymentTransaction>> getMyPayments({
    int page = 0,
    int size = 20,
  }) {
    return guardApi(() async {
      final response = await _dio.get(
        '/payments/me',
        queryParameters: {'page': page, 'size': size},
      );
      return PagedResult.fromJson(
        response.data as Map<String, dynamic>,
        PaymentTransaction.fromJson,
      );
    });
  }

  /// Re-asks the gateway for the live status server-side, so this is also what
  /// resolves a checkout the customer walked away from.
  Future<PaymentTransaction> getPayment(String transactionId) {
    return guardApi(() async {
      final response = await _dio.get('/payments/$transactionId');
      return PaymentTransaction.fromJson(response.data as Map<String, dynamic>);
    });
  }
}
