import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/api/api_endpoints.dart';
import '../../../core/network/dio_client.dart';

final corporateRepositoryProvider = Provider<CorporateRepository>((ref) {
  return CorporateRepository(ref.watch(customerServiceDioProvider));
});

/// Rider_CustomerService's corporate/CorporateController ports the monolith's
/// /corporate/** endpoints (see its own javadoc) — same nested {account,
/// employee}/{account, employees} response shapes, but with no {status,
/// object} envelope to unwrap.
class CorporateRepository {
  CorporateRepository(this._dio);

  final Dio _dio;

  /// GET /corporate/customer/{customerId}
  /// Returns null when the customer has no corporate enrollment (404).
  Future<Map<String, dynamic>?> getCorporateForCustomer(
    String customerId,
  ) async {
    try {
      final response = await _dio.get(CustomerServiceEndpoints.corporateForCustomer(customerId));
      return Map<String, dynamic>.from(response.data as Map);
    } on DioException catch (e) {
      if (e.response?.statusCode == 404) return null;
      rethrow;
    }
  }

  /// POST /corporate/enroll — link a customer to a corporate account.
  Future<Map<String, dynamic>> enrollEmployee({
    required String customerId,
    required String corporateAccountId,
    required String costCenter,
    required String employeeCode,
  }) async {
    final response = await _dio.post(
      CustomerServiceEndpoints.corporateEnroll(),
      data: {
        'customerId': customerId,
        'corporateAccountId': corporateAccountId,
        'costCenter': costCenter,
        'employeeCode': employeeCode,
      },
    );
    return Map<String, dynamic>.from(response.data as Map);
  }

  /// DELETE /corporate/customer/{customerId}/enroll — remove corporate link.
  Future<void> deactivateEnrollment(String customerId) async {
    await _dio.delete(CustomerServiceEndpoints.corporateDeactivate(customerId));
  }
}
