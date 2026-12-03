import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_call.dart';
import '../../../core/network/dio_client.dart';
import '../../../core/network/paged_result.dart';
import '../domain/success_story.dart';

final successStoryRepositoryProvider = Provider<SuccessStoryRepository>((ref) {
  return SuccessStoryRepository(ref.watch(dioProvider));
});

class SuccessStoryRepository {
  SuccessStoryRepository(this._dio);

  final Dio _dio;

  /// Rejected (400 INVALID_SUCCESS_STORY) for self-submission or when no
  /// mutual ACCEPTED Interest exists with the named partner — both share
  /// one errorCode with different messages, so surface `message` directly.
  Future<SuccessStory> submit({
    required String partnerProfileId,
    required String title,
    required String story,
  }) {
    return guardApi(() async {
      final response = await _dio.post(
        '/success-stories',
        data: {
          'partnerProfileId': partnerProfileId,
          'title': title,
          'story': story,
        },
      );
      return SuccessStory.fromJson(response.data as Map<String, dynamic>);
    });
  }

  /// Public-to-any-authenticated-user wall — always APPROVED stories only,
  /// regardless of caller.
  Future<PagedResult<SuccessStory>> list({
    required int page,
    required int size,
  }) {
    return guardApi(() async {
      final response = await _dio.get(
        '/success-stories',
        queryParameters: {'page': page, 'size': size},
      );
      return PagedResult.fromJson(
        response.data as Map<String, dynamic>,
        SuccessStory.fromJson,
      );
    });
  }

  /// Every story the caller submitted, any status (pending/approved/rejected)
  /// — unlike [list], which only ever shows APPROVED ones.
  Future<PagedResult<SuccessStory>> mine({int? page, int? size}) {
    return guardApi(() async {
      final response = await _dio.get(
        '/success-stories/mine',
        queryParameters: {'page': page ?? 0, 'size': size ?? 20},
      );
      return PagedResult.fromJson(
        response.data as Map<String, dynamic>,
        SuccessStory.fromJson,
      );
    });
  }
}
