import 'dart:async';

import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart';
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

/// The refresh call failed for a reason that does not prove the session is over (UAM unreachable, timeout, 5xx).
/// Callers keep the session and pass the original failure on.
class TokenRefreshUnavailable implements Exception {
  const TokenRefreshUnavailable(this.cause);

  final Object cause;

  @override
  String toString() => 'TokenRefreshUnavailable($cause)';
}

/// Redeems the stored refresh token for a new access token via Rider_UAM's POST /identity/auth/refresh.
///
/// * One refresh at a time ([refreshAccessToken] is single-flight): every Dio client, the STOMP socket, call
///   signalling and the background-location bridge share this instance, so concurrent 401s trigger one refresh.
/// * Rotation-safe: before giving up it re-reads the stored tokens, because another caller (or the background
///   location isolate, which shares secure storage) may already have rotated them; then the stored access token is
///   used instead of failing.
/// * Answers null only when the session is really over (no refresh token, or UAM rejected it and nobody rotated it).
///   A transient failure throws [TokenRefreshUnavailable] so the session is not wiped by a network blip.
/// * [endSession] wipes the stored session and tells [sessionExpired] listeners (AuthNotifier signs the driver out).
class TokenRefreshService {
  TokenRefreshService(
    this._storage, {
    Dio? refreshDio,
    DateTime Function()? now,
    this.refreshMargin = const Duration(seconds: 60),
  })  : _refreshDio = refreshDio,
        _now = now ?? DateTime.now;

  final SecureStorageService _storage;
  final Dio? _refreshDio;
  final DateTime Function() _now;

  /// An access token expiring within this margin is refreshed before use.
  final Duration refreshMargin;

  Future<String?>? _inFlight;
  bool _ending = false;
  final StreamController<void> _sessionExpired = StreamController<void>.broadcast();
  final StreamController<String> _tokenRefreshed = StreamController<String>.broadcast();

  /// Fires once each time the session ends because it could not be refreshed.
  Stream<void> get sessionExpired => _sessionExpired.stream;

  /// Every new access token this service obtained (or adopted from storage after a rotation elsewhere).
  Stream<String> get tokenRefreshed => _tokenRefreshed.stream;

  /// A new access token for a request that was refused with [failedToken]. Single-flight. Null when the session is
  /// over; throws [TokenRefreshUnavailable] when UAM could not be asked.
  Future<String?> refreshAccessToken({String? failedToken}) {
    return _inFlight ??= _doRefresh(failedToken).whenComplete(() => _inFlight = null);
  }

  /// The stored access token, refreshed first when it expires within [refreshMargin] (JWT `exp`). Null when there is
  /// no session, or it could not be refreshed and has expired. A token that cannot be decoded is returned as stored
  /// (the server decides). When UAM is unreachable the stored token is returned while it has not expired yet.
  Future<String?> getValidAccessToken() async {
    final token = await _storage.getToken();
    if (token == null || token.isEmpty) return null;
    final expiry = JwtExpiry.of(token);
    if (expiry == null || expiry.isAfter(_now().add(refreshMargin))) return token;
    try {
      final fresh = await refreshAccessToken(failedToken: token);
      if (fresh == null) {
        await endSession();
        return null;
      }
      return fresh;
    } on TokenRefreshUnavailable {
      return expiry.isAfter(_now()) ? token : null;
    }
  }

  /// Wipes the stored session and signals [sessionExpired]. Idempotent while one is in progress.
  Future<void> endSession() async {
    if (_ending) return;
    _ending = true;
    try {
      await _storage.clearAll();
      if (!_sessionExpired.isClosed) _sessionExpired.add(null);
    } finally {
      _ending = false;
    }
  }

  Future<String?> _doRefresh(String? failedToken) async {
    // Someone else already replaced the token that was refused: use theirs.
    final stored = await _storage.getToken();
    if (failedToken != null && stored != null && stored.isNotEmpty && stored != failedToken) {
      return stored;
    }
    // Read right before the call: another isolate may have rotated it a moment ago.
    final refreshToken = await _storage.getRefreshToken();
    if (refreshToken == null || refreshToken.isEmpty) return null;
    try {
      final response = await _dio().post(UamServiceEndpoints.refresh(), data: {
        'requestObject': {'refreshToken': refreshToken},
      });
      final fresh = await _saveTokens(response.data);
      if (fresh != null) return fresh;
      return await _adoptRotated(refreshToken);
    } on DioException catch (error) {
      final status = error.response?.statusCode;
      // Only UAM refusing the token (400/401/403) ends the session; a rate
      // limit (429) or a server error (5xx) is temporary.
      final rejected = status == 400 || status == 401 || status == 403;
      final adopted = await _adoptRotated(refreshToken);
      if (adopted != null) return adopted;
      if (rejected) {
        debugPrint('[TokenRefresh] refresh token rejected by UAM (HTTP $status)');
        return null;
      }
      debugPrint('[TokenRefresh] refresh unavailable: ${error.type} ${status ?? ''}');
      throw TokenRefreshUnavailable(error);
    }
  }

  /// When the stored refresh token is no longer the one this call used, another caller rotated it: adopt the stored
  /// access token. Null when nothing changed.
  Future<String?> _adoptRotated(String usedRefreshToken) async {
    final current = await _storage.getRefreshToken();
    if (current == null || current.isEmpty || current == usedRefreshToken) return null;
    final token = await _storage.getToken();
    if (token == null || token.isEmpty) return null;
    if (!_tokenRefreshed.isClosed) _tokenRefreshed.add(token);
    return token;
  }

  Future<String?> _saveTokens(Object? body) async {
    if (body is! Map) return null;
    final responseObject = body['responseObject'];
    if (responseObject is! Map) return null;
    final data = Map<String, dynamic>.from(responseObject);
    final newAccessToken = (data['token'] ?? data['accessToken'])?.toString();
    final newRefreshToken = data['refreshToken']?.toString();
    if (newAccessToken == null || newAccessToken.isEmpty) return null;
    await _storage.saveToken(newAccessToken);
    if (newRefreshToken != null && newRefreshToken.isNotEmpty) {
      await _storage.saveRefreshToken(newRefreshToken);
    }
    await SessionTimezone.record(data, save: _storage.saveTimezone);
    if (!_tokenRefreshed.isClosed) _tokenRefreshed.add(newAccessToken);
    return newAccessToken;
  }

  /// A bare Dio with no interceptors: this call must never itself go through the 401-handling interceptor.
  Dio _dio() =>
      _refreshDio ??
      Dio(BaseOptions(
        baseUrl: AppConfig.uamBaseUrl,
        connectTimeout: AppConfig.connectTimeout,
        receiveTimeout: AppConfig.receiveTimeout,
        headers: const {'Content-Type': 'application/json'},
      ));

  void dispose() {
    _sessionExpired.close();
    _tokenRefreshed.close();
  }
}
