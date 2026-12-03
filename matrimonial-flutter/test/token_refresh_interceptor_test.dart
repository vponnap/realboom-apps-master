import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/network/token_refresh_interceptor.dart';

import 'support/fake_http.dart';

/// An API dio guarded by the interceptor, with a separate UAM dio to refresh
/// against. `apiHandler` answers matrimonial-api calls, `uamHandler` UAM.
({
  Dio api,
  FakeAdapter apiAdapter,
  FakeAdapter uamAdapter,
  FakeSecureStorage storage,
  List<String> events,
})
_setup({
  required (int, Object?) Function(RecordedRequest) apiHandler,
  required (int, Object?) Function(RecordedRequest) uamHandler,
  String? token = 'old-access',
  String? refreshToken = 'old-refresh',
}) {
  final storage = FakeSecureStorage()
    ..token = token
    ..refreshToken = refreshToken;
  final apiAdapter = FakeAdapter(apiHandler);
  final uamAdapter = FakeAdapter(uamHandler);
  final events = <String>[];
  final api = fakeDio(apiAdapter, baseUrl: 'http://api');
  api.interceptors.add(
    TokenRefreshInterceptor(
      refreshDio: fakeDio(apiAdapter, baseUrl: 'http://api'),
      uamDio: fakeDio(uamAdapter, baseUrl: 'http://uam'),
      storage: storage,
      onTokenRefreshed: () async => events.add('refreshed'),
      onSessionExpired: () async => events.add('expired'),
    ),
  );
  return (
    api: api,
    apiAdapter: apiAdapter,
    uamAdapter: uamAdapter,
    storage: storage,
    events: events,
  );
}

(int, Object?) _uamSession(String access, String refresh) => (
  200,
  {
    'success': true,
    'responseObject': {'token': access, 'refreshToken': refresh},
  },
);

void main() {
  test(
    'a 401 refreshes through UAM, stores the rotated pair and retries',
    () async {
      final t = _setup(
        apiHandler: (r) => r.headers['Authorization'] == 'Bearer new-access'
            ? (200, {'ok': true})
            : (401, {'message': 'expired'}),
        uamHandler: (_) => _uamSession('new-access', 'new-refresh'),
      );

      final response = await t.api.get('/api/profiles/me');

      expect(response.statusCode, 200);
      expect(t.storage.token, 'new-access');
      // UAM rotates the refresh token: the new one must replace the old.
      expect(t.storage.refreshToken, 'new-refresh');
      final refresh = t.uamAdapter.requests.single;
      expect(refresh.path, '/identity/auth/refresh');
      expect(refresh.body, {
        'requestObject': {'refreshToken': 'old-refresh'},
      });
      expect(t.events, ['refreshed']);
    },
  );

  test('parallel 401s share one refresh (single flight)', () async {
    final t = _setup(
      apiHandler: (r) => r.headers['Authorization'] == 'Bearer new-access'
          ? (200, {'ok': true})
          : (401, {'message': 'expired'}),
      uamHandler: (_) => _uamSession('new-access', 'new-refresh'),
    );

    await Future.wait([
      t.api.get('/api/a'),
      t.api.get('/api/b'),
      t.api.get('/api/c'),
    ]);

    expect(t.uamAdapter.requests, hasLength(1));
  });

  test('a refused refresh token ends the session', () async {
    final t = _setup(
      apiHandler: (_) => (401, {'message': 'expired'}),
      uamHandler: (_) => (401, {'success': false, 'message': 'revoked'}),
    );

    await expectLater(
      t.api.get('/api/profiles/me'),
      throwsA(isA<DioException>()),
    );

    expect(t.storage.cleared, isTrue);
    expect(t.events, ['expired']);
  });

  test('a UAM outage during refresh keeps the session', () async {
    final t = _setup(
      apiHandler: (_) => (401, {'message': 'expired'}),
      uamHandler: (_) => (503, {'message': 'down'}),
    );

    await expectLater(
      t.api.get('/api/profiles/me'),
      throwsA(isA<DioException>()),
    );

    expect(t.storage.cleared, isFalse);
    expect(t.storage.refreshToken, 'old-refresh');
    expect(t.events, isEmpty);
  });

  test('a 200 refresh with no access token is not a session', () async {
    final t = _setup(
      apiHandler: (_) => (401, {'message': 'expired'}),
      uamHandler: (_) => (200, {'success': true, 'responseObject': {}}),
    );

    await expectLater(
      t.api.get('/api/profiles/me'),
      throwsA(isA<DioException>()),
    );

    expect(t.storage.cleared, isFalse);
  });

  test('with no refresh token the session ends', () async {
    final t = _setup(
      apiHandler: (_) => (401, {'message': 'expired'}),
      uamHandler: (_) => _uamSession('x', 'y'),
      refreshToken: null,
    );

    await expectLater(t.api.get('/api/x'), throwsA(isA<DioException>()));

    expect(t.uamAdapter.requests, isEmpty);
    expect(t.events, ['expired']);
  });
}
