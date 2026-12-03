import 'app_timezone.dart';

/// Hands the user's saved timezone, returned by Rider_UAM with a sign-in or refresh
/// (`timezone`, an optional IANA name), to [AppTimezone], and remembers it so a restored
/// session shows the same zone before any network call (see docs/TIMEZONE_CONTRACT.md).
///
/// A missing, null, empty or unknown value changes nothing: the device zone stays in use.
/// Display only; nothing here is sent to an API.
///
/// Identical in Rider_CustomerApp, Rider_DriverApp and matrimonial-flutter.
class SessionTimezone {
  SessionTimezone._();

  /// The `timezone` of a UAM sign-in/refresh response object, or null when absent, not a
  /// string, blank, or not a zone the timezone database knows.
  static String? fromResponse(Object? response, {AppTimezone? target}) {
    if (response is! Map) return null;
    return _valid(response['timezone'], target ?? AppTimezone.instance);
  }

  /// Applies the zone found in [response] (if any) and hands it to [save] for storage.
  /// Never throws: a failing [save] must not break sign-in.
  static Future<void> record(
    Object? response, {
    required Future<void> Function(String zone) save,
    AppTimezone? target,
  }) async {
    final zone = fromResponse(response, target: target);
    if (zone == null) return;
    (target ?? AppTimezone.instance).setUserTimezone(zone);
    try {
      await save(zone);
    } catch (_) {
      // The zone is already applied for this run; only the restore-after-restart copy is lost.
    }
  }

  /// Re-applies the zone remembered by [record] when a saved session is restored.
  /// Never throws; nothing stored, or an unreadable store, leaves the device zone.
  static Future<void> restore({
    required Future<String?> Function() read,
    AppTimezone? target,
  }) async {
    final instance = target ?? AppTimezone.instance;
    try {
      final zone = _valid(await read(), instance);
      if (zone != null) instance.setUserTimezone(zone);
    } catch (_) {
      // Keep the device zone.
    }
  }

  static String? _valid(Object? value, AppTimezone target) {
    if (value is! String) return null;
    final trimmed = value.trim();
    return target.isValidZone(trimmed) ? trimmed : null;
  }
}
