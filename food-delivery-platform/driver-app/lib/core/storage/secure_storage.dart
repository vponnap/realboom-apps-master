import 'package:flutter_secure_storage/flutter_secure_storage.dart';

class SecureStorage {
  const SecureStorage();
  static const _storage = FlutterSecureStorage();
  static const _access = 'driver_access_token',
      _refresh = 'driver_refresh_token',
      _driverId = 'driver_id';
  Future<String?> accessToken() => _storage.read(key: _access);
  Future<String?> refreshToken() => _storage.read(key: _refresh);
  Future<String?> driverId() => _storage.read(key: _driverId);
  Future<void> save(Map<String, dynamic> data) async {
    await _storage.write(key: _access, value: data['accessToken'] as String);
    await _storage.write(key: _refresh, value: data['refreshToken'] as String);
    await _storage.write(key: _driverId, value: data['driverId'] as String);
  }

  Future<void> clear() => _storage.deleteAll();
}
