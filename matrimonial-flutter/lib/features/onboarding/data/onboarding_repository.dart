import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_call.dart';
import '../../../core/network/api_exception.dart';
import '../../../core/network/dio_client.dart';
import '../domain/onboarding_models.dart';
import '../domain/signup_organization.dart';

final onboardingRepositoryProvider = Provider<OnboardingRepository>((ref) {
  return OnboardingRepository(ref.watch(onboardingDioProvider));
});

/// Rider_OnboardingService's public runtime endpoints for an applicant who has
/// no account yet (so no Bearer token): create a submission, save answers,
/// upload the selfie, submit. Responses are wrapped in
/// `{status: bool, data, message, errorCode}`; HTTP errors carry the same
/// `message`/`errorCode` keys [ApiException] already reads.
class OnboardingRepository {
  OnboardingRepository(this._dio);

  final Dio _dio;

  static const String _base = '/$kMatrimonyOnboardingType';

  Map<String, dynamic> _data(Response<dynamic> response) {
    final body = response.data;
    final data = body is Map ? body['data'] : null;
    if (data is! Map || (body as Map)['status'] == false) {
      throw ApiException(
        status: response.statusCode ?? 0,
        errorCode: ApiErrorCodes.unknown,
        message:
            (body is Map ? body['message']?.toString() : null) ??
            'Registration request failed. Please try again.',
      );
    }
    return Map<String, dynamic>.from(data);
  }

  /// Starts a submission. [organizationCode] is the public code picked from
  /// the signup-organizations list (never an internal id); omit it when the
  /// list had no choice to offer.
  Future<OnboardingSubmission> createSubmission({String? organizationCode}) {
    return guardApi(() async {
      final response = await _dio.post(
        '$_base/submissions',
        data: <String, dynamic>{
          if (organizationCode != null && organizationCode.isNotEmpty)
            SignupOrganizationApi.organizationCodeField: organizationCode,
        },
      );
      return OnboardingSubmission.fromJson(_data(response));
    });
  }

  Future<OnboardingSubmission> getSubmission(String id) {
    return guardApi(() async {
      final response = await _dio.get('$_base/submissions/$id');
      return OnboardingSubmission.fromJson(_data(response));
    });
  }

  /// Partial update: the server merges these into the answers already saved.
  Future<OnboardingSubmission> patchAnswers(
    String id,
    Map<String, dynamic> answers,
  ) {
    return guardApi(() async {
      final response = await _dio.patch(
        '$_base/submissions/$id',
        data: {'answers': answers},
      );
      return OnboardingSubmission.fromJson(_data(response));
    });
  }

  /// Uploads the file for one DOCUMENT field. The service stores it in the
  /// document service and records the document id as that field's answer.
  Future<String> uploadDocument({
    required String id,
    required String fieldKey,
    required Uint8List bytes,
    required String fileName,
  }) {
    return guardApi(() async {
      final form = FormData.fromMap({
        'fieldKey': fieldKey,
        'file': MultipartFile.fromBytes(
          bytes,
          filename: fileName,
          contentType: DioMediaType('image', 'jpeg'),
        ),
      });
      final response = await _dio.post(
        '$_base/submissions/$id/documents',
        data: form,
        options: Options(contentType: Headers.multipartFormDataContentType),
      );
      final documentId = _data(response)['documentId']?.toString();
      if (documentId == null || documentId.isEmpty) {
        throw const ApiException(
          status: 0,
          errorCode: ApiErrorCodes.unknown,
          message: 'The photo upload finished but was not confirmed.',
        );
      }
      return documentId;
    });
  }

  Future<OnboardingSubmission> submit(String id) {
    return guardApi(() async {
      final response = await _dio.post('$_base/submissions/$id/submit');
      return OnboardingSubmission.fromJson(_data(response));
    });
  }

  /// The whole registration hand-off: save the answers, upload the live
  /// selfie, then submit. The answers go first and the selfie second because
  /// the upload records the `selfie` answer itself; submit validates the
  /// complete set server-side and — the form being auto-approved — creates the
  /// account and profile. The returned status says what happened.
  Future<OnboardingSubmission> submitApplication({
    required String submissionId,
    required ApplicantAnswers answers,
    required Uint8List selfie,
  }) async {
    await patchAnswers(submissionId, answers.toAnswers());
    await uploadDocument(
      id: submissionId,
      fieldKey: kSelfieFieldKey,
      bytes: selfie,
      fileName: 'live_photo.jpg',
    );
    return submit(submissionId);
  }
}
