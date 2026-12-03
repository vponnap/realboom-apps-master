/// Parses a nullable API enum string (e.g. "NEVER_MARRIED") back to a Dart
/// enum value, given each value's wire representation. Returns null for a
/// null/unrecognized input rather than throwing — optional profile fields
/// are frequently absent and should render as "not set", not crash.
T? enumFromApi<T extends Enum>(
  List<T> values,
  String? raw,
  String Function(T) apiValue,
) {
  if (raw == null) return null;
  for (final value in values) {
    if (apiValue(value) == raw) return value;
  }
  return null;
}
