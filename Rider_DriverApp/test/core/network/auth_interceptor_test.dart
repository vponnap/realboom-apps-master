import 'dart:async';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/network/dio_client.dart';
import 'package:rider_driverapp/core/network/token_refresh_service.dart';

import '../../support/fake_http.dart';
import '../../support/fake_secure_storage.dart';

/// A Dio with the app's [AuthInterceptor] whose API answers come from [api] and whose UAM refresh answers from [uam].
({Dio dio, TokenRefreshService refresh}) _client(
  FakeSecureStorage storage, {
  required FakeHttpAdapter api,
  required FakeHttpAdapter uam,
}) {
  final refresh = TokenRefreshService(storage, refreshDio: fakeDio(uam));
  final dio = fakeDio(api);
  dio.interceptors.add(AuthInterceptor(dio: dio, refreshService: refresh));
  return (dio: dio, refresh: refresh);
}

String? _bearer(RequestOptions o) => o.headers['Authorization']?.toString();

void main() {
  late FakeSecureStorage storage;

  setUp(() => storage = FakeSecureStorage(token: 'old', refreshToken: 'r1'));

  test('attaches the stored token', () async {
    final api = FakeHttpAdapter((_) async => (200, {'ok': true}));
    final c = _client(storage, api: api, uam: FakeHttpAdapter((_) async => (500, null)));

    await c.dio.get<dynamic>('/x');

    expect(_bearer(api.requests.single), 'Bearer old');
  });

  test('401: refreshes once and retries with the new token', () async {
    final api = FakeHttpAdapter((o) async => _bearer(o) == 'Bearer new' ? (200, {'ok': true}) : (401, null));
    final uam = FakeHttpAdapter((_) async => (200, refreshAnswer('new', 'r2')));
    final c = _client(storage, api: api, uam: uam);

    final response = await c.dio.get<dynamic>('/x');

    expect(response.statusCode, 200);
    expect(api.authHeaders, ['Bearer old', 'Bearer new']);
    expect(uam.requests, hasLength(1));
  });

  test('refresh succeeded but the retry failed: the error is passed on and the session is kept', () async {
    final api = FakeHttpAdapter((o) async => _bearer(o) == 'Bearer new' ? (500, {'errorMsg': 'boom'}) : (401, null));
    final uam = FakeHttpAdapter((_) async => (200, refreshAnswer('new', 'r2')));
    final c = _client(storage, api: api, uam: uam);
    var expired = 0;
    c.refresh.sessionExpired.listen((_) => expired++);

    await expectLater(
      c.dio.get<dynamic>('/x'),
      throwsA(isA<DioException>().having((e) => e.response?.statusCode, 'status', 500)),
    );
    await pumpEventQueue();
    expect(storage.clearCalls, 0);
    expect(storage.values['token'], 'new');
    expect(expired, 0);
  });

  test('a retry refused again with 401 does not clear the session either', () async {
    final api = FakeHttpAdapter((_) async => (401, null));
    final uam = FakeHttpAdapter((_) async => (200, refreshAnswer('new', 'r2')));
    final c = _client(storage, api: api, uam: uam);

    await expectLater(c.dio.get<dynamic>('/x'), throwsA(isA<DioException>()));
    expect(storage.clearCalls, 0);
    expect(uam.requests, hasLength(1), reason: 'a retry is never refreshed again');
  });

  test('refresh rejected: clears the session and signals it', () async {
    final api = FakeHttpAdapter((_) async => (401, null));
    final uam = FakeHttpAdapter((_) async => (401, {'errorMsg': 'refresh expired'}));
    final c = _client(storage, api: api, uam: uam);
    var expired = 0;
    c.refresh.sessionExpired.listen((_) => expired++);

    await expectLater(c.dio.get<dynamic>('/x'), throwsA(isA<DioException>()));
    await pumpEventQueue();
    expect(storage.clearCalls, 1);
    expect(expired, 1);
  });

  test('UAM unreachable during the refresh: the 401 is passed on and the session is kept', () async {
    final api = FakeHttpAdapter((_) async => (401, null));
    final uam = FakeHttpAdapter((_) async => (503, null));
    final c = _client(storage, api: api, uam: uam);

    await expectLater(c.dio.get<dynamic>('/x'), throwsA(isA<DioException>()));
    expect(storage.clearCalls, 0);
  });

  test('concurrent 401s trigger one refresh and every request is retried', () async {
    final gate = Completer<void>();
    final api = FakeHttpAdapter((o) async => _bearer(o) == 'Bearer new' ? (200, {'ok': true}) : (401, null));
    final uam = FakeHttpAdapter((_) async {
      await gate.future;
      return (200, refreshAnswer('new', 'r2'));
    });
    final c = _client(storage, api: api, uam: uam);

    final calls = [c.dio.get<dynamic>('/a'), c.dio.get<dynamic>('/b'), c.dio.get<dynamic>('/c')];
    await pumpEventQueue();
    gate.complete();
    final responses = await Future.wait(calls);

    expect(responses.map((r) => r.statusCode), [200, 200, 200]);
    expect(uam.requests, hasLength(1));
  });

  test('a 401 that arrives after another caller already refreshed reuses the stored token', () async {
    final api = FakeHttpAdapter((o) async => _bearer(o) == 'Bearer rotated' ? (200, {'ok': true}) : (401, null));
    final uam = FakeHttpAdapter((_) async => (500, null));
    final c = _client(storage, api: api, uam: uam);
    // The request goes out with "old"; by the time its 401 is handled someone else stored "rotated".
    c.dio.interceptors.insert(0, InterceptorsWrapper(onError: (e, h) {
      storage.values['token'] = 'rotated';
      h.next(e);
    }));

    final response = await c.dio.get<dynamic>('/x');

    expect(response.statusCode, 200);
    expect(uam.requests, isEmpty);
  });

  test('a 401 from UAM sign-in is not refreshed', () async {
    final api = FakeHttpAdapter((_) async => (401, null));
    final uam = FakeHttpAdapter((_) async => (200, refreshAnswer('new', 'r2')));
    final c = _client(storage, api: api, uam: uam);

    await expectLater(c.dio.post<dynamic>('/identity/auth/login'), throwsA(isA<DioException>()));
    expect(uam.requests, isEmpty);
    expect(storage.clearCalls, 0);
  });
}
