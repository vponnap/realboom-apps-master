import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/config/app_config.dart';
import '../../../core/network/api_call.dart';
import '../../../core/network/dio_client.dart';
import '../domain/signup_organization.dart';

final signupOrganizationRepositoryProvider =
    Provider<SignupOrganizationRepository>((ref) {
      return SignupOrganizationRepository(ref.watch(uamDioProvider));
    });

/// Public (no login) lookup of the organizations an applicant may join.
class SignupOrganizationRepository {
  SignupOrganizationRepository(this._dio);

  final Dio _dio;

  /// Organizations open for self-signup for this app, sorted by the server.
  /// An empty list is a normal answer (nothing opted in).
  Future<List<SignupOrganization>> list() {
    return guardApi(() async {
      final response = await _dio.get(
        SignupOrganizationApi.listPath,
        queryParameters: {
          SignupOrganizationApi.applicationCodeParam: AppConfig.applicationCode,
        },
      );
      final body = response.data;
      final items = body is Map ? body['responseObject'] : null;
      if (items is! List) return const [];
      return items
          .whereType<Map>()
          .map((e) => SignupOrganization.fromJson(Map<String, dynamic>.from(e)))
          .where((o) => o.code.isNotEmpty)
          .toList(growable: false);
    });
  }
}
