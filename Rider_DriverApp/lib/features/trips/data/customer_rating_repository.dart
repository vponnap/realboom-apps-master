import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/api/api_endpoints.dart';
import '../../../core/network/dio_client.dart';

final customerRatingRepositoryProvider = Provider<CustomerRatingRepository>((ref) {
  return CustomerRatingRepository(ref.watch(customerServiceDioProvider));
});

/// How a rating submission ended.
enum CustomerRatingOutcome {
  /// Saved now.
  saved,

  /// This ride's rider was already rated (HTTP 409 "already rated"): nothing more to do.
  alreadyRated,
}

/// A refusal with the server's own sentence (not the ride's driver, ride not finished yet, ...).
class CustomerRatingException implements Exception {
  const CustomerRatingException(this.message);

  final String message;

  @override
  String toString() => message;
}

/// The driver rates the rider: POST `/api/v1/customer/rides/{rideId}/customer-rating` {rating 1..5, comment?}
/// (Rider_CustomerService, privilege RIDER_CUSTOMER_CUSTOMER_RATING_CREATE). The driver comes from the token; the
/// service checks with the ride service that this driver drove the ride and that it is finished, once per ride.
class CustomerRatingRepository {
  CustomerRatingRepository(this._dio);

  static const String alreadyRatedMarker = 'already rated';

  final Dio _dio;

  Future<CustomerRatingOutcome> submit({required String rideId, required int rating, String? comment}) async {
    try {
      await _dio.post<dynamic>(CustomerServiceEndpoints.customerRating(rideId), data: {
        'rating': rating,
        if (comment != null && comment.trim().isNotEmpty) 'comment': comment.trim(),
      });
      return CustomerRatingOutcome.saved;
    } on DioException catch (error) {
      final message = _serverMessage(error.response?.data);
      if (error.response?.statusCode == 409 && (message ?? '').toLowerCase().contains(alreadyRatedMarker)) {
        return CustomerRatingOutcome.alreadyRated;
      }
      if (message != null) throw CustomerRatingException(message);
      rethrow;
    }
  }

  static String? _serverMessage(Object? body) {
    if (body is! Map) return null;
    for (final key in const ['error', 'message', 'errorMsg']) {
      final value = body[key]?.toString().trim();
      if (value != null && value.isNotEmpty) return value;
    }
    return null;
  }
}
