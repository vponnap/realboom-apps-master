import 'package:dio/dio.dart';

import '../constants/api_constants.dart';
import '../storage/token_storage.dart';

class ApiClient {
  ApiClient(this._tokens)
    : dio = Dio(
        BaseOptions(
          baseUrl: ApiConstants.baseUrl,
          connectTimeout: const Duration(seconds: 15),
          receiveTimeout: const Duration(seconds: 20),
          headers: const {'Content-Type': 'application/json'},
        ),
      ) {
    dio.interceptors.add(
      InterceptorsWrapper(
        onRequest: (options, handler) async {
          final token = await _tokens.readAccessToken();
          if (token != null) options.headers['Authorization'] = 'Bearer $token';
          handler.next(options);
        },
        onError: (error, handler) async {
          final request = error.requestOptions;
          if (error.response?.statusCode != 401 ||
              request.path.contains('/api/v1/auth/')) {
            handler.next(error);
            return;
          }
          if (request.extra['retried'] == true) {
            await _tokens.expireSession();
            handler.next(error);
            return;
          }
          final refreshToken = await _tokens.readRefreshToken();
          if (refreshToken == null) {
            await _tokens.expireSession();
            handler.next(error);
            return;
          }
          try {
            final currentToken = await _tokens.readAccessToken();
            // A delayed response may belong to the token already refreshed by
            // another request. Retry with that token without rotating again.
            if (currentToken == null ||
                request.headers['Authorization'] == 'Bearer $currentToken') {
              _refreshing ??= _refresh().whenComplete(() => _refreshing = null);
              await _refreshing;
            }
            final accessToken = await _tokens.readAccessToken();
            if (accessToken == null || accessToken.isEmpty) {
              throw StateError(
                'Refresh response did not contain an access token',
              );
            }
            request.extra['retried'] = true;
            request.headers['Authorization'] = 'Bearer $accessToken';
            handler.resolve(await dio.fetch<dynamic>(request));
          } catch (refreshError) {
            if (_isExpiredRefreshToken(refreshError)) {
              await _tokens.expireSession();
            }
            handler.next(refreshError is DioException ? refreshError : error);
          }
        },
      ),
    );
  }
  final TokenStorage _tokens;
  final Dio dio;
  Future<void>? _refreshing;

  Future<void> _refresh() async {
    final refreshToken = await _tokens.readRefreshToken();
    if (refreshToken == null) throw StateError('Missing refresh token');
    final refreshClient = Dio(
      BaseOptions(
        baseUrl: ApiConstants.baseUrl,
        connectTimeout: const Duration(seconds: 15),
        receiveTimeout: const Duration(seconds: 20),
        headers: const {'Content-Type': 'application/json'},
      ),
    );
    final response = await refreshClient.post<Map<String, dynamic>>(
      '/api/v1/auth/refresh',
      data: {'refreshToken': refreshToken},
    );
    final data = response.data?['data'] as Map<String, dynamic>?;
    if (data == null) throw StateError('Invalid refresh response');
    final accessToken = data['accessToken'] as String?;
    final rotatedRefreshToken = data['refreshToken'] as String?;
    if (accessToken == null ||
        accessToken.isEmpty ||
        rotatedRefreshToken == null ||
        rotatedRefreshToken.isEmpty) {
      throw StateError('Invalid refresh tokens');
    }
    // Do not resurrect a session that was logged out while refreshing.
    if (await _tokens.readRefreshToken() != refreshToken) return;
    await _tokens.save(accessToken, rotatedRefreshToken);
  }

  bool _isExpiredRefreshToken(Object error) {
    if (error is StateError) return true;
    if (error is! DioException) return false;
    if (error.requestOptions.path != '/api/v1/auth/refresh') return false;
    final status = error.response?.statusCode;
    return status == 400 || status == 401 || status == 403;
  }
}
