import 'dart:async';

import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../api/api_endpoints.dart';
import '../config/app_config.dart';
import '../storage/secure_storage.dart';
import '../timezone/session_timezone.dart';
import 'jwt_expiry.dart';

final tokenRefreshServiceProvider = Provider<TokenRefreshService>((ref) {
  final service = TokenRefreshService(ref.watch(secureStorageProvider));
  ref.onDispose(service.dispose);
  return service;
});

/// Sends the refresh token to UAM and returns UAM's `responseObject`
/// (`token`/`accessToken`, `refreshToken`, timezone fields). Throws on any
/// failure; a [DioException] without a response means UAM was unreachable.
typedef RefreshTokenCall = Future<Map<String, dynamic>> Function(String refreshToken);

/// UAM could not refresh right now (no answer, rate limited or a server error).
/// The session is not known to be dead, so callers must not clear it.
class TokenRefreshUnavailable implements Exception {
  const TokenRefreshUnavailable();
}

/// True when UAM's answer means the refresh token itself was refused (400 bad
/// request, 401 REFRESH_TOKEN_INVALID, 403), so the user must sign in again.
/// 429 and 5xx are temporary and never end the session.
bool isRefreshRejection(int? status) => status == 400 || status == 401 || status == 403;

/// Redeems the stored refresh token for a new access token via Rider_UAM's
/// POST /identity/auth/refresh. Shared by every _authenticatedDio instance's
/// 401 handler, the proactive [getValidAccessToken] check and the STOMP client,
/// so concurrent callers trigger at most one refresh call (single flight).
class TokenRefreshService {
  TokenRefreshService(
    this._storage, {
    RefreshTokenCall? refreshCall,
    DateTime Function()? now,
  })  : _refreshCall = refreshCall ?? _uamRefresh,
        _now = now ?? DateTime.now;

  /// Refresh this long before the access token expires.
  static const Duration expiryMargin = Duration(seconds: 60);

  final SecureStorageService _storage;
  final RefreshTokenCall _refreshCall;
  final DateTime Function() _now;
  Future<String?>? _inFlight;

  final StreamController<void> _sessionExpired = StreamController<void>.broadcast();
  final StreamController<String> _tokenRefreshed = StreamController<String>.broadcast();

  /// Fires once the session is known to be dead (the refresh token was refused):
  /// the auth state logs out and the router goes to the login screen.
  Stream<void> get sessionExpired => _sessionExpired.stream;

  /// Fires with the new access token after every successful refresh (e.g. so
  /// the ride socket reconnects carrying it).
  Stream<String> get tokenRefreshed => _tokenRefreshed.stream;

  /// Tells listeners the session is over (the stored session is already cleared).
  void notifySessionExpired() {
    if (!_sessionExpired.isClosed) _sessionExpired.add(null);
  }

  /// A new access token, or null when the refresh token is missing or was
  /// refused. Throws [TokenRefreshUnavailable] when UAM could not be reached.
  Future<String?> refreshAccessToken() {
    return _inFlight ??= _doRefresh().whenComplete(() => _inFlight = null);
  }

  /// The stored access token, refreshed first (through the same single-flight
  /// guard) when it expires within [expiryMargin]. A failed proactive refresh
  /// returns the stored token: the server's 401 then decides.
  Future<String?> getValidAccessToken() async {
    final token = await _storage.getToken();
    if (token == null || token.isEmpty) return null;
    if (!jwtExpiresWithin(token, _now(), expiryMargin)) return token;
    try {
      return await refreshAccessToken() ?? token;
    } on TokenRefreshUnavailable {
      return token;
    }
  }

  Future<String?> _doRefresh() async {
    final refreshToken = await _storage.getRefreshToken();
    if (refreshToken == null || refreshToken.isEmpty) return null;
    try {
      final data = await _refreshCall(refreshToken);
      final newAccessToken = (data['token'] ?? data['accessToken'])?.toString();
      final newRefreshToken = data['refreshToken']?.toString();
      if (newAccessToken == null || newAccessToken.isEmpty) return await _rotatedByOther(refreshToken);
      await _storage.saveToken(newAccessToken);
      if (newRefreshToken != null && newRefreshToken.isNotEmpty) {
        await _storage.saveRefreshToken(newRefreshToken);
      }
      await SessionTimezone.record(data, save: _storage.saveTimezone);
      if (!_tokenRefreshed.isClosed) _tokenRefreshed.add(newAccessToken);
      return newAccessToken;
    } on DioException catch (error) {
      final recovered = await _rotatedByOther(refreshToken);
      if (recovered != null) return recovered;
      // Only UAM refusing the token ends the session. A rate limit (429), a
      // server error (5xx) or no answer at all is temporary: keep the session.
      if (!isRefreshRejection(error.response?.statusCode)) throw const TokenRefreshUnavailable();
      return null;
    } catch (_) {
      return await _rotatedByOther(refreshToken);
    }
  }

  /// Another caller (another isolate, or a refresh that finished just before)
  /// rotated the refresh token while this attempt ran: UAM refuses the old one,
  /// but the stored access token is the fresh one.
  Future<String?> _rotatedByOther(String usedRefreshToken) async {
    final stored = await _storage.getRefreshToken();
    if (stored == null || stored.isEmpty || stored == usedRefreshToken) return null;
    final access = await _storage.getToken();
    return access == null || access.isEmpty ? null : access;
  }

  void dispose() {
    _sessionExpired.close();
    _tokenRefreshed.close();
  }

  static Future<Map<String, dynamic>> _uamRefresh(String refreshToken) async {
    // A bare Dio with no interceptors — this call must never itself be
    // retried through the 401-handling interceptor every other Dio has.
    final dio = Dio(BaseOptions(
      baseUrl: AppConfig.uamBaseUrl,
      connectTimeout: AppConfig.connectTimeout,
      receiveTimeout: AppConfig.receiveTimeout,
      headers: const {'Content-Type': 'application/json'},
    ));
    final response = await dio.post(UamServiceEndpoints.refresh(), data: {
      'requestObject': {'refreshToken': refreshToken},
    });
    final body = response.data;
    final responseObject = body is Map ? body['responseObject'] : null;
    if (responseObject is! Map) return const {};
    return Map<String, dynamic>.from(responseObject);
  }
}
