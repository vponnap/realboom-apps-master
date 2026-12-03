import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/analytics/analytics_constants.dart';
import 'package:rider_driverapp/core/analytics/screen_key_resolver.dart';
import 'package:rider_driverapp/core/analytics/screen_keys.dart';
import 'package:rider_driverapp/core/analytics/screen_view_reporter.dart';

class _Harness {
  _Harness({
    this.loggedIn = true,
    this.result = ScreenViewSendResult.sent,
    int maxBuffered = 200,
    int batchSize = 20,
    Duration flushInterval = const Duration(hours: 1),
  }) {
    reporter = ScreenViewReporter(
      sender: (events) async {
        batches.add(events);
        return result;
      },
      isLoggedIn: () => loggedIn,
      maxBuffered: maxBuffered,
      batchSize: batchSize,
      flushInterval: flushInterval,
      now: () => clock,
    );
  }

  bool loggedIn;
  ScreenViewSendResult result;
  DateTime clock = DateTime.utc(2026, 1, 1, 12);
  final List<List<Map<String, Object?>>> batches = [];
  late final ScreenViewReporter reporter;

  void visit(int n) {
    for (var i = 0; i < n; i++) {
      reporter.record(null, '/screen$i');
    }
  }
}

void main() {
  group('key mapping', () {
    test('every mapped key matches the server pattern', () {
      for (final key in screenKeyByRoute.values) {
        expect(AnalyticsConstants.screenKeyPattern.hasMatch(key), isTrue, reason: key);
        expect(key.length <= AnalyticsConstants.maxKeyLength, isTrue);
      }
    });

    test('mapped template wins over the path', () {
      expect(ScreenKeyResolver.resolve(routeTemplate: '/my-rides/:id', path: '/my-rides/9'),
          'rides.history_detail');
      expect(ScreenKeyResolver.resolve(routeTemplate: '/dashboard', path: '/dashboard'),
          'dashboard.home');
    });

    test('unknown routes fall back to a sanitised dotted path', () {
      expect(ScreenKeyResolver.resolve(path: '/Foo/Bar Baz?x=1'), 'foo.bar_baz');
      expect(ScreenKeyResolver.resolve(routeTemplate: '/nope', path: '/a/12345678/b'),
          'a.id.b');
      expect(ScreenKeyResolver.resolve(path: '/'), 'root');
      expect(ScreenKeyResolver.sanitizePath('/_x'), 'screen._x');
      final long = ScreenKeyResolver.sanitizePath('/${'a' * 150}');
      expect(long.length, AnalyticsConstants.maxKeyLength);
      expect(AnalyticsConstants.screenKeyPattern.hasMatch(long), isTrue);
    });
  });

  group('reporter', () {
    test('event carries key, channel, feature, ISO time and previous screen', () async {
      final h = _Harness();
      h.reporter.record('/dashboard', '/dashboard');
      h.reporter.record('/ride-requests', '/ride-requests');
      await h.reporter.flush();
      final events = h.batches.single;
      expect(events[0]['screenKey'], 'dashboard.home');
      expect(events[0]['feature'], 'dashboard');
      expect(events[0]['appChannel'], 'DRIVER_APP');
      expect(events[0]['occurredAt'], '2026-01-01T12:00:00.000Z');
      expect(events[1]['screenKey'], 'rides.requests');
      expect((events[1]['details']! as Map)['previousScreenKey'], 'dashboard.home');
    });

    test('consecutive duplicate locations are reported once', () async {
      final h = _Harness();
      h.reporter.record('/dashboard', '/dashboard');
      h.reporter.record('/dashboard', '/dashboard');
      expect(h.reporter.bufferedCount, 1);
    });

    test('flushes automatically when the buffer reaches the batch size', () async {
      final h = _Harness();
      h.visit(19);
      await Future<void>.delayed(Duration.zero);
      expect(h.batches, isEmpty);
      h.visit(1);
      // visit(1) re-records /screen0 which is a new location after /screen18, so count is 20.
      await Future<void>.delayed(Duration.zero);
      expect(h.batches.length, 1);
      expect(h.batches.single.length, 20);
      expect(h.reporter.bufferedCount, 0);
    });

    test('flush sends at most batchSize per request', () async {
      final h = _Harness();
      h.visit(45);
      await h.reporter.flush();
      await Future<void>.delayed(Duration.zero);
      expect(h.batches.every((b) => b.length <= 20), isTrue);
      expect(h.batches.fold<int>(0, (n, b) => n + b.length), 45);
    });

    test('periodic timer flushes', () async {
      final h = _Harness(flushInterval: const Duration(milliseconds: 20));
      h.reporter.start();
      h.visit(2);
      await Future<void>.delayed(const Duration(milliseconds: 120));
      h.reporter.dispose();
      expect(h.batches.length, 1);
      expect(h.batches.single.length, 2);
    });

    test('app paused flushes', () async {
      final h = _Harness();
      h.visit(3);
      h.reporter.onAppPaused();
      await Future<void>.delayed(Duration.zero);
      expect(h.batches.single.length, 3);
    });

    test('buffer is capped, dropping the oldest', () async {
      final h = _Harness(maxBuffered: 5, batchSize: 1000);
      h.visit(8);
      expect(h.reporter.bufferedCount, 5);
      await h.reporter.flush();
      final keys = h.batches.expand((b) => b).map((e) => e['screenKey']).toList();
      expect(keys, ['screen3', 'screen4', 'screen5', 'screen6', 'screen7']);
    });

    test('nothing is buffered or sent while logged out', () async {
      final h = _Harness(loggedIn: false);
      h.visit(30);
      expect(h.reporter.bufferedCount, 0);
      await h.reporter.flush();
      expect(h.batches, isEmpty);
    });

    test('events buffered before logout are discarded, not sent', () async {
      final h = _Harness(batchSize: 1000);
      h.visit(3);
      h.loggedIn = false;
      await h.reporter.flush();
      expect(h.batches, isEmpty);
      expect(h.reporter.bufferedCount, 0);
    });

    test('failed send drops the batch and never throws', () async {
      final h = _Harness(batchSize: 1000, result: ScreenViewSendResult.failed);
      h.visit(2);
      await h.reporter.flush();
      expect(h.batches.length, 1);
      expect(h.reporter.bufferedCount, 0);

      final thrower = ScreenViewReporter(
        sender: (_) async => throw StateError('boom'),
        isLoggedIn: () => true,
        batchSize: 1000,
      );
      thrower.record(null, '/x');
      await thrower.flush();
      expect(thrower.bufferedCount, 0);
    });

    test('429 drops the batch and pauses sending until the pause elapses', () async {
      final h = _Harness(batchSize: 1000, result: ScreenViewSendResult.rateLimited);
      h.visit(2);
      await h.reporter.flush();
      expect(h.batches.length, 1);

      h.result = ScreenViewSendResult.sent;
      h.reporter.record(null, '/after');
      await h.reporter.flush();
      expect(h.batches.length, 1, reason: 'still paused');

      h.clock = h.clock.add(AnalyticsConstants.rateLimitPause + const Duration(seconds: 1));
      await h.reporter.flush();
      expect(h.batches.length, 2);
    });

    test('disabled reporter does nothing', () async {
      final batches = <int>[];
      final r = ScreenViewReporter(
        enabled: false,
        sender: (e) async {
          batches.add(e.length);
          return ScreenViewSendResult.sent;
        },
        isLoggedIn: () => true,
      );
      r.record(null, '/a');
      await r.flush();
      expect(r.bufferedCount, 0);
      expect(batches, isEmpty);
    });
  });
}
