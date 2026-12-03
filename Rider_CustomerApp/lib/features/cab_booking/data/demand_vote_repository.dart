import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/dio_client.dart';
import '../cab_booking_constants.dart';
import '../domain/service_area.dart';

final demandVoteRepositoryProvider = Provider<DemandVoteRepository>(
    (ref) => DemandVoteRepository(ref.watch(franchiseServiceDioProvider)));

/// Sends "Ask for service here" to Rider_FranchiseService. The organization
/// and the person come from the JWT; 201 (new) and 200 (already asked) both
/// mean the request is on record.
class DemandVoteRepository {
  DemandVoteRepository(this._dio);

  final Dio _dio;

  Future<void> askForService(AreaServiceRequest request) async {
    await _dio.post(DemandVoteApi.votesPath, data: {
      'requestObject': {
        'applicationCode': request.applicationCode,
        'locationId': request.locationId,
        'intent': DemandVoteApi.customerIntent,
      },
    });
  }
}
