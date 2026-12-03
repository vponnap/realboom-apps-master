import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_call.dart';
import '../../../core/network/dio_client.dart';
import '../../../core/network/paged_result.dart';
import '../domain/interest.dart';

final interestRepositoryProvider = Provider<InterestRepository>((ref) {
  return InterestRepository(ref.watch(dioProvider));
});

class InterestRepository {
  InterestRepository(this._dio);

  final Dio _dio;

  /// Can come back already ACCEPTED on the very first call (mutual
  /// auto-accept) — see [Interest] doc.
  Future<Interest> sendInterest(String receiverProfileId) {
    return guardApi(() async {
      final response = await _dio.post(
        '/interests',
        data: {'receiverProfileId': receiverProfileId},
      );
      return Interest.fromJson(response.data as Map<String, dynamic>);
    });
  }

  Future<Interest> accept(String interestId) {
    return guardApi(() async {
      final response = await _dio.post('/interests/$interestId/accept');
      return Interest.fromJson(response.data as Map<String, dynamic>);
    });
  }

  Future<Interest> decline(String interestId) {
    return guardApi(() async {
      final response = await _dio.post('/interests/$interestId/decline');
      return Interest.fromJson(response.data as Map<String, dynamic>);
    });
  }

  /// Only the original sender can withdraw a still-pending interest.
  Future<void> withdraw(String interestId) {
    return guardApi(() => _dio.delete('/interests/$interestId'));
  }

  Future<PagedResult<Interest>> received({
    InterestStatus? status,
    int? page,
    int? size,
  }) {
    return guardApi(() async {
      final response = await _dio.get(
        '/interests/received',
        queryParameters: {
          if (status != null) 'status': status.apiValue,
          'page': page ?? 0,
          'size': size ?? 20,
        },
      );
      return PagedResult.fromJson(
        response.data as Map<String, dynamic>,
        Interest.fromJson,
      );
    });
  }

  Future<PagedResult<Interest>> sent({
    InterestStatus? status,
    int? page,
    int? size,
  }) {
    return guardApi(() async {
      final response = await _dio.get(
        '/interests/sent',
        queryParameters: {
          if (status != null) 'status': status.apiValue,
          'page': page ?? 0,
          'size': size ?? 20,
        },
      );
      return PagedResult.fromJson(
        response.data as Map<String, dynamic>,
        Interest.fromJson,
      );
    });
  }

  /// Null (204) means no interest exists yet between the caller and
  /// [profileId] — drives "Send Interest" vs a status chip in the UI.
  /// dio doesn't always give a literal `null` for a 204's empty body (it
  /// can come back as `''`), so check the actual shape rather than just
  /// null — a wrong guess here silently blanks out the interest button.
  Future<Interest?> interestWith(String profileId) {
    return guardApi(() async {
      final response = await _dio.get('/interests/with/$profileId');
      final data = response.data;
      if (data is! Map) return null;
      return Interest.fromJson(Map<String, dynamic>.from(data));
    });
  }
}
