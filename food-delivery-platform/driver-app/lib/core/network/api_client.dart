import 'dart:async';

import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../config/app_config.dart';
import '../storage/secure_storage.dart';

final storageProvider = Provider((_) => const SecureStorage());
final apiClientProvider = Provider(
  (ref) => ApiClient(ref.read(storageProvider)),
);

class ApiClient {
  ApiClient(this.storage)
    : dio = Dio(
        BaseOptions(
          baseUrl: AppConfig.apiBaseUrl,
          connectTimeout: const Duration(seconds: 15),
          receiveTimeout: const Duration(seconds: 20),
          headers: const {'Content-Type': 'application/json'},
        ),
      ) {
    dio.interceptors.add(
      InterceptorsWrapper(
        onRequest: (request, handler) async {
          final token = await storage.accessToken();
          if (token != null) request.headers['Authorization'] = 'Bearer $token';
          handler.next(request);
        },
        onError: (error, handler) async {
          final request = error.requestOptions;
          if (error.response?.statusCode != 401 ||
              request.extra['retried'] == true ||
              request.path.contains('/auth/driver/')) {
            handler.next(error);
            return;
          }
          final refresh = await storage.refreshToken();
          if (refresh == null) {
            await storage.clear();
            sessionExpired.add(null);
            handler.next(error);
            return;
          }
          try {
            _refreshing ??= _refresh(
              refresh,
            ).whenComplete(() => _refreshing = null);
            await _refreshing;
            request.extra['retried'] = true;
            request.headers['Authorization'] =
                'Bearer ${await storage.accessToken()}';
            handler.resolve(await dio.fetch<Map<String, dynamic>>(request));
          } catch (_) {
            await storage.clear();
            sessionExpired.add(null);
            handler.next(error);
          }
        },
      ),
    );
  }
  final SecureStorage storage;
  final Dio dio;
  final sessionExpired = StreamController<void>.broadcast();
  Future<void>? _refreshing;
  Future<void> _refresh(String token) async {
    final response = await Dio(
      BaseOptions(baseUrl: AppConfig.apiBaseUrl),
    ).post<Map<String, dynamic>>(
      '/api/v1/auth/driver/refresh',
      data: {'refreshToken': token},
    );
    await storage.save(response.data!['data'] as Map<String, dynamic>);
  }
}
