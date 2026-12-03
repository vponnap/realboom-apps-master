import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/dio_client.dart';
import '../domain/subscription_models.dart';
import '../subscription_constants.dart';

final subscriptionRepositoryProvider =
    Provider<SubscriptionRepository>((ref) => SubscriptionRepository(ref.watch(franchiseServiceDioProvider)));

/// The driver's own subscription in Rider_FranchiseService. Answers come in the `{success, responseObject}` envelope;
/// requests are wrapped in `{requestObject}`.
class SubscriptionRepository {
  SubscriptionRepository(this._dio);

  final Dio _dio;

  Future<SubscriptionOverview> overview() async {
    final response = await _dio.get<dynamic>(SubscriptionApi.mePath);
    return SubscriptionOverview.fromJson(_body(response));
  }

  Future<List<SubscriptionPlan>> plans() async {
    final response = await _dio.get<dynamic>(SubscriptionApi.plansPath);
    final body = _body(response);
    final list = body is List ? body : const [];
    return list.map(SubscriptionPlan.fromJson).whereType<SubscriptionPlan>().toList();
  }

  Future<SubscriptionOverview> subscribe(String planId) async {
    final response = await _dio.post<dynamic>(SubscriptionApi.mePath, data: {
      'requestObject': {'planId': planId},
    });
    return SubscriptionOverview.fromJson(_body(response));
  }

  Future<SubscriptionOverview> setAutoRenew(bool autoRenew) async {
    final response = await _dio.put<dynamic>(SubscriptionApi.autoRenewPath, data: {
      'requestObject': {'autoRenew': autoRenew},
    });
    return SubscriptionOverview.fromJson(_body(response));
  }

  Future<SubscriptionHistoryPage> history({int page = 0}) async {
    final response = await _dio.get<dynamic>(SubscriptionApi.historyPath,
        queryParameters: {'page': page, 'size': SubscriptionApi.historyPageSize});
    return SubscriptionHistoryPage.fromJson(_body(response));
  }

  static Object? _body(Response<dynamic> response) {
    final data = response.data;
    return data is Map ? data['responseObject'] : null;
  }
}
