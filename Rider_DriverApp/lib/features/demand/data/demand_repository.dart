import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/dio_client.dart';
import '../demand_constants.dart';
import '../domain/demand_place.dart';

final demandRepositoryProvider =
    Provider<DemandRepository>((ref) => DemandRepository(ref.watch(franchiseServiceDioProvider)));

/// Asks Rider_FranchiseService which place the driver is in and records
/// "I want to drive here" (intent PROVIDER). 201 (new) and 200 (already asked)
/// both mean the vote is on record.
class DemandRepository {
  DemandRepository(this._dio);

  final Dio _dio;

  Future<DemandPlace> placeAt(double lat, double lng) async {
    final response = await _dio.get<Map<String, dynamic>>(DemandApi.placePath, queryParameters: {
      'applicationCode': DemandApi.rideApplicationCode,
      'lat': lat,
      'lng': lng,
    });
    final body = response.data?['responseObject'];
    return body is Map<String, dynamic> ? DemandPlace.fromJson(body) : const DemandPlace(found: false, covered: false);
  }

  Future<void> askToDrive(String locationId) async {
    await _dio.post(DemandApi.votesPath, data: {
      'requestObject': {
        'applicationCode': DemandApi.rideApplicationCode,
        'locationId': locationId,
        'intent': DemandApi.providerIntent,
      },
    });
  }
}
