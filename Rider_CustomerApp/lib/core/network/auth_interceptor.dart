import 'package:dio/dio.dart';

import '../api/api_endpoints.dart';
import '../storage/secure_storage.dart';
import 'token_refresh_service.dart';

/// Marks a request that is already the retry after a token refresh.
const String tokenRefreshRetryKey = 'isTokenRefreshRetry';

/// Attaches the access token (refreshed first when about to expire) and, on a
/// 401, refreshes once and retries. The session is cleared and the
/// session-expired signal sent **only** when the refresh itself fails (UAM
/// refused the refresh token, or none is stored). A retried request that fails
/// again, or UAM being unreachable, passes the error on and keeps the session.
class AuthInterceptor extends Interceptor {
  AuthInterceptor({
    required Dio dio,
    required SecureStorageService storage,
    required TokenRefreshService refreshService,
  })  : _dio = dio,
        _storage = storage,
        _refreshService = refreshService;

  final Dio _dio;
  final SecureStorageService _storage;
  final TokenRefreshService _refreshService;

  static bool _isAuthPath(RequestOptions options) => options.path.contains(UamServiceEndpoints.authPathPrefix);

  @override
  Future<void> onRequest(RequestOptions options, RequestInterceptorHandler handler) async {
    // Sign-in calls never trigger a proactive refresh (a stale token there is about to be replaced).
    final token = _isAuthPath(options) ? await _storage.getToken() : await _refreshService.getValidAccessToken();
    if (token != null) {
      options.headers['Authorization'] = 'Bearer $token';
    }
    handler.next(options);
  }

  @override
  Future<void> onError(DioException error, ErrorInterceptorHandler handler) async {
    final failedRequest = error.requestOptions;
    if (error.response?.statusCode != 401) return handler.next(error);
    final isRetry = failedRequest.extra[tokenRefreshRetryKey] == true;
    // A 401 from UAM's own identity/auth surface means bad credentials/OTP, not an expired token.
    if (_isAuthPath(failedRequest)) {
      if (!isRetry) await _storage.clearAll();
      return handler.next(error);
    }
    // The retry's own 401 is answered by the outer handler that started the retry; never clear here.
    if (isRetry) return handler.next(error);

    final String? newToken;
    try {
      newToken = await _refreshService.refreshAccessToken();
    } on TokenRefreshUnavailable {
      return handler.next(error);
    }
    if (newToken == null) {
      await _storage.clearAll();
      _refreshService.notifySessionExpired();
      return handler.next(error);
    }
    failedRequest.headers['Authorization'] = 'Bearer $newToken';
    failedRequest.extra[tokenRefreshRetryKey] = true;
    try {
      final retryResponse = await _dio.fetch<dynamic>(failedRequest);
      return handler.resolve(retryResponse);
    } on DioException catch (retryError) {
      return handler.next(retryError);
    } catch (retryError) {
      return handler.next(DioException(requestOptions: failedRequest, error: retryError));
    }
  }
}
