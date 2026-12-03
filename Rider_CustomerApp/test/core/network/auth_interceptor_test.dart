import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_customerapp/core/network/auth_interceptor.dart';
import 'package:rider_customerapp/core/network/jwt_expiry.dart';
import 'package:rider_customerapp/core/network/token_refresh_service.dart';

import '../../features/wallet_credits/fake_http_adapter.dart';
import 'fake_secure_storage.dart';

final DateTime _now = DateTime.utc(2026, 11, 8, 10);
final String _oldToken = fakeJwt(_now.add(const Duration(minutes: 30)), sub: 'old');
final String _newToken = fakeJwt(_now.add(const Duration(minutes: 60)), sub: 'new');

DioException _uamRefused() => DioException(
      requestOptions: RequestOptions(path: '/refresh'),
      response: Response(requestOptions: RequestOptions(path: '/refresh'), statusCode: 401),
    );

DioException _uamUnreachable() => DioException(
      requestOptions: RequestOptions(path: '/refresh'),
      type: DioExceptionType.connectionError,
    );

/// A Dio wired like the app's (AuthInterceptor), answering from [handler].
class _Harness {
  _Harness({
    required FakeReply Function(RequestOptions o) handler,
    RefreshTokenCall? refreshCall,
    FakeSecureStorage? storage,
  }) : storage = storage ?? FakeSecureStorage(token: _oldToken, refreshToken: 'r1') {
    refresher = TokenRefreshService(
      this.storage,
      now: () => _now,
      refreshCall: refreshCall ??
          (refresh) async {
            refreshCalls++;
            return {'token': _newToken, 'refreshToken': 'r2'};
          },
    );
    refresher.sessionExpired.listen((_) => expiredSignals++);
    adapter = FakeHttpAdapter(handler);
    dio = Dio(BaseOptions(baseUrl: 'https://gateway.test/api'))..httpClientAdapter = adapter;
    dio.interceptors.add(AuthInterceptor(dio: dio, storage: this.storage, refreshService: refresher));
  }

  final FakeSecureStorage storage;
  late final TokenRefreshService refresher;
  late final FakeHttpAdapter adapter;
  late final Dio dio;
  int refreshCalls = 0;
  int expiredSignals = 0;
}

/// 401 for the old token, [retryReply] for the new one.
FakeReply Function(RequestOptions) _expiredThen(FakeReply retryReply) => (o) =>
    o.headers['Authorization'] == 'Bearer $_newToken' ? retryReply : const FakeReply(401, {'error': 'expired'});

