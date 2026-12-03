import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/api/api_endpoints.dart';
import '../../../core/network/dio_client.dart';

final offersRepositoryProvider = Provider<OffersRepository>((ref) {
  return OffersRepository(ref.watch(customerServiceDioProvider));
});

/// Rider_CustomerService's offer/OfferController ports the monolith's
/// GET /booking/offers?userId= (see its own javadoc) — same per-offer field
/// shape, but a plain List<OfferResponse> body with no {status,object}
/// envelope to unwrap.
class OffersRepository {
  OffersRepository(this._dio);

  final Dio _dio;

  Future<List<Map<String, dynamic>>> getOffers(String userId) async {
    final response = await _dio.get(
      CustomerServiceEndpoints.offers(),
      queryParameters: {'userId': userId},
    );
    final list = response.data as List? ?? const [];
    return list
        .whereType<Map>()
        .map((item) => Map<String, dynamic>.from(item))
        .toList();
  }
}
