import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_call.dart';
import '../../../core/network/dio_client.dart';
import '../domain/account_self.dart';
import '../domain/notification_preference.dart';

final accountRepositoryProvider = Provider<AccountRepository>((ref) {
  return AccountRepository(ref.watch(dioProvider));
});

class AccountRepository {
  AccountRepository(this._dio);

  final Dio _dio;

  Future<AccountSelf> getSelf() {
    return guardApi(() async {
      final response = await _dio.get('/account/me');
      return AccountSelf.fromJson(response.data as Map<String, dynamic>);
    });
  }

  /// Returns the raw export payload — callers decide how to present/save it
  /// (e.g. share as a JSON file) since matrimonial-api has no fixed schema
  /// beyond "everything we hold about this account".
  Future<Map<String, dynamic>> exportData() {
    return guardApi(() async {
      final response = await _dio.get('/account/export');
      return Map<String, dynamic>.from(response.data as Map);
    });
  }

  Future<void> sendPhoneOtp(String phoneNumber) {
    return guardApi(
      () => _dio.post(
        '/account/phone/send-otp',
        data: {'phoneNumber': phoneNumber},
      ),
    );
  }

  Future<void> verifyPhoneOtp(String code) {
    return guardApi(
      () => _dio.post('/account/phone/verify', data: {'code': code}),
    );
  }

  Future<NotificationPreference> getNotificationPreferences() {
    return guardApi(() async {
      final response = await _dio.get('/account/notification-preferences');
      return NotificationPreference.fromJson(
        response.data as Map<String, dynamic>,
      );
    });
  }

  Future<NotificationPreference> updateNotificationPreferences(
    NotificationPreference preference,
  ) {
    return guardApi(() async {
      final response = await _dio.put(
        '/account/notification-preferences',
        data: preference.toJson(),
      );
      return NotificationPreference.fromJson(
        response.data as Map<String, dynamic>,
      );
    });
  }

  /// Drives locale for async content (emails, push) only — the
  /// synchronous Accept-Language header (dio interceptor) is separate.
  Future<void> updateLanguage(String preferredLanguage) {
    return guardApi(
      () => _dio.put(
        '/account/language',
        data: {'preferredLanguage': preferredLanguage},
      ),
    );
  }

  /// Reversible, not a security event — does not revoke the current token.
  /// A subsequent successful login auto-reactivates the account.
  Future<void> deactivate() {
    return guardApi(() => _dio.post('/account/deactivate'));
  }

  /// Invalidates every previously-issued token immediately, including the
  /// one used for this very call — the caller must force a local logout
  /// right after this succeeds.
  Future<void> logoutAllDevices() {
    return guardApi(() => _dio.post('/account/logout-all'));
  }

  /// Permanent: revokes tokens, blocks future logins, anonymizes the
  /// linked profile. Not reversible.
  Future<void> deleteAccount() {
    return guardApi(() => _dio.delete('/account'));
  }
}
