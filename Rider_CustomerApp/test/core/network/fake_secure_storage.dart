import 'dart:convert';

import 'package:rider_customerapp/core/storage/secure_storage.dart';

/// In-memory secure storage (no platform channel).
class FakeSecureStorage extends SecureStorageService {
  FakeSecureStorage({String? token, String? refreshToken, String? userId}) {
    if (token != null) values['token'] = token;
    if (refreshToken != null) values['refresh'] = refreshToken;
    if (userId != null) values['user'] = userId;
  }

  final Map<String, String> values = {};
  int clears = 0;

  @override
  Future<void> saveToken(String token) async => values['token'] = token;
  @override
  Future<String?> getToken() async => values['token'];
  @override
  Future<void> saveRefreshToken(String refreshToken) async => values['refresh'] = refreshToken;
  @override
  Future<String?> getRefreshToken() async => values['refresh'];
  @override
  Future<void> saveUserId(String userId) async => values['user'] = userId;
  @override
  Future<String?> getUserId() async => values['user'];
  @override
  Future<void> saveTimezone(String zone) async => values['tz'] = zone;
  @override
  Future<String?> getTimezone() async => values['tz'];
  @override
  Future<void> clearAll() async {
    clears++;
    values.clear();
  }
}

/// An unsigned JWT whose `exp` is [expiresAt] (enough for the app's expiry check).
String fakeJwt(DateTime expiresAt, {String sub = 'u1'}) {
  String part(Map<String, Object> map) => base64Url.encode(utf8.encode(jsonEncode(map))).replaceAll('=', '');
  return '${part({'alg': 'none'})}.${part({'sub': sub, 'exp': expiresAt.millisecondsSinceEpoch ~/ 1000})}.sig';
}
