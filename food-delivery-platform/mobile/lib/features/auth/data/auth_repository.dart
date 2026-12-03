import 'package:dio/dio.dart';

import '../../../core/errors/app_exception.dart';
import '../../../core/network/api_client.dart';
import '../../../core/storage/token_storage.dart';
import '../domain/auth_session.dart';

class AuthRepository {
  AuthRepository(this._api, this._tokens);
  final ApiClient _api;
  final TokenStorage _tokens;
  Stream<void> get sessionExpired => _tokens.sessionExpired;

  Future<AuthSession> login(String identifier, String password) async {
    try {
      final response = await _api.dio.post<Map<String, dynamic>>(
        '/api/v1/auth/login',
        data: {'identifier': identifier, 'password': password},
      );
      return _session(response.data!);
    } on DioException catch (error) {
      final body = error.response?.data;
      final message =
          body is Map<String, dynamic>
              ? body['message'] as String? ?? 'Unable to sign in'
              : 'Unable to reach the server';
      throw AppException(message);
    }
  }

  Future<AuthSession> register({
    required String firstName,
    required String lastName,
    required String email,
    required String mobile,
    required String password,
  }) async {
    try {
      final response = await _api.dio.post<Map<String, dynamic>>(
        '/api/v1/auth/register',
        data: {
          'firstName': firstName,
          'lastName': lastName,
          'email': email,
          'mobile': mobile,
          'password': password,
        },
      );
      return _session(response.data!);
    } on DioException catch (error) {
      final body = error.response?.data;
      throw AppException(
        body is Map<String, dynamic>
            ? body['message'] as String? ?? 'Unable to register'
            : 'Unable to reach the server',
      );
    }
  }

  Future<AuthSession> _session(Map<String, dynamic> envelope) async {
    final data = envelope['data'] as Map<String, dynamic>;
    await _tokens.save(
      data['accessToken'] as String,
      data['refreshToken'] as String,
      customerId: data['customerId'] as String,
      firstName: data['firstName'] as String,
    );
    return AuthSession(
      customerId: data['customerId'] as String,
      firstName: data['firstName'] as String,
    );
  }

  Future<void> logout() async {
    final refreshToken = await _tokens.readRefreshToken();
    try {
      if (refreshToken != null) {
        await _api.dio.post(
          '/api/v1/auth/logout',
          data: {'refreshToken': refreshToken},
        );
      }
    } on DioException {
      // Local logout must succeed even when the server is unavailable.
    } finally {
      await _tokens.clear();
    }
  }

  Future<bool> hasSession() async => await _tokens.readAccessToken() != null;

  Future<AuthSession?> restoreSession() async {
    final accessToken = await _tokens.readAccessToken();
    final refreshToken = await _tokens.readRefreshToken();
    if (accessToken == null || refreshToken == null) return null;

    final cachedCustomerId = await _tokens.readCustomerId();
    final cachedFirstName = await _tokens.readFirstName();
    try {
      // This also refreshes an expired access token through ApiClient.
      final response = await _api.dio.get<Map<String, dynamic>>(
        '/api/v1/profile',
      );
      final data = response.data?['data'] as Map<String, dynamic>?;
      if (data == null) throw const FormatException('Invalid profile response');
      final session = AuthSession(
        customerId: data['customerId'] as String,
        firstName: data['firstName'] as String,
      );
      final currentAccessToken = await _tokens.readAccessToken();
      final currentRefreshToken = await _tokens.readRefreshToken();
      if (currentAccessToken != null && currentRefreshToken != null) {
        await _tokens.save(
          currentAccessToken,
          currentRefreshToken,
          customerId: session.customerId,
          firstName: session.firstName,
        );
      }
      return session;
    } on DioException catch (error) {
      if (error.response?.statusCode == 401 ||
          await _tokens.readAccessToken() == null) {
        await _tokens.clear();
        return null;
      }
      // A temporary network outage should not sign out an existing user.
      if (cachedCustomerId != null && cachedFirstName != null) {
        return AuthSession(
          customerId: cachedCustomerId,
          firstName: cachedFirstName,
        );
      }
      rethrow;
    }
  }

  Future<void> requestPasswordOtp(String destination) async {
    await _api.dio.post(
      '/api/v1/auth/forgot-password',
      data: {'destination': destination},
    );
  }

  Future<void> requestAccountVerification(
    String destination,
    String purpose,
  ) async {
    await _api.dio.post(
      '/api/v1/auth/otp/request',
      data: {'destination': destination, 'purpose': purpose},
    );
  }

  Future<void> verifyAccountOtp(
    String destination,
    String purpose,
    String otp,
  ) async {
    await _api.dio.post(
      '/api/v1/auth/otp/verify',
      data: {'destination': destination, 'purpose': purpose, 'otp': otp},
    );
  }

  Future<String> verifyPasswordOtp(String destination, String otp) async {
    final response = await _api.dio.post<Map<String, dynamic>>(
      '/api/v1/auth/otp/verify',
      data: {
        'destination': destination,
        'purpose': 'PASSWORD_RESET',
        'otp': otp,
      },
    );
    return (response.data!['data'] as Map<String, dynamic>)['verificationToken']
        as String;
  }

  Future<void> resetPassword(
    String destination,
    String token,
    String password,
  ) async {
    await _api.dio.post(
      '/api/v1/auth/reset-password',
      data: {
        'destination': destination,
        'verificationToken': token,
        'newPassword': password,
      },
    );
  }
}
