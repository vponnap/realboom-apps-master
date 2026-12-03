import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/api/api_endpoints.dart';
import '../../../core/network/dio_client.dart';
import 'onboarding_models.dart';

final onboardingRepositoryProvider = Provider<OnboardingRepository>((ref) {
  return OnboardingRepository(dio: ref.watch(onboardingDioProvider));
});

/// Talks to Rider_OnboardingService's public runtime endpoints (active-schema, submissions,
/// patch, submit). Unlike UAM/CustomerService, this service wraps every response in
/// ResponseObject{status, data, message, errorCode} (status is a boolean, NOT "success").
class OnboardingRepository {
  OnboardingRepository({required Dio dio}) : _dio = dio;

  final Dio _dio;

  dynamic _unwrap(Response<dynamic> response) {
    final body = Map<String, dynamic>.from(response.data as Map);
    if (body['status'] != true) {
      throw Exception(body['message']?.toString() ?? 'Onboarding request failed.');
    }
    return body['data'];
  }

  Never _throwOnboardingError(Object error) {
    if (error is DioException) {
      final responseData = error.response?.data;
      if (responseData is Map) {
        final message = responseData['message'];
        if (message != null && message.toString().trim().isNotEmpty) {
          throw Exception(message.toString());
        }
      }
      throw Exception(error.message ?? 'Unable to reach the onboarding server.');
    }
    throw Exception(error.toString());
  }

  /// Throws if no onboarding type/schema has been published yet for [type] (admin-authored —
  /// see AdminOnboardingSchemaController) — callers should treat that as "onboarding not
  /// configured yet" and let the user proceed, not as a fatal error.
  Future<OnboardingSchema> getActiveSchema(String type) async {
    try {
      final response = await _dio.get(OnboardingServiceEndpoints.activeSchema(type));
      return OnboardingSchema.fromJson(Map<String, dynamic>.from(_unwrap(response) as Map));
    } catch (e) {
      _throwOnboardingError(e);
    }
  }

  /// [userId] is null for a brand-new applicant with no Rider_UAM account yet -- the normal case
  /// now that registration itself runs through this onboarding flow; see RegisterScreen.
  Future<OnboardingSubmission> createSubmission({required String type, String? userId}) async {
    try {
      final response = await _dio.post(
        OnboardingServiceEndpoints.submissions(type),
        data: {'userId': userId},
      );
      return OnboardingSubmission.fromJson(Map<String, dynamic>.from(_unwrap(response) as Map));
    } catch (e) {
      _throwOnboardingError(e);
    }
  }

  /// Lets an applicant with no account (and therefore no login) check their own submission's
  /// status by the id stored locally when it was created.
  Future<OnboardingSubmission> getSubmission({required String type, required String submissionId}) async {
    try {
      final response = await _dio.get(OnboardingServiceEndpoints.submission(type, submissionId));
      return OnboardingSubmission.fromJson(Map<String, dynamic>.from(_unwrap(response) as Map));
    } catch (e) {
      _throwOnboardingError(e);
    }
  }

  Future<OnboardingSubmission> patchAnswers({
    required String type,
    required String submissionId,
    required Map<String, dynamic> answers,
  }) async {
    try {
      final response = await _dio.patch(
        OnboardingServiceEndpoints.submission(type, submissionId),
        data: {'answers': answers},
      );
      return OnboardingSubmission.fromJson(Map<String, dynamic>.from(_unwrap(response) as Map));
    } catch (e) {
      _throwOnboardingError(e);
    }
  }

  /// Uploads the file picked for one DOCUMENT field. The onboarding service forwards it to the
  /// document service (DMS) and saves the returned DMS document id as that field's answer; the id
  /// is returned so the form keeps it in its own answers map (the next PATCH would otherwise
  /// overwrite it).
  Future<String> uploadDocument({
    required String type,
    required String submissionId,
    required String fieldKey,
    required Uint8List bytes,
    required String fileName,
  }) async {
    final ext = fileName.contains('.') ? fileName.split('.').last.toLowerCase() : '';
    final mediaType = switch (ext) {
      'png' => DioMediaType('image', 'png'),
      'webp' => DioMediaType('image', 'webp'),
      'pdf' => DioMediaType('application', 'pdf'),
      _ => DioMediaType('image', 'jpeg'),
    };
    final form = FormData.fromMap({
      'fieldKey': fieldKey,
      'file': MultipartFile.fromBytes(bytes, filename: fileName, contentType: mediaType),
    });
    try {
      final response = await _dio.post(
        OnboardingServiceEndpoints.documents(type, submissionId),
        data: form,
        options: Options(contentType: Headers.multipartFormDataContentType),
      );
      final data = Map<String, dynamic>.from(_unwrap(response) as Map);
      final documentId = data['documentId']?.toString();
      if (documentId == null || documentId.isEmpty) {
        throw Exception('The upload finished but no document id was returned.');
      }
      return documentId;
    } catch (e) {
      _throwOnboardingError(e);
    }
  }

  Future<OnboardingSubmission> submit({required String type, required String submissionId}) async {
    try {
      final response = await _dio.post(OnboardingServiceEndpoints.submit(type, submissionId));
      return OnboardingSubmission.fromJson(Map<String, dynamic>.from(_unwrap(response) as Map));
    } catch (e) {
      _throwOnboardingError(e);
    }
  }
}
