import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

final secureStorageProvider = Provider<SecureStorageService>((ref) {
  return SecureStorageService();
});

class SecureStorageService {
  final FlutterSecureStorage _storage = const FlutterSecureStorage();

  static const String _tokenKey = 'jwtToken';
  static const String _refreshTokenKey = 'refreshToken';
  static const String _localeKey = 'preferredLanguage';
  static const String _timezoneKey = 'userTimezone';
  static const String _pendingSubmissionKey = 'pendingOnboardingSubmissionId';

  /// Both halves of a session land together — an access token saved without
  /// its refresh token would silently give up the ability to stay signed in.
  Future<void> saveSession({
    required String token,
    required String? refreshToken,
  }) async {
    await _storage.write(key: _tokenKey, value: token);
    if (refreshToken != null && refreshToken.isNotEmpty) {
      await _storage.write(key: _refreshTokenKey, value: refreshToken);
    } else {
      await _storage.delete(key: _refreshTokenKey);
    }
  }

  Future<String?> getToken() async {
    return await _storage.read(key: _tokenKey);
  }

  Future<String?> getRefreshToken() async {
    return await _storage.read(key: _refreshTokenKey);
  }

  Future<bool> hasToken() async {
    return await getToken() != null;
  }

  /// The applicant's own handle on their registration submission. Until the
  /// submission is approved there is no account and so no login: this id is
  /// the only way to resume or check on it across app restarts.
  Future<void> savePendingSubmissionId(String submissionId) async {
    await _storage.write(key: _pendingSubmissionKey, value: submissionId);
  }

  Future<String?> getPendingSubmissionId() async {
    return await _storage.read(key: _pendingSubmissionKey);
  }

  Future<void> clearPendingSubmission() async {
    await _storage.delete(key: _pendingSubmissionKey);
  }

  /// The user's saved IANA timezone as last returned by UAM, remembered so a restored session
  /// shows it before any network call. Display only.
  Future<void> saveTimezone(String zone) async {
    await _storage.write(key: _timezoneKey, value: zone);
  }

  Future<String?> getTimezone() async {
    return await _storage.read(key: _timezoneKey);
  }

  /// One of EN / HI / TE / TA / KN / ML / OR — mirrors matrimonial-api's
  /// DomainEnums.Language.
  Future<void> saveLocale(String locale) async {
    await _storage.write(key: _localeKey, value: locale);
  }

  Future<String?> getLocale() async {
    return await _storage.read(key: _localeKey);
  }

  /// Signs the user out without forgetting device-level preferences — the
  /// chosen language survives, so the login screen they land on is still in
  /// their own language. `clearAll` wiped it, which made an expired session
  /// silently reset the app to English.
  Future<void> clearSession() async {
    await _storage.delete(key: _tokenKey);
    await _storage.delete(key: _refreshTokenKey);
    await _storage.delete(key: _timezoneKey);
  }
}
