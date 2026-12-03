/// A money amount as every RealBoom service now sends it:
/// `{ "code": "INR", "value": 150.00 }` (same field name as before, only the
/// type changed). [Money.fromJson] also accepts the legacy shapes (a bare
/// JSON number or a numeric string) so the app keeps working against a
/// backend that has not been switched yet; those are read in
/// [MoneyConstants.defaultCurrency].
library;

import 'dart:convert';

import 'package:intl/intl.dart';

import 'money_constants.dart';

class Money {
  const Money(this.code, this.value);

  /// [value] rounded to the currency's decimal places, [code] normalised.
  factory Money.of(num value, [String code = MoneyConstants.defaultCurrency]) {
    final normalized = normalizeCode(code);
    return Money(normalized, roundTo(value, decimalsFor(normalized)));
  }

  /// ISO 4217 code, upper case (e.g. `INR`).
  final String code;

  /// The amount in major units (rupees, not paise).
  final num value;

  /// The amount as a double, for arithmetic and existing display helpers.
  double get doubleValue => value.toDouble();

  bool get isPositive => value > 0;
  bool get isZero => value == 0;
  bool get isNegative => value < 0;

  /// Parses the object shape or a legacy number / numeric string. Returns
  /// null when [raw] is null, blank, or has no readable value (a missing
  /// amount stays missing).
  static Money? fromJson(
    Object? raw, {
    String defaultCode = MoneyConstants.defaultCurrency,
  }) {
    if (raw == null) return null;
    if (raw is Money) return raw;
    if (raw is String && raw.trim().startsWith('{')) {
      // Push data values are strings: the object may arrive JSON-encoded.
      try {
        return fromJson(jsonDecode(raw), defaultCode: defaultCode);
      } on FormatException {
        return null;
      }
    }
    if (raw is Map) {
      final value = _readNum(raw[MoneyConstants.valueKey]);
      if (value == null) return null;
      final code = raw[MoneyConstants.codeKey]?.toString();
      return Money(
        normalizeCode(code == null || code.trim().isEmpty ? defaultCode : code),
        value,
      );
    }
    final value = _readNum(raw);
    return value == null ? null : Money(normalizeCode(defaultCode), value);
  }

  /// Like [fromJson] but returns a zero amount instead of null.
  static Money fromJsonOrZero(
    Object? raw, {
    String defaultCode = MoneyConstants.defaultCurrency,
  }) =>
      fromJson(raw, defaultCode: defaultCode) ??
      Money(normalizeCode(defaultCode), 0);

  /// The wire shape: `{ "code": "INR", "value": 150.0 }`.
  Map<String, dynamic> toJson() => {
        MoneyConstants.codeKey: code,
        MoneyConstants.valueKey: roundTo(value, decimalsFor(code)),
      };

  /// The object shape for [value] in [code], or null when [value] is null.
  static Map<String, dynamic>? jsonOf(
    num? value, [
    String code = MoneyConstants.defaultCurrency,
  ]) =>
      value == null ? null : Money.of(value, code).toJson();

  Money operator +(Money other) => Money(code, value + other.value);
  Money operator -(Money other) => Money(code, value - other.value);

  /// Display form with the currency symbol and the currency's decimal places
  /// (`₹1,250.00`, `¥1,250`, `KD 1.250`). Pass [decimalDigits] to override
  /// (e.g. 0 for the booking flow's whole-rupee fares).
  String format({int? decimalDigits, String? locale}) =>
      NumberFormat.simpleCurrency(
        locale: locale ?? MoneyConstants.displayLocale,
        name: code,
        decimalDigits: decimalDigits ?? decimalsFor(code),
      ).format(value);

  /// The value with the currency's decimal places and no symbol or grouping
  /// (`1250.00`, `1250` for JPY), for the app's `INR 1250.00` receipts.
  String get plainText => value.toStringAsFixed(decimalsFor(code));

  /// `INR 1250.00`: the code, then [plainText].
  String get codeText => '$code $plainText';

  /// Decimal places of [code] (INR/USD/AED 2, JPY 0, KWD/BHD/OMR 3).
  static int decimalsFor(String code) =>
      MoneyConstants.decimalsByCurrency[normalizeCode(code)] ??
      MoneyConstants.defaultDecimals;

  static String normalizeCode(String? code) {
    final c = code?.trim().toUpperCase() ?? '';
    return c.length == 3 ? c : MoneyConstants.defaultCurrency;
  }

  /// Half-up rounding to [decimals] places (away from zero on a tie). The
  /// tiny relative nudge absorbs binary representation error, so `150.005`
  /// (stored as 150.00499999...) rounds to 150.01 like the backend does.
  static num roundTo(num value, int decimals) {
    if (value is int) return value;
    final factor = _pow10(decimals);
    final scaled = value.abs() * factor * (1 + 1e-12);
    final rounded = (scaled + 0.5).floorToDouble() / factor;
    return value < 0 ? -rounded : rounded;
  }

  static num _pow10(int n) {
    var r = 1;
    for (var i = 0; i < n; i++) {
      r *= 10;
    }
    return r;
  }

  static num? _readNum(Object? raw) {
    if (raw is num) return raw;
    if (raw is String) {
      final s = raw.trim();
      return s.isEmpty ? null : num.tryParse(s);
    }
    return null;
  }

  @override
  bool operator ==(Object other) =>
      other is Money && other.code == code && other.value == value;

  @override
  int get hashCode => Object.hash(code, value);

  @override
  String toString() => '$code $value';
}
