import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_call.dart';
import '../../../core/network/dio_client.dart';
import '../domain/agent_request.dart';
import '../domain/engagement_policy.dart';

final engagementRepositoryProvider = Provider<EngagementRepository>((ref) {
  return EngagementRepository(ref.watch(dioProvider));
});

class EngagementRepository {
  EngagementRepository(this._dio);

  final Dio _dio;

  Future<EngagementPolicy> policy() {
    return guardApi(() async {
      final response = await _dio.get('/engagement-policy');
      return EngagementPolicy.fromJson(
        Map<String, dynamic>.from(response.data as Map),
      );
    });
  }

  Future<List<AgentRequest>> list() {
    return guardApi(() async {
      final response = await _dio.get('/agent-requests');
      final data = response.data;
      if (data is! List) return const <AgentRequest>[];
      return [
        for (final item in data)
          AgentRequest.fromJson(Map<String, dynamic>.from(item as Map)),
      ];
    });
  }

  /// Null (204, which dio may surface as an empty string) means no request
  /// exists yet for [profileId].
  Future<AgentRequest?> withProfile(String profileId) {
    return guardApi(() async {
      final response = await _dio.get('/agent-requests/with/$profileId');
      final data = response.data;
      if (data is! Map) return null;
      return AgentRequest.fromJson(Map<String, dynamic>.from(data));
    });
  }
}