void main() {
  group('AuthInterceptor', () {
    test('401 -> one refresh -> retry with the new token succeeds', () async {
      final h = _Harness(handler: _expiredThen(const FakeReply(200, {'ok': true})));
      final response = await h.dio.get('/v1/ride/rides/r1');
      expect(response.data, {'ok': true});
      expect(h.refreshCalls, 1);
      expect(h.adapter.requests.last.headers['Authorization'], 'Bearer $_newToken');
      expect(h.storage.values['token'], _newToken);
      expect(h.storage.values['refresh'], 'r2');
      expect(h.expiredSignals, 0);
    });

    test('a retried request that fails again keeps the session and passes its own error on', () async {
      final h = _Harness(handler: _expiredThen(const FakeReply(500, {'error': 'boom'})));
      await expectLater(
        h.dio.get('/v1/ride/rides/r1'),
        throwsA(isA<DioException>().having((e) => e.response?.statusCode, 'status', 500)),
      );
      expect(h.storage.clears, 0, reason: 'refresh worked: the session must survive a failing retry');
      expect(h.storage.values['token'], _newToken);
      expect(h.expiredSignals, 0);
    });

    test('a retry answered 401 again does not clear the session', () async {
      final h = _Harness(handler: (_) => const FakeReply(401, {'error': 'nope'}));
      await expectLater(h.dio.get('/v1/ride/rides/r1'), throwsA(isA<DioException>()));
      expect(h.refreshCalls, 1);
      expect(h.storage.clears, 0);
      expect(h.expiredSignals, 0);
    });

    test('a refused refresh clears the session and signals session expired', () async {
      final h = _Harness(
        handler: (_) => const FakeReply(401, {}),
        refreshCall: (_) async => throw _uamRefused(),
      );
      await expectLater(
        h.dio.get('/v1/ride/rides/r1'),
        throwsA(isA<DioException>().having((e) => e.response?.statusCode, 'status', 401)),
      );
      expect(h.storage.clears, 1);
      expect(h.storage.values, isEmpty);
      await Future<void>.delayed(Duration.zero);
      expect(h.expiredSignals, 1);
    });

    test('UAM unreachable during refresh keeps the session', () async {
      final h = _Harness(
        handler: (_) => const FakeReply(401, {}),
        refreshCall: (_) async => throw _uamUnreachable(),
      );
      await expectLater(h.dio.get('/v1/ride/rides/r1'), throwsA(isA<DioException>()));
      expect(h.storage.clears, 0);
      expect(h.expiredSignals, 0);
    });

    test('concurrent 401s trigger exactly one refresh', () async {
      late _Harness h;
      h = _Harness(
        handler: _expiredThen(const FakeReply(200, {'ok': true})),
        refreshCall: (_) async {
          h.refreshCalls++;
          await Future<void>.delayed(const Duration(milliseconds: 50));
          return {'token': _newToken, 'refreshToken': 'r2'};
        },
      );
      final results = await Future.wait([
        h.dio.get('/v1/ride/rides/a'),
        h.dio.get('/v1/ride/rides/b'),
        h.dio.get('/v1/wallet/balance'),
      ]);
      expect(results.map((r) => r.statusCode), [200, 200, 200]);
      expect(h.refreshCalls, 1);
    });

    test('refresh token rotated by another caller: the stored access token is used', () async {
      final storage = FakeSecureStorage(token: _oldToken, refreshToken: 'r1');
      final h = _Harness(
        storage: storage,
        handler: _expiredThen(const FakeReply(200, {'ok': true})),
        refreshCall: (_) async {
          // Another isolate/caller rotated the pair while this attempt was in flight.
          storage.values['refresh'] = 'r2';
          storage.values['token'] = _newToken;
          throw _uamRefused();
        },
      );
      final response = await h.dio.get('/v1/ride/rides/r1');
      expect(response.statusCode, 200);
      expect(storage.clears, 0);
      expect(h.expiredSignals, 0);
    });

    test('a 401 on the sign-in surface is not refreshed', () async {
      final h = _Harness(handler: (_) => const FakeReply(401, {}));
      await expectLater(h.dio.post('/v1/uam/identity/auth/verify-otp'), throwsA(isA<DioException>()));
      expect(h.refreshCalls, 0);
    });

    test('a token about to expire is refreshed before the request is sent', () async {
      final soon = fakeJwt(_now.add(const Duration(seconds: 30)));
      final h = _Harness(
        storage: FakeSecureStorage(token: soon, refreshToken: 'r1'),
        handler: (_) => const FakeReply(200, {'ok': true}),
      );
      await h.dio.get('/v1/ride/rides/r1');
      expect(h.refreshCalls, 1);
      expect(h.adapter.requests.single.headers['Authorization'], 'Bearer $_newToken');
    });
  });

  group('TokenRefreshService.getValidAccessToken', () {
    Future<(String?, int)> run(String? token, {RefreshTokenCall? call}) async {
      var calls = 0;
      final service = TokenRefreshService(
        FakeSecureStorage(token: token, refreshToken: 'r1'),
        now: () => _now,
        refreshCall: (r) async {
          calls++;
          if (call != null) return call(r);
          return {'token': _newToken};
        },
      );
      return (await service.getValidAccessToken(), calls);
    }

    test('a token valid for more than 60 s is returned as is', () async {
      final token = fakeJwt(_now.add(const Duration(minutes: 10)));
      expect(await run(token), (token, 0));
    });

    test('a token within 60 s of expiry is refreshed', () async {
      expect(await run(fakeJwt(_now.add(const Duration(seconds: 59)))), (_newToken, 1));
    });

    test('an expired token is refreshed', () async {
      expect(await run(fakeJwt(_now.subtract(const Duration(minutes: 5)))), (_newToken, 1));
    });

    test('a failed proactive refresh falls back to the stored token (the 401 path decides)', () async {
      final token = fakeJwt(_now.add(const Duration(seconds: 10)));
      expect(await run(token, call: (_) async => throw _uamUnreachable()), (token, 1));
      expect(await run(token, call: (_) async => throw _uamRefused()), (token, 1));
    });

    test('a token without a readable exp is not refreshed; no token gives null', () async {
      expect(await run('opaque-token'), ('opaque-token', 0));
      expect(await run(null), (null, 0));
    });

    test('a successful refresh is announced (the socket reconnects on it)', () async {
      final service = TokenRefreshService(
        FakeSecureStorage(token: _oldToken, refreshToken: 'r1'),
        refreshCall: (_) async => {'accessToken': _newToken},
      );
      final announced = <String>[];
      service.tokenRefreshed.listen(announced.add);
      expect(await service.refreshAccessToken(), _newToken);
      await Future<void>.delayed(Duration.zero);
      expect(announced, [_newToken]);
    });

    test('no stored refresh token: refresh returns null without calling UAM', () async {
      var calls = 0;
      final service = TokenRefreshService(FakeSecureStorage(token: _oldToken), refreshCall: (_) async {
        calls++;
        return {};
      });
      expect(await service.refreshAccessToken(), isNull);
      expect(calls, 0);
    });
  });

  group('jwtExpiry', () {
    test('reads exp; rejects non-JWTs', () {
      expect(jwtExpiry(fakeJwt(DateTime.utc(2030, 1, 1))), DateTime.utc(2030, 1, 1));
      expect(jwtExpiry('a.b'), isNull);
      expect(jwtExpiry('a.%%%.c'), isNull);
      expect(jwtExpiry(null), isNull);
    });

    test('jwtExpiresWithin compares against the margin', () {
      final token = fakeJwt(_now.add(const Duration(seconds: 60)));
      expect(jwtExpiresWithin(token, _now, const Duration(seconds: 60)), isTrue);
      expect(jwtExpiresWithin(token, _now, const Duration(seconds: 59)), isFalse);
    });
  });
}
