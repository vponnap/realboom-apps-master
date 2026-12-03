/// Fixed timings of an in-app ride call.
class CallTimings {
  const CallTimings._();

  /// The caller stops ringing (and ends the call as missed) when nobody
  /// answers within this time; the server has no ring timeout of its own.
  static const Duration ringTimeout = Duration(seconds: 45);
}
