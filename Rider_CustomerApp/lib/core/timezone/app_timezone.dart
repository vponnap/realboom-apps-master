import 'package:flutter/foundation.dart';
import 'package:timezone/data/latest.dart' as tzdata;
import 'package:timezone/timezone.dart' as tz;

/// Holds the timezone used to DISPLAY moments (see docs/TIMEZONE_CONTRACT.md).
///
/// Precedence: the user's saved IANA timezone (when the app has one) -> the device timezone
/// -> `Asia/Kolkata` only when the device reports nothing. With no saved timezone the display
/// code delegates to the device-local path, so output equals what the app printed before.
///
/// Identical in Rider_CustomerApp, Rider_DriverApp and matrimonial-flutter.
class AppTimezone extends ChangeNotifier {
  AppTimezone._();

  /// Fallback used only when the device reports no timezone at all.
  static const String fallbackZone = 'Asia/Kolkata';

  /// The app-wide instance.
  static final AppTimezone instance = AppTimezone._();

  /// For tests: a standalone instance.
  @visibleForTesting
  AppTimezone.forTest();

  static bool _dbReady = false;

  /// Loads the IANA database once. Never throws; on failure named zones are simply unavailable
  /// and the device zone is used.
  static void ensureInitialized() {
    if (_dbReady) return;
    try {
      tzdata.initializeTimeZones();
      _dbReady = true;
    } catch (e) {
      debugPrint('AppTimezone: tz database not loaded, using device zone ($e)');
    }
  }

  static const Set<String> _utcAliases = {'utc', 'etc/utc', 'gmt', 'etc/gmt', 'z'};

  /// Resolves an IANA name to a location. Throws when unknown. `UTC`/`GMT` are accepted in every
  /// version of the timezone package (newer ones only list `Etc/UTC`).
  static tz.Location locationFor(String name) {
    ensureInitialized();
    final trimmed = name.trim();
    if (_utcAliases.contains(trimmed.toLowerCase())) return tz.UTC;
    return tz.getLocation(trimmed);
  }

  tz.Location? _userLocation;
  String? _userZoneName;

  /// Optional IANA name of the device zone, if the app can learn it (Dart only exposes the
  /// abbreviation). Informational: conversions use the device offset, not this name.
  String? deviceZoneName;

  /// The saved user zone, or null when none is set (or the saved value is not a known zone).
  String? get userZoneName => _userZoneName;

  /// The zone moments are converted to, or null meaning "device local time".
  tz.Location? get userLocation => _userLocation;

  /// Name of the effective zone: user zone, else the device zone (IANA name when known, else
  /// the platform abbreviation), else [fallbackZone].
  String get effectiveZoneName {
    final user = _userZoneName;
    if (user != null) return user;
    final device = deviceZoneName ?? DateTime.now().timeZoneName;
    return device.trim().isEmpty ? fallbackZone : device;
  }

  /// True when [name] is a zone the IANA database knows.
  bool isValidZone(String? name) {
    if (name == null || name.trim().isEmpty) return false;
    try {
      locationFor(name);
      return true;
    } catch (_) {
      return false;
    }
  }

  /// Sets the user's saved timezone. null, empty or an unknown zone clears it (the next level of
  /// the precedence applies); it never throws.
  void setUserTimezone(String? name) {
    final trimmed = name?.trim();
    tz.Location? location;
    String? resolved;
    if (trimmed != null && trimmed.isNotEmpty) {
      try {
        location = locationFor(trimmed);
        resolved = trimmed;
      } catch (_) {
        location = null;
        resolved = null;
      }
    }
    if (resolved == _userZoneName) return;
    _userLocation = location;
    _userZoneName = resolved;
    notifyListeners();
  }

  /// Forgets the saved timezone (logout).
  void reset() => setUserTimezone(null);

  /// Sorted IANA names for a picker.
  List<String> supportedZones() {
    ensureInitialized();
    try {
      final names = tz.timeZoneDatabase.locations.keys.toList()..sort();
      return names;
    } catch (_) {
      return const <String>[];
    }
  }
}
