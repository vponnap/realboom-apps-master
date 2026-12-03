import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_call.dart';
import '../../../core/network/api_exception.dart';
import '../../../core/network/dio_client.dart';
import '../domain/auth_models.dart';

final authRepositoryProvider = Provider<AuthRepository>((ref) {
  return AuthRepository(ref.watch(uamDioProvider));
});

/// Customer sign-in through Rider_UAM (phone OTP). Every call is an
/// `{requestObject: ...}` envelope; every answer is
/// `{success, message, responseObject, errorCode}`. Errors surface as
/// [ApiException] via [guardApi] like every other repository — UAM's failure
/// envelope carries the same `message`/`errorCode` keys that class reads.
class AuthRepository {
  AuthRepository(this._dio);

  final Dio _dio;

  /// UAM's user type for a matrimony member (the onboarding service creates
  /// the account as a CUSTOMER).
  static const String userType = 'CUSTOMER';

  Map<String, dynamic> _responseObject(Response<dynamic> response) {
    final body = response.data;
    final payload = body is Map ? body['responseObject'] : null;
    return payload is Map ? Map<String, dynamic>.from(payload) : {};
  }

  static String _segment(SignInChannel channel) =>
      channel == SignInChannel.phone ? 'phone' : 'email';

  /// Sends a one-time code to a mobile number (10 digits) or an email address.
  /// Neither needs a password, so accounts created by onboarding can use both.
  Future<OtpSent> sendOtp(SignInChannel channel, String destination) {
    return guardApi(() async {
      final response = await _dio.post(
        '/identity/auth/${_segment(channel)}/send-otp',
        data: {
          'requestObject': {
            _segment(channel): destination,
            'userType': userType,
          },
        },
      );
      return OtpSent.fromJson(_responseObject(response));
    });
  }

  /// Verifies the OTP. An account with MFA enrolled answers a challenge
  /// instead of a session until [totpCode] is supplied on a resubmit of the
  /// same OTP.
  Future<OtpVerifyResult> verifyOtp({
    required SignInChannel channel,
    required String destination,
    required String otp,
    String? totpCode,
  }) {
    return guardApi(() async {
      final response = await _dio.post(
        '/identity/auth/${_segment(channel)}/verify-otp',
        data: {
          'requestObject': {
            _segment(channel): destination,
            'otp': otp,
            'userType': userType,
            if (totpCode != null && totpCode.trim().isNotEmpty)
              'totpCode': totpCode.trim(),
          },
        },
      );
      return _sessionOrChallenge(_responseObject(response));
    });
  }

  /// Google sign-in: posts the **Firebase** ID token (see
  /// `GoogleCredentialService`) as `idToken` to UAM's unified login. As for the
  /// OTP, an account with MFA answers a challenge until [totpCode] is sent with
  /// the same token. UAM answers 403 when the Google account has no PASUPU_KUMKUMA_MATRIMONY_APP
  /// access (the `X-Application-Code` header on [uamDioProvider]).
  Future<OtpVerifyResult> signInWithGoogle({
    required String idToken,
    String? totpCode,
  }) {
    return guardApi(() async {
      final response = await _dio.post(
        '/identity/auth/login',
        data: {
          'requestObject': {
            'idToken': idToken,
            'userType': userType,
            if (totpCode != null && totpCode.trim().isNotEmpty)
              'totpCode': totpCode.trim(),
          },
        },
      );
      return _sessionOrChallenge(_responseObject(response));
    });
  }

  OtpVerifyResult _sessionOrChallenge(Map<String, dynamic> data) {
    if (data['mfaRequired'] == true) {
      return const OtpVerifyResult.mfaChallenge();
    }
    final session = UamSession.tryParse(data);
    if (session == null) {
      throw const ApiException(
        status: 0,
        errorCode: ApiErrorCodes.unknown,
        message: 'Sign-in did not return a session. Please try again.',
      );
    }
    return OtpVerifyResult.signedIn(session);
  }

  /// Revokes this user's refresh tokens server-side. UAM resolves the user
  /// from the Bearer access token (not from a refresh token in the body), so
  /// it is sent explicitly here; with no/expired token UAM treats it as an
  /// already-logged-out no-op.
  Future<void> logout(String accessToken) {
    return guardApi(
      () => _dio.post(
        '/identity/auth/logout',
        options: Options(headers: {'Authorization': 'Bearer $accessToken'}),
      ),
    );
  }
}
