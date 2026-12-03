import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/network/jwt_expiry.dart';
import 'package:rider_driverapp/core/network/token_refresh_service.dart';

import '../../support/fake_http.dart';
import '../../support/fake_secure_storage.dart';

void main() {
  final now = DateTime.utc(2026, 11, 8, 10);
  late FakeSecureStorage storage;
  late FakeHttpAdapter uam;
  late (int, Object?) Function() answer;

  TokenRefreshService service() =>
      TokenRefreshService(storage, refreshDio: fakeDio(uam), now: () => now);

  setUp(() {
    storage = FakeSecureStorage(token: 'old', refreshToken: 'r1');
    answer = () => (200, refreshAnswer('new', 'r2'));
    uam = FakeHttpAdapter((_) async => answer());
  });

  group('JwtExpiry', () {
    test('reads exp of a JWT', () {
      expect(JwtExpiry.of(jwtExpiringAt(now)), now);
    });

    test('null for a token that is not a JWT', () {
      expect(JwtExpiry.of('opaque'), isNull);
      expect(JwtExpiry.of('a.b.c'), isNull);
    });
  });

  group('refreshAccessToken', () {
    test('redeems the stored refresh token and stores the rotated pair', () async {
      final s = service();
      final emitted = <String>[];
      s.tokenRefreshed.listen(emitted.add);

      expect(await s.refreshAccessToken(failedToken: 'old'), 'new');

      expect(storage.values['token'], 'new');
      expect(storage.values['refresh'], 'r2');
      expect((uam.requests.single.data as Map)['requestObject'], {'refreshToken': 'r1'});
      await pumpEventQueue();
      expect(emitted, ['new']);
    });

    test('concurrent callers share one refresh call', () async {
      final gate = Completer<void>();
      uam = FakeHttpAdapter((_) async {
        await gate.future;
        return (200, refreshAnswer('new', 'r2'));
      });
      final s = service();

      final results = [
        s.refreshAccessToken(failedToken: 'old'),
        s.refreshAccessToken(failedToken: 'old'),
        s.refreshAccessToken(failedToken: 'old'),
      ];
      gate.complete();

      expect(await Future.wait(results), ['new', 'new', 'new']);
      expect(uam.requests, hasLength(1));
    });

    test('uses the stored token without calling UAM when someone already replaced the refused one', () async {
      storage.values['token'] = 'rotated-elsewhere';

      expect(await service().refreshAccessToken(failedToken: 'old'), 'rotated-elsewhere');
      expect(uam.requests, isEmpty);
    });

    test('rotated by another isolate while the call was out: adopts the stored tokens instead of failing', () async {
      uam = FakeHttpAdapter((_) async {
        // The background isolate rotated the pair a moment before UAM refused our (now old) refresh token.
        storage.values['token'] = 'from-isolate';
        storage.values['refresh'] = 'r9';
        return (401, {'errorMsg': 'refresh token already used'});
      });

      expect(await service().refreshAccessToken(failedToken: 'old'), 'from-isolate');
      expect(storage.clearCalls, 0);
    });

    test('null when UAM rejects the refresh token and nobody rotated it', () async {
      answer = () => (401, {'errorMsg': 'expired'});

      expect(await service().refreshAccessToken(failedToken: 'old'), isNull);
      expect(storage.clearCalls, 0, reason: 'clearing is the caller\'s decision (endSession)');
    });

    test('null without a refresh token', () async {
      storage.values.remove('refresh');

      expect(await service().refreshAccessToken(), isNull);
      expect(uam.requests, isEmpty);
    });

    test('a server or network failure throws TokenRefreshUnavailable instead of ending the session', () async {
      answer = () => (503, {'errorMsg': 'down'});

      await expectLater(service().refreshAccessToken(failedToken: 'old'), throwsA(isA<TokenRefreshUnavailable>()));
    });

    test('a rate limit (429) is temporary and does not end the session', () async {
      answer = () => (429, {'errorMsg': 'slow down'});

      await expectLater(service().refreshAccessToken(failedToken: 'old'), throwsA(isA<TokenRefreshUnavailable>()));
      expect(storage.clearCalls, 0);
    });
  });

  group('getValidAccessToken', () {
    test('returns a token that is valid for more than a minute without refreshing', () async {
      final token = jwtExpiringAt(now.add(const Duration(minutes: 10)));
      storage.values['token'] = token;

      expect(await service().getValidAccessToken(), token);
      expect(uam.requests, isEmpty);
    });

    test('refreshes a token expiring within 60 s', () async {
      storage.values['token'] = jwtExpiringAt(now.add(const Duration(seconds: 30)));

      expect(await service().getValidAccessToken(), 'new');
      expect(uam.requests, hasLength(1));
    });

    test('ends the session when the expiring token cannot be refreshed', () async {
      storage.values['token'] = jwtExpiringAt(now.subtract(const Duration(minutes: 1)));
      answer = () => (400, {'errorMsg': 'invalid refresh token'});
      final s = service();
      var expired = 0;
      s.sessionExpired.listen((_) => expired++);

      expect(await s.getValidAccessToken(), isNull);
      await pumpEventQueue();
      expect(expired, 1);
      expect(storage.clearCalls, 1);
    });

    test('UAM unreachable: keeps a token that has not expired yet', () async {
      final token = jwtExpiringAt(now.add(const Duration(seconds: 20)));
      storage.values['token'] = token;
      answer = () => (502, null);

      expect(await service().getValidAccessToken(), token);
      expect(storage.clearCalls, 0);
    });

    test('an opaque token is returned as stored', () async {
      expect(await service().getValidAccessToken(), 'old');
    });

    test('null without a session', () async {
      storage.values.remove('token');
      expect(await service().getValidAccessToken(), isNull);
    });
  });
}
