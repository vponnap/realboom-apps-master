import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/network/dio_client.dart';
import 'package:rider_driverapp/core/network/token_refresh_service.dart';

import '../../support/fake_http.dart';
import '../../support/fake_secure_storage.dart';

/// Item 5 ("Session has expired" after background/reopen): right after the app resumes, the network is often not up
/// yet, so the first refresh cannot reach UAM. The interceptor asks once more after a short wait instead of handing the
/// 401 to the screen, and the session is never ended by an unreachable UAM.
void main() {
  String? bearer(RequestOptions o) => o.headers['Authorization']?.toString();

  ({Dio dio, TokenRefreshService refresh}) client(FakeSecureStorage storage, FakeHttpAdapter api, FakeHttpAdapter uam) {
    final refresh = TokenRefreshService(storage, refreshDio: fakeDio(uam));
    final dio = fakeDio(api);
    dio.interceptors.add(AuthInterceptor(dio: dio, refreshService: refresh, unavailableRetryDelay: Duration.zero));
    return (dio: dio, refresh: refresh);
  }

  test('resume: UAM unreachable on the first refresh, reachable a moment later -> request succeeds', () async {
    final storage = FakeSecureStorage(token: 'expired', refreshToken: 'r1');
    final api = FakeHttpAdapter((o) async => bearer(o) == 'Bearer new' ? (200, {'ok': true}) : (401, null));
    var uamCalls = 0;
    final uam = FakeHttpAdapter((_) async => ++uamCalls == 1 ? (503, null) : (200, refreshAnswer('new', 'r2')));
    final c = client(storage, api, uam);
    var expired = 0;
    c.refresh.sessionExpired.listen((_) => expired++);

    final response = await c.dio.get<dynamic>('/dashboard');

    expect(response.statusCode, 200);
    expect(uamCalls, 2);
    expect(storage.values['token'], 'new');
    expect(expired, 0);
  });

  test('resume: UAM still unreachable after the retry -> the 401 is passed on and the session is kept', () async {
    final storage = FakeSecureStorage(token: 'expired', refreshToken: 'r1');
    final api = FakeHttpAdapter((_) async => (401, null));
    final uam = FakeHttpAdapter((_) async => (503, null));
    final c = client(storage, api, uam);
    var expired = 0;
    c.refresh.sessionExpired.listen((_) => expired++);

    await expectLater(
      c.dio.get<dynamic>('/dashboard'),
      throwsA(isA<DioException>().having((e) => e.response?.statusCode, 'status', 401)),
    );
    expect(uam.requests, hasLength(2));
    expect(storage.values['refresh'], 'r1');
    expect(storage.clearCalls, 0);
    expect(expired, 0);
  });

  test('a refresh token UAM rejects still ends the session (no retry)', () async {
    final storage = FakeSecureStorage(token: 'expired', refreshToken: 'r1');
    final api = FakeHttpAdapter((_) async => (401, null));
    final uam = FakeHttpAdapter((_) async => (401, {'message': 'invalid'}));
    final c = client(storage, api, uam);
    var expired = 0;
    c.refresh.sessionExpired.listen((_) => expired++);

    await expectLater(c.dio.get<dynamic>('/dashboard'), throwsA(isA<DioException>()));
    await Future<void>.delayed(Duration.zero);

    expect(uam.requests, hasLength(1));
    expect(expired, 1);
  });
}
