import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

final secureStorageProvider = Provider<SecureStorageService>((ref) {
  return SecureStorageService();
});

/// Keys used by BankDetailsStore; wiped together with the session on sign-out.
const List<String> bankDetailsStorageKeys = [
  'driverBankAccountHolderName',
  'driverBankAccountNumber',
  'driverBankIfscCode',
  'driverBankName',
];

class SecureStorageService {
  final FlutterSecureStorage _storage = const FlutterSecureStorage();

  static const _tokenKey = 'jwtTokenDriver';
  static const _refreshTokenKey = 'jwtRefreshTokenDriver';
  static const _driverIdKey = 'driverID';
  static const _phoneKey = 'driverPhone';
  static const _timezoneKey = 'driverTimezone';
  static const _pendingOnboardingSubmissionIdKey = 'pendingOnboardingSubmissionId';
  static const _pendingOnboardingTypeKey = 'pendingOnboardingType';

  Future<void> saveToken(String token) async {
    await _storage.write(key: _tokenKey, value: token);
  }

  Future<String?> getToken() async {
    return await _storage.read(key: _tokenKey);
  }

  Future<void> saveRefreshToken(String refreshToken) async {
    await _storage.write(key: _refreshTokenKey, value: refreshToken);
  }

  Future<String?> getRefreshToken() async {
    return await _storage.read(key: _refreshTokenKey);
  }

  Future<void> saveDriverId(String id) async {
    await _storage.write(key: _driverIdKey, value: id);
  }

  Future<String?> getDriverId() async {
    return await _storage.read(key: _driverIdKey);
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

  /// Tracks an onboarding submission created before any account exists (see
  /// RegistrationScreen) -- the only handle the app has to resume the form or poll status
  /// across restarts, since there's no login until an admin approves it.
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

  /// Generic keyed access for small feature-owned values (see BankDetailsStore).
  Future<String?> readValue(String key) => _storage.read(key: key);

  Future<void> writeValue(String key, String value) => _storage.write(key: key, value: value);

  Future<void> deleteValue(String key) => _storage.delete(key: key);

  Future<void> clearAll() async {
    for (final key in bankDetailsStorageKeys) {
      await _storage.delete(key: key);
    }
    await _storage.delete(key: _tokenKey);
    await _storage.delete(key: _refreshTokenKey);
    await _storage.delete(key: _driverIdKey);
    await _storage.delete(key: _phoneKey);
    await _storage.delete(key: _pendingOnboardingTypeKey);
    await _storage.delete(key: _pendingOnboardingSubmissionIdKey);
  }
}
