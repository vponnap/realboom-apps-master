import 'dart:convert';

import 'package:intl/intl.dart';

import 'money_constants.dart';

/// A money amount as every RealBoom API sends it: `{ "code": "INR", "value": 150.00 }`.
///
/// [fromJson] also reads the legacy shape (a bare number or numeric string) in [MoneyConstants.defaultCode], so the
/// app keeps working against a backend that has not switched yet. [toJson] always writes the object.
class Money {
  const Money({required this.code, required this.value});

  /// ISO 4217 code, upper case.
  final String code;

  /// The amount, rounded to the currency's decimal places by the server.
  final num value;

  /// A zero amount in [code] (defaults to [MoneyConstants.defaultCode]).
  const Money.zero([this.code = MoneyConstants.defaultCode]) : value = 0;

  /// [value] in [code], with the code normalised; [code] defaults to [MoneyConstants.defaultCode].
  factory Money.of(num value, [String? code]) => Money(code: normalizeCode(code), value: value);

  /// Reads the object `{code, value}` (value a number or numeric string), a bare number, a numeric string, or a JSON
  /// text of the object (push data carries only strings). A legacy number is read in [defaultCode]. Null for null,
  /// blank, unreadable input or an object without a value.
  static Money? fromJson(Object? json, {String? defaultCode}) {
    if (json == null) return null;
    if (json is Money) return json;
    if (json is num) return Money(code: normalizeCode(defaultCode), value: json);
    if (json is Map) {
      final value = _number(json[MoneyConstants.valueKey]);
      if (value == null) return null;
      final code = json[MoneyConstants.codeKey]?.toString();
      return Money(code: normalizeCode(code == null || code.trim().isEmpty ? defaultCode : code), value: value);
    }
    final text = json.toString().trim();
    if (text.isEmpty) return null;
    if (text.startsWith('{')) {
      try {
        return fromJson(jsonDecode(text), defaultCode: defaultCode);
      } on FormatException {
        return null;
      }
    }
    final value = num.tryParse(text);
    return value == null ? null : Money(code: normalizeCode(defaultCode), value: value);
  }

  /// The wire shape: `{ "code": ..., "value": ... }` with the value rounded to the currency's decimals.
  Map<String, dynamic> toJson() => {
        MoneyConstants.codeKey: code,
        MoneyConstants.valueKey: num.parse(value.toStringAsFixed(decimals)),
      };

  /// The amount as a double, for arithmetic and comparisons.
  double get amount => value.toDouble();

  bool get isPositive => value > 0;

  /// Decimal places of this currency.
  int get decimals => decimalsFor(code);

  /// This amount formatted with the currency symbol and its decimal places (e.g. `₹1,250.00`); pass
  /// [decimalDigits] for a compact display (e.g. 0 for whole units in a tile).
  String format({int? decimalDigits}) => formatValue(value, code, decimalDigits: decimalDigits);

  /// The same currency with [other] added (its value read in this currency).
  Money operator +(Money? other) => Money(code: code, value: value + (other?.value ?? 0));

  Money operator -(Money? other) => Money(code: code, value: value - (other?.value ?? 0));

  /// The same currency with another [newValue].
  Money withValue(num newValue) => Money(code: code, value: newValue);

  /// Upper-case ISO code; [MoneyConstants.defaultCode] when blank.
  static String normalizeCode(String? code) {
    final trimmed = code?.trim().toUpperCase();
    return trimmed == null || trimmed.isEmpty ? MoneyConstants.defaultCode : trimmed;
  }

  /// Decimal places of [code] (INR/USD/AED 2, JPY 0, KWD/BHD/OMR 3).
  static int decimalsFor(String? code) =>
      MoneyConstants.decimalsByCode[normalizeCode(code)] ?? MoneyConstants.defaultDecimals;

  /// Formats a plain [value] in [code] (for totals computed on screen).
  static String formatValue(num value, String? code, {int? decimalDigits}) {
    final normalized = normalizeCode(code);
    final format = NumberFormat.simpleCurrency(
      locale: MoneyConstants.formatLocale,
      name: normalized,
      decimalDigits: decimalDigits ?? decimalsFor(normalized),
    );
    return format.format(value);
  }

  /// The display symbol of [code] (e.g. `₹` for INR).
  static String symbolFor(String? code) =>
      NumberFormat.simpleCurrency(locale: MoneyConstants.formatLocale, name: normalizeCode(code)).currencySymbol;

  /// Formats [money], or a zero in [MoneyConstants.defaultCode] when it is null.
  static String formatOrZero(Money? money, {int? decimalDigits}) =>
      (money ?? const Money.zero()).format(decimalDigits: decimalDigits);

  static num? _number(Object? raw) {
    if (raw is num) return raw;
    if (raw == null) return null;
    return num.tryParse(raw.toString().trim());
  }

  @override
  bool operator ==(Object other) => other is Money && other.code == code && other.value == value;

  @override
  int get hashCode => Object.hash(code, value);

  @override
  String toString() => '$code $value';
}
