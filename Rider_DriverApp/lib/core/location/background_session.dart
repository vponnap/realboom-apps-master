/// Token handling between the background location task (its own isolate, spawned by flutter_foreground_task) and the
/// app's main isolate (docs/RIDE_FLOW_FIXES_2026-11.md, B2).
///
/// The task never refreshes on its own while the app runs: on a 401 it asks the main isolate
/// ([BackgroundSessionMessages.refreshNeeded]), the main isolate refreshes through the shared single-flight
/// `TokenRefreshService` and answers [BackgroundSessionMessages.refreshHandled]; the task re-reads secure storage on
/// its next tick. Only when no answer comes (the app was killed) does the task refresh itself, re-reading the stored
/// refresh token right before the call so a rotation done elsewhere is adopted, not overwritten.
class BackgroundSessionMessages {
  BackgroundSessionMessages._();

  static const String typeKey = 'type';
  static const String tokenKey = 'failedToken';
  static const String okKey = 'ok';

  /// Task -> main: the access token was refused (401).
  static const String refreshNeeded = 'session.refreshNeeded';

  /// Main -> task: the refresh was handled; [okKey] is false when the session ended.
  static const String refreshHandled = 'session.refreshHandled';

  static Map<String, Object?> needed(String? failedToken) => {typeKey: refreshNeeded, tokenKey: failedToken};

  static Map<String, Object?> handled({required bool ok}) => {typeKey: refreshHandled, okKey: ok};

  static bool isRefreshNeeded(Object? data) => data is Map && data[typeKey] == refreshNeeded;

  static bool isRefreshHandled(Object? data) => data is Map && data[typeKey] == refreshHandled;

  static String? failedTokenOf(Object? data) => data is Map ? data[tokenKey]?.toString() : null;
}

/// User-visible text of the foreground-service notification.
class BackgroundSessionStrings {
  BackgroundSessionStrings._();

  static const String onlineTitle = 'You are online';
  static const String onlineText = 'Sending your location so riders can find you';
  static const String pausedTitle = 'Location sharing paused';
  static const String pausedText = 'Location sharing paused - open the app';
}

/// What the task should do about a 401.
enum UnauthorizedAction {
  /// Ask the main isolate to refresh.
  askMain,

  /// Already asked; wait for the main isolate or the next tick.
  wait,

  /// The main isolate did not answer in time: refresh here (cross-isolate safe).
  refreshSelf,
}

/// Decides, tick by tick, how the background task reacts to 401s. Pure, so it can be tested without isolates.
class BackgroundSessionState {
  BackgroundSessionState({
    DateTime Function()? now,
    this.mainAnswerTimeout = const Duration(seconds: 12),
  }) : _now = now ?? DateTime.now;

  final DateTime Function() _now;

  /// How long to wait for the main isolate before assuming it is not running.
  final Duration mainAnswerTimeout;

  DateTime? _askedAt;
  bool _paused = false;

  /// True while location sharing is paused because the tokens are unusable.
  bool get paused => _paused;

  /// A request was refused with 401.
  UnauthorizedAction onUnauthorized() {
    final askedAt = _askedAt;
    final now = _now();
    if (askedAt == null) {
      _askedAt = now;
      return UnauthorizedAction.askMain;
    }
    if (now.difference(askedAt) >= mainAnswerTimeout) {
      _askedAt = null;
      return UnauthorizedAction.refreshSelf;
    }
    return UnauthorizedAction.wait;
  }

  /// The main isolate answered; [ok] false means the session ended there.
  void onMainAnswered({required bool ok}) {
    _askedAt = null;
    if (!ok) _paused = true;
  }

  /// A request was accepted with the stored token.
  void onAuthorized() {
    _askedAt = null;
    _paused = false;
  }

  /// No usable tokens (missing, or the refresh was rejected).
  void onTokensUnusable() => _paused = true;
}
