import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/api/api_endpoints.dart';
import '../../../core/network/dio_client.dart';
import 'drive_location_models.dart';
import 'onboarding_constants.dart';

final signupOrganizationRepositoryProvider = Provider<SignupOrganizationRepository>((ref) {
  return SignupOrganizationRepository(dio: ref.watch(uamDioProvider));
});

/// Public (no login) lookup, on Rider_UAM, of the organizations a new driver may join.
class SignupOrganizationRepository {
  SignupOrganizationRepository({required Dio dio}) : _dio = dio;

  final Dio _dio;

  /// Organizations open for self-signup to the driver application, in the server's order. An empty
  /// list is a normal answer (nothing opted in). Throws an [Exception] with a readable message when
  /// the list could not be loaded.
  Future<List<SignupOrganization>> list() async {
    try {
      final response = await _dio.get(
        UamServiceEndpoints.signupOrganizations(),
        queryParameters: {DriveLocationApi.applicationCodeParam: DriveLocationApi.applicationCode},
      );
      final body = response.data;
      final items = body is Map ? body[DriveLocationApi.uamListField] : null;
      if (items is! List) return const [];
      return items
          .whereType<Map>()
          .map((e) => SignupOrganization.fromJson(Map<String, dynamic>.from(e)))
          .where((o) => o.code.isNotEmpty)
          .toList(growable: false);
    } on DioException catch (e) {
      final data = e.response?.data;
      final message = data is Map ? data['message']?.toString() : null;
      throw Exception(message != null && message.trim().isNotEmpty ? message : e.message ?? 'Network error.');
    }
  }
}
