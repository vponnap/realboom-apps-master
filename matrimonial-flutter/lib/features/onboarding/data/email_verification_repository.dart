import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/config/app_config.dart';
import '../../../core/network/api_call.dart';
import '../../../core/network/api_exception.dart';
import '../../../core/network/dio_client.dart';

final emailVerificationRepositoryProvider =
    Provider<EmailVerificationRepository>((ref) {
      return EmailVerificationRepository(ref.watch(uamDioProvider));
    });

/// Proves an applicant controls the email in their sign-up, before any account
/// exists (Rider_UAM's public self-register calls, the same two the customer web
/// app uses). The code is emailed; checking it returns a one-time token that the
/// submission carries as `emailVerificationToken`.
class EmailVerificationRepository {
  EmailVerificationRepository(this._dio);

  final Dio _dio;

  static const String sendPath = '/identity/auth/self-register/send-otp';
  static const String verifyPath = '/identity/auth/self-register/verify-otp';

  /// Key of the submission answer that carries the token.
  static const String tokenAnswerKey = 'emailVerificationToken';

  /// Failure code of a code that did not check out.
  static const String invalidCodeErrorCode = 'OTP_INVALID';

  /// Emails a one-time code. Returns how many seconds to wait before asking for
  /// another, when the server says so. The server answers the same whether or
  /// not the address already has an account.
  Future<int?> sendCode(String email) {
    return guardApi(() async {
      final response = await _dio.post(
        sendPath,
        data: _body({'email': email.trim()}),
      );
      final payload = _payload(response);
      return (payload?['resendAfterSeconds'] as num?)?.toInt();
    });
  }

  /// Checks [code] and returns the verification token.
  Future<String> verifyCode(String email, String code) {
    return guardApi(() async {
      final response = await _dio.post(
        verifyPath,
        data: _body({'email': email.trim(), 'otp': code.trim()}),
      );
      final token = _payload(response)?['verificationToken']?.toString();
      if (token == null || token.isEmpty) {
        // UAM can answer 200 with `success: false` for a wrong or expired code.
        final data = response.data;
        final message = data is Map ? data['message']?.toString() : null;
        throw ApiException(
          status: 400,
          errorCode: invalidCodeErrorCode,
          message: message == null || message.isEmpty
              ? 'That code is not valid. Check it and try again.'
              : message,
        );
      }
      return token;
    });
  }

  Map<String, dynamic> _body(Map<String, dynamic> fields) => {
    'requestObject': {...fields, 'applicationCode': AppConfig.applicationCode},
  };

  Map<String, dynamic>? _payload(Response<dynamic> response) {
    final data = response.data;
    final payload = data is Map ? data['responseObject'] : null;
    return payload is Map ? Map<String, dynamic>.from(payload) : null;
  }
}
