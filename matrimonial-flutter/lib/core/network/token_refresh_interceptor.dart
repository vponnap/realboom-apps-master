import 'dart:async';

import 'package:dio/dio.dart';

import '../../features/auth/domain/auth_models.dart';
import '../storage/secure_storage.dart';
import '../timezone/session_timezone.dart';

/// Turns an expired access token into a silent, invisible re-authentication
/// instead of a logout.
///
/// The server rejects a request in two very different situations that both
/// surface as a bare 401: the access token has aged out (or the session hit
/// the UAM access-token lifetime), and the session is genuinely
/// finished (revoked from another device, logout-all-devices, deleted or
/// suspended account, refresh token expired). Only the second one should
/// reach the user. So a 401 here means "try the refresh token once", and only
/// a refusal of the refresh token itself ends the session.
///
/// A failed *refresh* is not the same as a failed *network call*: if the phone
/// is simply offline, the original error is propagated untouched and the
/// stored session is left alone, because throwing the user out for being in a
/// tunnel is exactly the bug this class exists to remove.
class TokenRefreshInterceptor extends Interceptor {
  TokenRefreshInterceptor({
    required Dio refreshDio,
    required Dio uamDio,
    required SecureStorageService storage,
    required Future<void> Function() onTokenRefreshed,
    required Future<void> Function() onSessionExpired,
  }) : this._(refreshDio, uamDio, storage, onTokenRefreshed, onSessionExpired);

  TokenRefreshInterceptor._(
    this._refreshDio,
    this._uamDio,
    this._storage,
    this._onTokenRefreshed,
    this._onSessionExpired,
  );

  /// A dio with no interceptors of its own, used for replaying the original
  /// request so it cannot recurse back into this interceptor.
  final Dio _refreshDio;

  /// Rider_UAM client (no interceptors, carries `X-Application-Code`): the
  /// refresh token is redeemed there, not on matrimonial-api.
  final Dio _uamDio;
  final SecureStorageService _storage;
  final Future<void> Function() _onTokenRefreshed;
  final Future<void> Function() _onSessionExpired;

  /// Set on a replayed request so a second 401 (a token that is fresh and
  /// still refused) can't start another refresh round.
  static const _retriedFlag = 'tokenRefreshRetried';

  /// One refresh at a time. A screen that fires six requests at once must not
  /// fire six refreshes — the server rotates the refresh token on every use,
  /// so the five losers would be redeeming an already-spent token and would
  /// each be told the session is over.
  Future<String?>? _inFlightRefresh;

  @override
  Future<void> onRequest(
    RequestOptions options,
    RequestInterceptorHandler handler,
  ) async {
    final token = await _storage.getToken();
    if (token != null) {
      options.headers['Authorization'] = 'Bearer $token';
    }
    final locale = await _storage.getLocale();
    options.headers['Accept-Language'] = (locale ?? 'EN').toLowerCase();
    return handler.next(options);
  }

  @override
  Future<void> onError(
    DioException err,
    ErrorInterceptorHandler handler,
  ) async {
    if (!_shouldAttemptRefresh(err)) {
      return handler.next(err);
    }

    final String? newToken;
    try {
      newToken = await _refreshOnce();
    } on _SessionExpired {
      await _endSession();
      return handler.next(err);
    } on DioException {
      // The refresh call itself couldn't reach the server. Keep the session:
      // the caller sees the original failure and can retry when back online.
      return handler.next(err);
    }

    if (newToken == null) {
      await _endSession();
      return handler.next(err);
    }

    // A FormData body is a one-shot stream (photo/attachment uploads), so it
    // can't be replayed. The token has still been refreshed, so the user's
    // next attempt works — surface this one as a normal error rather than
    // sending a half-consumed stream.
    if (err.requestOptions.data is FormData) {
      return handler.next(err);
    }

    try {
      final response = await _replay(err.requestOptions, newToken);
      return handler.resolve(response);
    } on DioException catch (retryError) {
      return handler.next(retryError);
    }
  }

  bool _shouldAttemptRefresh(DioException error) {
    if (error.response?.statusCode != 401) return false;
    return error.requestOptions.extra[_retriedFlag] != true;
  }

  /// Returns the new access token, null when there is nothing to refresh with,
  /// or throws [_SessionExpired] when the server rejects the refresh token.
  Future<String?> _refreshOnce() {
    return _inFlightRefresh ??= _performRefresh().whenComplete(() {
      _inFlightRefresh = null;
    });
  }

  Future<String?> _performRefresh() async {
    final refreshToken = await _storage.getRefreshToken();
    if (refreshToken == null || refreshToken.isEmpty) {
      return null;
    }
    try {
      final response = await _uamDio.post(
        '/identity/auth/refresh',
        data: {
          'requestObject': {'refreshToken': refreshToken},
        },
      );
      final body = response.data;
      final payload = body is Map ? body['responseObject'] : null;
      final session = payload is Map
          ? UamSession.tryParse(Map<String, dynamic>.from(payload))
          : null;
      if (session == null) {
        // A 200 with no access token is not a session: treat it as a server
        // problem, not as the user's session ending.
        throw DioException(
          requestOptions: response.requestOptions,
          response: response,
          message: 'Refresh answered without an access token.',
        );
      }
      // UAM rotates the refresh token on every redemption — the new one must
      // replace the stored one, or the next refresh redeems a spent token.
      await _storage.saveSession(
        token: session.accessToken,
        refreshToken: session.refreshToken,
      );
      await SessionTimezone.record(
        <String, dynamic>{'timezone': session.timezone},
        save: _storage.saveTimezone,
      );
      await _onTokenRefreshed();
      return session.accessToken;
    } on DioException catch (e) {
      final status = e.response?.statusCode;
      // Only an outright refusal of the credential ends the session. A 404 or
      // a 500 here means the endpoint is missing or broken (an API server that
      // predates refresh support, a bad deploy) — throwing the user out over
      // that would be blaming them for a server problem, so the session is
      // kept and the original error propagates instead.
      if (status == 401 || status == 403) {
        throw const _SessionExpired();
      }
      rethrow;
    }
  }

  Future<Response<dynamic>> _replay(RequestOptions options, String token) {
    return _refreshDio.fetch(
      options.copyWith(
        headers: {...options.headers, 'Authorization': 'Bearer $token'},
        extra: {...options.extra, _retriedFlag: true},
      ),
    );
  }

  Future<void> _endSession() async {
    await _storage.clearSession();
    await _onSessionExpired();
  }
}

/// The server refused the refresh token — the only case that really logs out.
class _SessionExpired implements Exception {
  const _SessionExpired();
}
