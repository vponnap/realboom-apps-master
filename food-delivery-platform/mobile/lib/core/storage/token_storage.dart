import 'dart:async';

import 'package:flutter_secure_storage/flutter_secure_storage.dart';

class TokenStorage {
  TokenStorage([FlutterSecureStorage? storage])
    : _storage = storage ?? const FlutterSecureStorage();
  final FlutterSecureStorage _storage;
  final StreamController<void> _sessionExpiredController =
      StreamController<void>.broadcast();

  static const _access = 'access_token';
  static const _refresh = 'refresh_token';
  static const _customerId = 'auth_customer_id';
  static const _firstName = 'auth_first_name';
  static const _onboarding = 'onboarding_complete';

  Future<String?> readAccessToken() => _storage.read(key: _access);
  Future<String?> readRefreshToken() => _storage.read(key: _refresh);
  Future<void> save(
    String access,
    String refresh, {
    String? customerId,
    String? firstName,
  }) async {
    await _storage.write(key: _access, value: access);
    await _storage.write(key: _refresh, value: refresh);
    if (customerId != null) {
      await _storage.write(key: _customerId, value: customerId);
    }
    if (firstName != null) {
      await _storage.write(key: _firstName, value: firstName);
    }
  }

  Future<String?> readCustomerId() => _storage.read(key: _customerId);
  Future<String?> readFirstName() => _storage.read(key: _firstName);
  Stream<void> get sessionExpired => _sessionExpiredController.stream;

  Future<void> clear() async {
    await _storage.delete(key: _access);
    await _storage.delete(key: _refresh);
    await _storage.delete(key: _customerId);
    await _storage.delete(key: _firstName);
  }

  Future<void> expireSession() async {
    await clear();
    if (!_sessionExpiredController.isClosed) {
      _sessionExpiredController.add(null);
    }
  }

  Future<bool> onboardingComplete() async =>
      await _storage.read(key: _onboarding) == 'true';
  Future<void> completeOnboarding() =>
      _storage.write(key: _onboarding, value: 'true');

  void dispose() => _sessionExpiredController.close();
}
