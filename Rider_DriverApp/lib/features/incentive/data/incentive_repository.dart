import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/api/api_endpoints.dart';
import '../../../core/network/dio_client.dart';

final incentiveRepositoryProvider = Provider<IncentiveRepository>((ref) {
  return IncentiveRepository(ref.watch(driverEarningsServiceDioProvider));
});

class IncentiveRepository {
  IncentiveRepository(this._dio);

  final Dio _dio;

  Future<List<Map<String, dynamic>>> getIncentives(String driverId) async {
    final response = await _dio.get(DriverEarningsServiceEndpoints.incentives(driverId));
    return _asList(response);
  }

  Future<List<Map<String, dynamic>>> getWeeklyIncentives(String driverId) async {
    final now = DateTime.now();
    final monday = now.subtract(Duration(days: now.weekday - 1));
    final weekStart =
        '${monday.year}-${monday.month.toString().padLeft(2, '0')}-${monday.day.toString().padLeft(2, '0')}';
    final response = await _dio.get(
      DriverEarningsServiceEndpoints.incentivesWeekly(driverId),
      queryParameters: {'weekStart': weekStart},
    );
    return _asList(response);
  }

  Future<List<Map<String, dynamic>>> calculateIncentives(String driverId) async {
    final response = await _dio.post(DriverEarningsServiceEndpoints.incentivesCalculate(driverId));
    return _asList(response);
  }

  /// The earnings service returns a bare JSON array; tolerate the older `{object: [...]}` envelope.
  List<Map<String, dynamic>> _asList(Response<dynamic> response) {
    final data = response.data;
    final body = data is Map && data.containsKey('object') ? data['object'] : data;
    final list = body is List ? body : const [];
    return list.whereType<Map>().map((e) => Map<String, dynamic>.from(e)).toList();
  }
}
