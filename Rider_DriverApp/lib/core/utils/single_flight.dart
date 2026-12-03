/// Runs one asynchronous action at a time: a call made while one is in flight gets the same future instead of starting
/// a second action. Used for one-time-code verification, where a second request for the same code is refused by the
/// server ("Invalid or expired OTP") even though the first one succeeded.
class SingleFlight {
  Future<void>? _inFlight;

  bool get isRunning => _inFlight != null;

  Future<void> run(Future<void> Function() action) {
    return _inFlight ??= action().whenComplete(() => _inFlight = null);
  }
}
