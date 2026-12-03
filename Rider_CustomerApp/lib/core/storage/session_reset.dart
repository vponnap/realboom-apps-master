import 'package:flutter/foundation.dart';

/// Things that hold the signed-in user's data in memory or on the device (booking draft, recent places, saved places)
/// register a reset here; sign-out runs them all (contract 9.14), so the next account never sees the previous one's
/// pickup, fares or places. A failing reset is logged and never stops the sign-out.
class SessionResetHooks {
  SessionResetHooks._();

  static final Map<String, Future<void> Function()> _hooks = {};

  /// Registers (or replaces) the reset named [key].
  static void register(String key, Future<void> Function() reset) => _hooks[key] = reset;

  static void unregister(String key) => _hooks.remove(key);

  /// Runs every registered reset.
  static Future<void> runAll() async {
    for (final entry in Map.of(_hooks).entries) {
      try {
        await entry.value();
      } catch (error) {
        debugPrint('[session] reset ${entry.key} failed: $error');
      }
    }
  }

  @visibleForTesting
  static void clearForTest() => _hooks.clear();
}
