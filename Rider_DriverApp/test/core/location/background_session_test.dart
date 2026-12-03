import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/location/background_session.dart';
import 'package:rider_driverapp/core/location/background_session_bridge.dart';
import 'package:rider_driverapp/core/network/token_refresh_service.dart';

import '../../support/fake_http.dart';
import '../../support/fake_secure_storage.dart';

void main() {
  group('BackgroundSessionState', () {
    late DateTime now;
    late BackgroundSessionState state;

    setUp(() {
      now = DateTime.utc(2026, 11, 8, 10);
      state = BackgroundSessionState(now: () => now, mainAnswerTimeout: const Duration(seconds: 12));
    });

    test('the first 401 asks the main isolate; further ones wait for it', () {
      expect(state.onUnauthorized(), UnauthorizedAction.askMain);
      now = now.add(const Duration(seconds: 5));
      expect(state.onUnauthorized(), UnauthorizedAction.wait);
    });

    test('no answer from the main isolate (app killed): refresh in the task itself', () {
      state.onUnauthorized();
      now = now.add(const Duration(seconds: 12));
      expect(state.onUnauthorized(), UnauthorizedAction.refreshSelf);
      // And the cycle starts over afterwards.
      expect(state.onUnauthorized(), UnauthorizedAction.askMain);
    });

    test('an answer resets the wait; a failed one pauses location sharing until a request succeeds', () {
      state.onUnauthorized();
      state.onMainAnswered(ok: true);
      expect(state.onUnauthorized(), UnauthorizedAction.askMain);

      state.onMainAnswered(ok: false);
      expect(state.paused, isTrue);

      state.onAuthorized();
      expect(state.paused, isFalse);
    });

    test('missing tokens pause location sharing', () {
      state.onTokensUnusable();
      expect(state.paused, isTrue);
    });
  });

  group('BackgroundSessionBridge.handle (main isolate)', () {
    late FakeSecureStorage storage;
    late List<Object> sent;

    setUp(() {
      storage = FakeSecureStorage(token: 'old', refreshToken: 'r1');
      sent = [];
    });

    TokenRefreshService service((int, Object?) answer) =>
        TokenRefreshService(storage, refreshDio: fakeDio(FakeHttpAdapter((_) async => answer)));

    test('refreshes through the shared service and tells the task', () async {
      await BackgroundSessionBridge.handle(
          service((200, refreshAnswer('new', 'r2'))), BackgroundSessionMessages.needed('old'), sent.add);

      expect(storage.values['token'], 'new');
      expect(sent.single, BackgroundSessionMessages.handled(ok: true));
    });

    test('a rejected refresh ends the session and tells the task it is over', () async {
      final s = service((401, null));
      var expired = 0;
      s.sessionExpired.listen((_) => expired++);

      await BackgroundSessionBridge.handle(s, BackgroundSessionMessages.needed('old'), sent.add);
      await pumpEventQueue();

      expect(storage.clearCalls, 1);
      expect(expired, 1);
      expect(sent.single, BackgroundSessionMessages.handled(ok: false));
    });

    test('UAM unreachable keeps the session', () async {
      await BackgroundSessionBridge.handle(service((503, null)), BackgroundSessionMessages.needed('old'), sent.add);

      expect(storage.clearCalls, 0);
      expect(sent.single, BackgroundSessionMessages.handled(ok: true));
    });

    test('other messages are ignored', () async {
      await BackgroundSessionBridge.handle(
          service((200, refreshAnswer('new', 'r2'))), {'type': 'activeRide.started', 'rideId': 'r1'}, sent.add);

      expect(sent, isEmpty);
      expect(storage.values['token'], 'old');
    });
  });
}
