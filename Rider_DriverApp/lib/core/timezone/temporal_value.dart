// Timezone contract (see docs/TIMEZONE_CONTRACT.md, "Flutter inventory").
//
// This file is intentionally identical in Rider_CustomerApp, Rider_DriverApp and
// matrimonial-flutter (the repo has no shared Dart package). Keep the three copies in sync.

/// The kinds of temporal value the apps receive from the backend.
enum TemporalKind {
  /// A point in time: `Z` / numeric-offset string, epoch number or a UTC [DateTime].
  /// Shown converted to the effective timezone.
  moment,

  /// A clock reading with no zone (backend `LocalDateTime`, or a local [DateTime] produced by
  /// parsing such a string). Shown as written, never converted.
  wallClock,

  /// A calendar date (`YYYY-MM-DD`, `YYYY-MM`, `YYYY`). Never shifted by any timezone.
  dateOnly,

  /// null, empty, or not parseable.
  invalid,
}

/// Result of classifying a raw value.
class TemporalValue {
  const TemporalValue._(this.kind, this.instant, this.fields);

  /// Not a usable value.
  static const TemporalValue invalid = TemporalValue._(TemporalKind.invalid, null, null);

  final TemporalKind kind;

  /// UTC instant, only for [TemporalKind.moment].
  final DateTime? instant;

  /// Wall-clock fields carried in a UTC [DateTime] (so a DST gap in the device zone can never
  /// move them). Only for [TemporalKind.wallClock] and [TemporalKind.dateOnly].
  final DateTime? fields;

  static final RegExp _dateOnly = RegExp(r'^\d{4}(-\d{2}(-\d{2})?)?$');

  /// Classifies [raw] following the contract. Never throws.
  ///
  /// * `DateTime`: UTC -> moment, local (non-UTC) -> wall-clock. A local [DateTime] is what
  ///   `DateTime.parse` returns for a zone-less string, so it is shown as written.
  /// * `int` / `double`: epoch milliseconds -> moment.
  /// * `String`: date-only, offset/`Z` -> moment, otherwise (zone-less) wall-clock.
  static TemporalValue classify(Object? raw) {
    try {
      if (raw == null) return invalid;
      if (raw is DateTime) {
        return raw.isUtc ? _moment(raw) : _wall(raw);
      }
      if (raw is num) {
        if (raw.isNaN || raw.isInfinite) return invalid;
        return _moment(DateTime.fromMillisecondsSinceEpoch(raw.toInt(), isUtc: true));
      }
      if (raw is String) {
        final text = raw.trim();
        if (text.isEmpty) return invalid;
        if (_dateOnly.hasMatch(text)) return _dateOnlyOf(text);
        final parsed = DateTime.tryParse(text);
        if (parsed == null) return invalid;
        return parsed.isUtc ? _moment(parsed) : _wall(parsed);
      }
    } catch (_) {
      // fall through
    }
    return invalid;
  }

  static TemporalValue _moment(DateTime utc) =>
      TemporalValue._(TemporalKind.moment, utc.toUtc(), null);

  static TemporalValue _wall(DateTime local) => TemporalValue._(
    TemporalKind.wallClock,
    null,
    DateTime.utc(
      local.year,
      local.month,
      local.day,
      local.hour,
      local.minute,
      local.second,
      local.millisecond,
      local.microsecond,
    ),
  );

  static TemporalValue _dateOnlyOf(String text) {
    final parts = text.split('-');
    final year = int.tryParse(parts[0]);
    final month = parts.length > 1 ? int.tryParse(parts[1]) : 1;
    final day = parts.length > 2 ? int.tryParse(parts[2]) : 1;
    if (year == null || month == null || day == null) return invalid;
    if (month < 1 || month > 12 || day < 1 || day > 31) return invalid;
    return TemporalValue._(TemporalKind.dateOnly, null, DateTime.utc(year, month, day));
  }
}
