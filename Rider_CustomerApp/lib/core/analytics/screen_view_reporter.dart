import 'dart:async';
import 'dart:collection';

import 'analytics_constants.dart';
import 'screen_key_resolver.dart';

/// Outcome of one batch upload. Anything but [sent] drops the batch (no retries).
enum ScreenViewSendResult { sent, rateLimited, failed }

typedef ScreenViewSender = Future<ScreenViewSendResult> Function(
    List<Map<String, Object?>> events);

/// One opened screen, as sent to the audit service (`ScreenViewInput`).
class ScreenViewEvent {
  ScreenViewEvent({
    required this.eventId,
    required this.screenKey,
    required this.occurredAt,
    required this.appChannel,
    required this.feature,
    this.details,
  });

  final String eventId;
  final String screenKey;
  final DateTime occurredAt;
  final String appChannel;
  final String feature;
  final Map<String, Object?>? details;

  Map<String, Object?> toJson() => {
        'eventId': eventId,
        'screenKey': screenKey,
        'occurredAt': occurredAt.toUtc().toIso8601String(),
        'appChannel': appChannel,
        'feature': feature,
        if (details != null && details!.isNotEmpty) 'details': details,
      };
}

/// Buffers screen-view events and uploads them in the background.
///
/// Pure Dart (no Flutter, no Riverpod) so it is unit-testable; the router/lifecycle wiring lives
/// in screen_view_provider.dart. It never throws to callers and never blocks navigation: every
/// failure just drops the batch.
class ScreenViewReporter {
  ScreenViewReporter({
    required this.sender,
    required this.isLoggedIn,
    this.enabled = true,
    this.appChannel = AnalyticsConstants.appChannel,
    this.platform = '',
    this.maxBuffered = AnalyticsConstants.maxBuffered,
    this.batchSize = AnalyticsConstants.batchSize,
    this.flushInterval = AnalyticsConstants.flushInterval,
    this.rateLimitPause = AnalyticsConstants.rateLimitPause,
    DateTime Function()? now,
  }) : _now = now ?? DateTime.now;

  final ScreenViewSender sender;
  final bool Function() isLoggedIn;
  final bool enabled;
  final String appChannel;
  final String platform;
  final int maxBuffered;
  final int batchSize;
  final Duration flushInterval;
  final Duration rateLimitPause;
  final DateTime Function() _now;

  final Queue<ScreenViewEvent> _buffer = Queue<ScreenViewEvent>();
  Timer? _timer;
  bool _flushing = false;
  bool _disposed = false;
  DateTime? _pausedUntil;
  String? _lastLocation;
  String? _lastKey;
  int _seq = 0;

  int get bufferedCount => _buffer.length;

  /// Starts the periodic flush. Safe to call twice.
  void start() {
    if (!enabled || _disposed || _timer != null) return;
    _timer = Timer.periodic(flushInterval, (_) => unawaited(flush()));
  }

  /// Records a navigation. [routeTemplate] is the matched GoRoute path template (may be null),
  /// [location] the concrete path. Consecutive identical locations are reported once.
  void record(String? routeTemplate, String location) {
    if (!enabled || _disposed) return;
    try {
      if (location == _lastLocation) return;
      _lastLocation = location;
      if (!isLoggedIn()) {
        // Pre-login screens are not auditable (no identity) and must not leak into the next user.
        _buffer.clear();
        _lastKey = null;
        return;
      }
      final key = ScreenKeyResolver.resolve(routeTemplate: routeTemplate, path: location);
      final now = _now();
      final feature = key.contains('.') ? key.substring(0, key.indexOf('.')) : key;
      final previous = _lastKey;
      _lastKey = key;
      _buffer.addLast(ScreenViewEvent(
        eventId: '${now.microsecondsSinceEpoch.toRadixString(36)}-${(_seq++).toRadixString(36)}-'
            '${key.hashCode.toUnsigned(32).toRadixString(36)}',
        screenKey: key,
        occurredAt: now,
        appChannel: appChannel,
        feature: feature,
        details: {
          if (platform.isNotEmpty) 'platform': platform,
          if (previous != null) 'previousScreenKey': previous,
        },
      ));
      while (_buffer.length > maxBuffered) {
        _buffer.removeFirst();
      }
      if (_buffer.length >= batchSize) unawaited(flush());
    } catch (_) {
      // Reporting must never affect navigation.
    }
  }

  /// Sends buffered events in batches of up to [batchSize]. Failed or rate-limited batches are
  /// dropped; a 429 pauses sending for [rateLimitPause].
  Future<void> flush() async {
    if (!enabled || _disposed || _flushing) return;
    _flushing = true;
    try {
      if (_buffer.isEmpty) return;
      if (!isLoggedIn()) {
        _buffer.clear();
        return;
      }
      final pausedUntil = _pausedUntil;
      if (pausedUntil != null) {
        if (_now().isBefore(pausedUntil)) return;
        _pausedUntil = null;
      }
      while (_buffer.isNotEmpty && !_disposed) {
        final batch = <ScreenViewEvent>[];
        while (_buffer.isNotEmpty && batch.length < batchSize) {
          batch.add(_buffer.removeFirst());
        }
        ScreenViewSendResult result;
        try {
          result = await sender(batch.map((e) => e.toJson()).toList());
        } catch (_) {
          result = ScreenViewSendResult.failed;
        }
        if (result == ScreenViewSendResult.rateLimited) {
          _pausedUntil = _now().add(rateLimitPause);
          return;
        }
        if (result == ScreenViewSendResult.failed) {
          // Offline / server trouble: drop this batch, try the rest on the next tick.
          return;
        }
        if (!isLoggedIn()) {
          _buffer.clear();
          return;
        }
      }
    } catch (_) {
      // swallow
    } finally {
      _flushing = false;
    }
  }

  /// Called when the app goes to the background.
  void onAppPaused() => unawaited(flush());

  void dispose() {
    _disposed = true;
    _timer?.cancel();
    _timer = null;
    _buffer.clear();
  }
}
