import 'package:intl/intl.dart';
import 'package:timezone/timezone.dart' as tz;

import 'app_timezone.dart';
import 'temporal_value.dart';

export 'app_timezone.dart';
export 'temporal_value.dart';

/// Display facade for dates and times (see docs/TIMEZONE_CONTRACT.md).
///
/// All user-visible date formatting goes through [formatInZone]; a guard test fails when a new
/// raw `DateFormat(` / `.toLocal()` appears elsewhere. Identical in all three Flutter apps.
///
/// Rules:
/// * moment (UTC [DateTime], `Z`/offset string, epoch millis) -> converted to the effective zone;
/// * wall-clock (zone-less string, local [DateTime]) -> shown as written;
/// * date-only (`YYYY-MM-DD`) -> never shifted;
/// * null / empty / garbage -> [fallback], never throws.
///
/// With no saved user timezone (or one whose offset equals the device offset at that instant) a
/// moment is formatted from `toLocal()` exactly as the apps did before, so the output is
/// byte-identical to the previous `DateFormat(pattern).format(x.toLocal())`.
///
/// Limits: zone-name patterns (`z`, `Z`, `v`) are only correct on the device-zone path; no
/// screen uses them.
String formatInZone(
  Object? value,
  String pattern, {
  String? locale,
  String fallback = '',
  AppTimezone? zone,
}) {
  final fields = displayDateTime(value, zone: zone);
  if (fields == null) return fallback;
  return DateFormat(pattern, locale).format(fields);
}

/// The [DateTime] whose calendar/clock fields are what the user should see for [value], or null
/// when [value] is not a usable temporal value. For callers that need the fields (relative
/// labels, day comparisons) rather than a formatted string. Treat the result as a field carrier:
/// do not compare it with [DateTime.now] across the moment/wall-clock boundary.
DateTime? displayDateTime(Object? value, {AppTimezone? zone}) {
  final t = TemporalValue.classify(value);
  switch (t.kind) {
    case TemporalKind.invalid:
      return null;
    case TemporalKind.dateOnly:
    case TemporalKind.wallClock:
      return t.fields;
    case TemporalKind.moment:
      return _momentFields(t.instant!, zone ?? AppTimezone.instance);
  }
}

DateTime _momentFields(DateTime utc, AppTimezone zone) {
  final device = utc.toLocal();
  final location = zone.userLocation;
  if (location == null) return device;
  try {
    // TZDateTime.timeZoneOffset is a Duration in every timezone package version.
    final offset = tz.TZDateTime.fromMillisecondsSinceEpoch(
      location,
      utc.millisecondsSinceEpoch,
    ).timeZoneOffset;
    if (offset == device.timeZoneOffset) return device;
    return utc.add(offset);
  } catch (_) {
    return device;
  }
}

/// UTC offset of [zoneName] at [instant], for labels such as "Asia/Kolkata (UTC+05:30)".
/// null when the zone is unknown.
Duration? zoneOffsetAt(String zoneName, DateTime instant) {
  try {
    final location = AppTimezone.locationFor(zoneName);
    return tz.TZDateTime.fromMillisecondsSinceEpoch(
      location,
      instant.millisecondsSinceEpoch,
    ).timeZoneOffset;
  } catch (_) {
    return null;
  }
}
