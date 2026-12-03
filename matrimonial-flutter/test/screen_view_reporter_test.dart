import 'dart:io';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/analytics/analytics_constants.dart';
import 'package:pasupu_kunkuma_matrimony/core/analytics/screen_key_resolver.dart';
import 'package:pasupu_kunkuma_matrimony/core/analytics/screen_keys.dart';
import 'package:pasupu_kunkuma_matrimony/core/analytics/screen_view_reporter.dart';
import 'package:pasupu_kunkuma_matrimony/core/analytics/screen_view_sender.dart';
import 'package:pasupu_kunkuma_matrimony/core/router/route_names.dart';

import 'support/fake_http.dart';

class _Harness {
  _Harness({
    this.loggedIn = true,
    int maxBuffered = 200,
    int batchSize = 20,
    ScreenViewSendResult Function(List<Map<String, Object?>>)? onSend,
  }) {
    var counter = 0;
    reporter = ScreenViewReporter(
      sender: (events) async {
        sent.add(events);
        return (onSend ?? (_) => ScreenViewSendResult.sent)(events);
      },
      isLoggedIn: () => loggedIn,
      platform: 'android',
      maxBuffered: maxBuffered,
      batchSize: batchSize,
      now: () => clock,
      eventIdFactory: () => 'event-id-${counter++}',
    );
  }

  late final ScreenViewReporter reporter;
  bool loggedIn;
  DateTime clock = DateTime.utc(2026, 10, 12, 10);
  final List<List<Map<String, Object?>>> sent = [];
}

