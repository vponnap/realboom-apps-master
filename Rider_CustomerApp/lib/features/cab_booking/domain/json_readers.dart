/// Tolerant readers for backend JSON values. Java `BigDecimal` fields may
/// arrive as a JSON number or as a string depending on the service's Jackson
/// settings, and newly added fields are simply absent on older backends, so
/// every reader returns null instead of throwing on a missing or odd value.
library;

import '../../../core/money/money.dart';

/// A number (or numeric string) as a double; null when absent or unparseable.
double? readDouble(Object? value) {
  if (value is num) return value.toDouble();
  if (value is String) return double.tryParse(value.trim());
  return null;
}

/// A boolean (or "true"/"false" string); null when absent, so callers can
/// tell "unknown" apart from "false".
bool? readBool(Object? value) {
  if (value is bool) return value;
  if (value is String) {
    final normalized = value.trim().toLowerCase();
    if (normalized == 'true') return true;
    if (normalized == 'false') return false;
  }
  return null;
}

/// A non-blank string; null when absent or blank.
String? readString(Object? value) {
  if (value == null) return null;
  final text = value.toString().trim();
  return text.isEmpty ? null : text;
}

/// A money amount in either wire shape — the `{code, value}` object or the
/// legacy bare number / numeric string — as a [Money]; null when absent.
Money? readMoney(Object? value) => Money.fromJson(value);

/// The numeric value of a money amount in either wire shape, for values the
/// app keeps as plain numbers (per-km / per-minute rates, booking-flow state).
double? readAmount(Object? value) => Money.fromJson(value)?.doubleValue;
