import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

final secureStorageProvider = Provider<SecureStorageService>((ref) {
  return SecureStorageService();
});

class SecureStorageService {
  final FlutterSecureStorage _storage = const FlutterSecureStorage();

  static const String _tokenKey = 'jwtTokenUser';
  static const String _refreshTokenKey = 'jwtRefreshToken';
  static const String _userIdKey = 'userID';
  static const String _phoneKey = 'userPhone';
  static const String _timezoneKey = 'userTimezone';
  static const String _pendingOnboardingSubmissionIdKey = 'pendingOnboardingSubmissionId';
  static const String _pendingOnboardingTypeKey = 'pendingOnboardingType';

  Future<void> saveToken(String token) async {
    await _storage.write(key: _tokenKey, value: token);
  }

  Future<String?> getToken() async {
    return await _storage.read(key: _tokenKey);
  }

  Future<bool> hasToken() async {
    return await getToken() != null;
  }

  Future<void> saveRefreshToken(String refreshToken) async {
    await _storage.write(key: _refreshTokenKey, value: refreshToken);
  }

  Future<String?> getRefreshToken() async {
    return await _storage.read(key: _refreshTokenKey);
  }

  Future<void> saveUserId(String userId) async {
    await _storage.write(key: _userIdKey, value: userId);
  }

  Future<String?> getUserId() async {
    return await _storage.read(key: _userIdKey);
  }

  /// The user's saved IANA timezone as last returned by UAM, remembered so a restored session
  /// shows it before any network call. Display only.
  Future<void> saveTimezone(String zone) async {
    await _storage.write(key: _timezoneKey, value: zone);
  }

  Future<String?> getTimezone() async {
    return await _storage.read(key: _timezoneKey);
  }

  Future<void> savePhone(String phone) async {
    await _storage.write(key: _phoneKey, value: phone);
  }

  Future<String?> getPhone() async {
    return await _storage.read(key: _phoneKey);
  }

  /// Tracks an onboarding submission created before any account exists (see RegisterScreen) --
  /// the only handle the app has to resume the form or poll status across restarts, since there's
  /// no login until an admin approves it.
  Future<void> savePendingOnboarding(String type, String submissionId) async {
    await _storage.write(key: _pendingOnboardingTypeKey, value: type);
    await _storage.write(key: _pendingOnboardingSubmissionIdKey, value: submissionId);
  }

  Future<String?> getPendingOnboardingType() async {
    return await _storage.read(key: _pendingOnboardingTypeKey);
  }

  Future<String?> getPendingOnboardingSubmissionId() async {
    return await _storage.read(key: _pendingOnboardingSubmissionIdKey);
  }

  Future<void> clearPendingOnboarding() async {
    await _storage.delete(key: _pendingOnboardingTypeKey);
    await _storage.delete(key: _pendingOnboardingSubmissionIdKey);
  }

  Future<void> clearAll() async {
    await _storage.deleteAll();
  }
}
