import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/storage/secure_storage.dart';

/// In-memory session storage for tests (no platform channel).
class FakeSecureStorage extends Fake implements SecureStorageService {
  FakeSecureStorage({String? token, String? refreshToken, String? driverId})
      : values = {
          if (token != null) 'token': token,
          if (refreshToken != null) 'refresh': refreshToken,
          if (driverId != null) 'driver': driverId,
        };

  final Map<String, String> values;
  int clearCalls = 0;

  @override
  Future<String?> getToken() async => values['token'];

  @override
  Future<void> saveToken(String token) async => values['token'] = token;

  @override
  Future<String?> getRefreshToken() async => values['refresh'];

  @override
  Future<void> saveRefreshToken(String refreshToken) async => values['refresh'] = refreshToken;

  @override
  Future<String?> getDriverId() async => values['driver'];

  @override
  Future<void> saveTimezone(String zone) async => values['tz'] = zone;

  @override
  Future<void> clearAll() async {
    clearCalls++;
    values.clear();
  }
}
