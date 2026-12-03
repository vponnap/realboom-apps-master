import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_call.dart';
import '../../../core/network/dio_client.dart';
import '../domain/my_complaint.dart';

final agentFeedbackRepositoryProvider = Provider<AgentFeedbackRepository>((
  ref,
) {
  return AgentFeedbackRepository(ref.watch(dioProvider));
});

/// Rating the member's own agent and filing complaints about them.
class AgentFeedbackRepository {
  AgentFeedbackRepository(this._dio);

  final Dio _dio;

  /// Rates the member's own agent (the server finds the agent). 400
  /// RATING_NOT_ALLOWED when the member has no agent; 409
  /// RATING_ALREADY_GIVEN when they already rated them.
  Future<void> rate({required int score, String? comment}) {
    return guardApi(() async {
      await _dio.post(
        '/agent-ratings',
        data: {'score': score, 'comment': comment},
      );
    });
  }

  /// Files a complaint; it goes to the member's franchise first and to head
  /// office when the franchise does not act in time.
  Future<MyComplaint> complain({
    required String category,
    required String message,
  }) {
    return guardApi(() async {
      final response = await _dio.post(
        '/complaints',
        data: {'category': category, 'message': message},
      );
      return MyComplaint.fromJson(
        Map<String, dynamic>.from(response.data as Map),
      );
    });
  }

  Future<List<MyComplaint>> mine() {
    return guardApi(() async {
      final response = await _dio.get('/complaints/mine');
      final data = response.data;
      if (data is! List) return const <MyComplaint>[];
      return [
        for (final item in data)
          MyComplaint.fromJson(Map<String, dynamic>.from(item as Map)),
      ];
    });
  }
}
