import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/config/app_config.dart';
import '../../../core/network/api_call.dart';
import '../../../core/network/dio_client.dart';
import '../demand_constants.dart';
import '../domain/demand_place.dart';

final demandVoteRepositoryProvider = Provider<DemandVoteRepository>(
  (ref) => DemandVoteRepository(ref.watch(franchiseServiceDioProvider)),
);

/// "Ask for service here" against Rider_FranchiseService, for this app
/// ([AppConfig.applicationCode]). Errors surface as `ApiException`.
class DemandVoteRepository {
  DemandVoteRepository(this._dio);

  final Dio _dio;

  /// The place of a profile city (and state), and whether a franchise
  /// covers it. An empty answer reads as [DemandPlace.none].
  Future<DemandPlace> placeOf(DemandPlaceQuery query) {
    return guardApi(() async {
      final state = query.state?.trim();
      final response = await _dio.get<Object?>(
        DemandVoteApi.placePath,
        queryParameters: {
          DemandVoteApi.applicationCodeParam: AppConfig.applicationCode,
          DemandVoteApi.cityParam: query.city.trim(),
          if (state != null && state.isNotEmpty) DemandVoteApi.stateParam: state,
        },
      );
      final data = response.data;
      final body = data is Map ? data[DemandVoteApi.responseObjectField] : null;
      return body is Map
          ? DemandPlace.fromJson(Map<String, dynamic>.from(body))
          : DemandPlace.none;
    });
  }

  /// Records the member's vote for [locationId] (intent CUSTOMER). 201 (new)
  /// and 200 (already asked) both mean it is on record.
  Future<void> askForService(String locationId) {
    return guardApi(() async {
      await _dio.post<Object?>(
        DemandVoteApi.votesPath,
        data: {
          DemandVoteApi.requestObjectField: {
            DemandVoteApi.applicationCodeField: AppConfig.applicationCode,
            DemandVoteApi.locationIdField: locationId,
            DemandVoteApi.intentField: DemandVoteApi.customerIntent,
          },
        },
      );
    });
  }
}