void main() {
  group('screen keys', () {
    test('every route constant has a valid, unique, id-free key', () {
      final keys = <String>{};
      for (final route in RouteNames.all) {
        final key = screenKeyByRoute[route];
        expect(key, isNotNull, reason: '$route has no screen key');
        expect(
          AnalyticsConstants.screenKeyPattern.hasMatch(key!),
          isTrue,
          reason: key,
        );
        expect(key.length, lessThanOrEqualTo(AnalyticsConstants.maxKeyLength));
        // wallet.credits is the one cross-app key (shared RealBoom wallet,
        // same key in Rider_CustomerApp); every other key is matrimony.*.
        if (key != ScreenKeys.walletCredits) {
          expect(key, startsWith('matrimony.'));
        }
        expect(key.contains(':'), isFalse, reason: 'dynamic segment in $key');
        expect(keys.add(key), isTrue, reason: 'duplicate key $key');
      }
      expect(screenKeyByRoute.length, RouteNames.all.length);
    });

    test('the router declares its GoRoutes with RouteNames only', () {
      final source = File('lib/core/router/app_router.dart').readAsStringSync();
      expect(RegExp(r"GoRoute\(\s*path: '").hasMatch(source), isFalse);
      for (final match in RegExp(
        r'path: RouteNames\.(\w+)',
      ).allMatches(source)) {
        final name = match.group(1);
        expect(RouteNames.all.any((r) => screenKeyByRoute[r] != null), isTrue);
        expect(
          File('lib/core/router/route_names.dart')
              .readAsStringSync()
              .contains('static const String $name ='),
          isTrue,
          reason: 'RouteNames.$name missing',
        );
      }
    });

    test('a templated route resolves to its key, never to the concrete id', () {
      final key = ScreenKeyResolver.resolve(
        routeTemplate: RouteNames.profileDetail,
        path: '/profile/6a93fdbdf45cb7470f7546e1',
      );
      expect(key, 'matrimony.profile.detail');
    });

    test(
      'an unmapped route falls back to a valid matrimony key with ids masked',
      () {
        final key = ScreenKeyResolver.resolve(
          routeTemplate: '/new-thing/:id',
          path: '/New Thing/6a93fdbdf45cb7470f7546e1/Sub?x=1',
        );
        expect(key, 'matrimony.new_thing.id.sub');
        expect(AnalyticsConstants.screenKeyPattern.hasMatch(key), isTrue);
      },
    );

    test('an over-long fallback is capped to the server limit', () {
      final key = ScreenKeyResolver.resolve(path: '/${'a' * 300}');
      expect(key.length, lessThanOrEqualTo(AnalyticsConstants.maxKeyLength));
      expect(AnalyticsConstants.screenKeyPattern.hasMatch(key), isTrue);
    });
  });

  group('event shape', () {
    test('matches ScreenViewInput and links the previous screen', () async {
      final h = _Harness();
      h.reporter.record(RouteNames.home, '/home');
      h.reporter.record(RouteNames.search, '/search');
      await h.reporter.flush();

      final events = h.sent.single;
      expect(events, hasLength(2));
      expect(events[0], {
        'eventId': 'event-id-0',
        'screenKey': 'matrimony.home',
        'occurredAt': '2026-10-12T10:00:00.000Z',
        'appChannel': 'CUSTOMER_APP',
        'feature': 'matrimony',
        'details': {'platform': 'android'},
      });
      expect(events[1]['details'], {
        'platform': 'android',
        'previousScreenKey': 'matrimony.home',
      });
      // Identity is never part of the body.
      expect(events[0].containsKey('userId'), isFalse);
      expect(events[0].containsKey('roles'), isFalse);
    });

    test('eventId is a uuid the server accepts', () {
      final id = newEventId();
      expect(RegExp(r'^[A-Za-z0-9_-]{8,64}$').hasMatch(id), isTrue);
      expect(
        RegExp(
          r'^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$',
        ).hasMatch(id),
        isTrue,
      );
      expect(newEventId(), isNot(id));
    });
  });

  group('buffering and batching', () {
    test('the buffer is capped, dropping the oldest', () {
      final h = _Harness(maxBuffered: 3, batchSize: 100);
      for (var i = 0; i < 5; i++) {
        h.reporter.record(null, '/screen$i');
      }
      expect(h.reporter.bufferedCount, 3);
    });

    test('events go out in batches of batchSize', () async {
      final h = _Harness(batchSize: 2);
      for (var i = 0; i < 5; i++) {
        h.reporter.record(null, '/screen$i');
      }
      await h.reporter.flush();
      await pumpEventQueue();

      final sizes = h.sent.map((b) => b.length).toList();
      expect(sizes.fold<int>(0, (a, b) => a + b), 5);
      expect(sizes.every((s) => s <= 2), isTrue);
      expect(h.reporter.bufferedCount, 0);
    });

    test('consecutive identical locations are reported once', () {
      final h = _Harness();
      h.reporter.record(RouteNames.home, '/home');
      h.reporter.record(RouteNames.home, '/home');
      expect(h.reporter.bufferedCount, 1);
    });
  });

  group('signed out', () {
    test('records nothing and sends nothing', () async {
      final h = _Harness(loggedIn: false);
      h.reporter.record(RouteNames.login, '/login');
      await h.reporter.flush();
      expect(h.reporter.bufferedCount, 0);
      expect(h.sent, isEmpty);
    });

    test('signing out drops what was buffered instead of sending it', () async {
      final h = _Harness();
      h.reporter.record(RouteNames.home, '/home');
      h.loggedIn = false;
      await h.reporter.flush();
      expect(h.sent, isEmpty);
      expect(h.reporter.bufferedCount, 0);
    });

    test('pre-login screens do not leak into the next user', () async {
      final h = _Harness(loggedIn: false);
      h.reporter.record(RouteNames.login, '/login');
      h.loggedIn = true;
      h.reporter.record(RouteNames.home, '/home');
      await h.reporter.flush();

      final event = h.sent.single.single;
      expect(event['screenKey'], 'matrimony.home');
      expect(
        (event['details'] as Map).containsKey('previousScreenKey'),
        isFalse,
      );
    });
  });

  group('failures never escape', () {
    test('a throwing sender is swallowed and the batch dropped', () async {
      final reporter = ScreenViewReporter(
        sender: (_) async => throw StateError('boom'),
        isLoggedIn: () => true,
      );
      reporter.record(RouteNames.home, '/home');
      await expectLater(reporter.flush(), completes);
      expect(reporter.bufferedCount, 0);
    });

    test('a failed batch is dropped, not retried', () async {
      final h = _Harness(onSend: (_) => ScreenViewSendResult.failed);
      h.reporter.record(RouteNames.home, '/home');
      await h.reporter.flush();
      await h.reporter.flush();
      expect(h.sent, hasLength(1));
    });

    test('a refusal (401 / 403) pauses sending for a long while and drops what is waiting', () async {
      var refused = true;
      final h = _Harness(
        onSend: (_) =>
            refused ? ScreenViewSendResult.refused : ScreenViewSendResult.sent,
      );
      h.reporter.record(RouteNames.home, '/home');
      h.reporter.record(RouteNames.search, '/search');
      await h.reporter.flush();
      expect(h.sent, hasLength(1), reason: 'one attempt, then stop');

      refused = false;
      h.reporter.record(RouteNames.matches, '/matches');
      await h.reporter.flush();
      expect(h.sent, hasLength(1), reason: 'still paused');

      h.clock = h.clock.add(AnalyticsConstants.rateLimitPause);
      await h.reporter.flush();
      expect(
        h.sent,
        hasLength(1),
        reason: 'a rate-limit pause is far too short for a refusal',
      );

      h.clock = h.clock.add(AnalyticsConstants.refusedPause);
      await h.reporter.flush();
      expect(h.sent, hasLength(2));
    });

    test('a throwing isLoggedIn never reaches navigation', () {
      final reporter = ScreenViewReporter(
        sender: (_) async => ScreenViewSendResult.sent,
        isLoggedIn: () => throw StateError('boom'),
      );
      expect(() => reporter.record(RouteNames.home, '/home'), returnsNormally);
    });

    test('a 429 pauses sending until the pause has passed', () async {
      var limited = true;
      final h = _Harness(
        onSend: (_) => limited
            ? ScreenViewSendResult.rateLimited
            : ScreenViewSendResult.sent,
      );
      h.reporter.record(RouteNames.home, '/home');
      await h.reporter.flush();
      expect(h.sent, hasLength(1));

      limited = false;
      h.reporter.record(RouteNames.search, '/search');
      await h.reporter.flush();
      expect(h.sent, hasLength(1), reason: 'still paused');

      h.clock = h.clock.add(AnalyticsConstants.rateLimitPause);
      await h.reporter.flush();
      expect(h.sent, hasLength(2));
    });

    test('nothing is sent after dispose', () async {
      final h = _Harness();
      h.reporter.record(RouteNames.home, '/home');
      h.reporter.dispose();
      await h.reporter.flush();
      expect(h.sent, isEmpty);
    });
  });

  group('sender', () {
    Future<ScreenViewSendResult> send(
      (int, Object?) Function(RecordedRequest) handler,
    ) {
      final dio = fakeDio(
        FakeAdapter(handler),
        baseUrl: 'http://gateway/api/v1/audit',
      );
      dio.options.validateStatus = (s) => s != null && (s < 400 || s == 429);
      return buildScreenViewSender(dio: dio)([
        {'screenKey': 'matrimony.home'},
      ]);
    }

    test('2xx is sent', () async {
      expect(
        await send((_) => (200, {'success': true})),
        ScreenViewSendResult.sent,
      );
    });

    test('429 is rateLimited', () async {
      expect(await send((_) => (429, {})), ScreenViewSendResult.rateLimited);
    });

    test('401 and 403 are refused, not failed', () async {
      expect(await send((_) => (403, {})), ScreenViewSendResult.refused);
      expect(await send((_) => (401, {})), ScreenViewSendResult.refused);
    });

    test('a server error is failed', () async {
      expect(await send((_) => (500, {})), ScreenViewSendResult.failed);
    });

    test('an unreachable network is failed, not thrown', () async {
      final dio = Dio(BaseOptions(baseUrl: 'http://127.0.0.1:1'));
      final result = await buildScreenViewSender(dio: dio)([{}]);
      expect(result, ScreenViewSendResult.failed);
    });

    test('posts {events: [...]} to /screen-views', () async {
      final adapter = FakeAdapter((_) => (200, {}));
      final dio = fakeDio(adapter, baseUrl: 'http://gateway/api/v1/audit');
      await buildScreenViewSender(dio: dio)([
        {'screenKey': 'matrimony.home'},
      ]);
      final request = adapter.requests.single;
      expect(request.method, 'POST');
      expect(request.path, '/screen-views');
      expect(request.body, {
        'events': [
          {'screenKey': 'matrimony.home'},
        ],
      });
    });
  });
}
