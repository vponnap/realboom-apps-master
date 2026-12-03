import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../config/app_config.dart';
import '../network/api_call.dart';
import '../network/dio_client.dart';

final deviceTokenRepositoryProvider = Provider<DeviceTokenRepository>((ref) {
  return DeviceTokenRepository(ref.watch(nmsDioProvider));
});

/// Registers this device's push token with Rider_NMS, which owns notification
/// delivery for every Rider application. NMS takes the owning user from the
/// caller's own token, so only device details are sent.
class DeviceTokenRepository {
  DeviceTokenRepository(this._dio);

  final Dio _dio;

  static const String _path = '/devices/fcm-token';

  /// [platform] is "ANDROID" or "IOS" (or "WEB") — upsert semantics server-side,
  /// safe to call again on every app start.
  Future<void> register({required String platform, required String token}) {
    return guardApi(
      () => _dio.post(
        _path,
        data: {
          'token': token,
          'platform': platform.toLowerCase(),
          'app': AppConfig.applicationCode.toLowerCase(),
        },
      ),
    );
  }

  Future<void> unregister(String token) {
    return guardApi(() => _dio.delete(_path, data: {'token': token}));
  }
}
