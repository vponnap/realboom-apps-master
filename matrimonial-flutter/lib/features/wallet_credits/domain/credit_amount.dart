import '../../../core/money/money.dart';

/// Display helpers for wallet amounts. The service now sends [Money]
/// (`{code, value}`, value rounded to the currency's decimals); [formatMoney]
/// renders it with Indian digit grouping. The string helpers below inspect and
/// re-group the digits of a decimal string without rounding.
class CreditAmount {
  CreditAmount._();

  static final RegExp _decimal = RegExp(r'^([+-]?)(\d*)(?:\.(\d*))?$');

  /// Normalises a raw JSON amount to its string form without changing its
  /// value. A string is kept verbatim (trimmed); a number (a non-conforming
  /// backend) uses its own `toString`; null or blank becomes `"0.00"`.
  static String fromJson(Object? raw) {
    if (raw == null) return '0.00';
    final s = raw.toString().trim();
    return s.isEmpty ? '0.00' : s;
  }

  /// Same as [fromJson] but keeps null (for optional amounts).
  static String? fromJsonOrNull(Object? raw) =>
      raw == null ? null : fromJson(raw);

  /// True when [amount] is a well-formed decimal greater than zero.
  static bool isPositive(String amount) {
    final m = _decimal.firstMatch(amount.trim());
    if (m == null) return false;
    if (m.group(1) == '-') return false;
    final digits = '${m.group(2) ?? ''}${m.group(3) ?? ''}';
    return digits.contains(RegExp('[1-9]'));
  }

  /// True when [amount] is a well-formed decimal equal to zero.
  static bool isZero(String amount) {
    final m = _decimal.firstMatch(amount.trim());
    if (m == null) return false;
    final digits = '${m.group(2) ?? ''}${m.group(3) ?? ''}';
    return !digits.contains(RegExp('[1-9]'));
  }

  /// Whole credits in [amount] (fraction truncated, never rounded), parsed
  /// from the digits as a [BigInt]; null when it is not a plain decimal. For
  /// compact badges only — full amounts are shown with [format].
  static BigInt? wholeUnits(String amount) {
    final m = _decimal.firstMatch(amount.trim());
    if (m == null) return null;
    final integer = m.group(2) ?? '';
    final value = integer.isEmpty ? BigInt.zero : BigInt.parse(integer);
    return m.group(1) == '-' ? -value : value;
  }

  /// Display form with Indian digit grouping and at least two decimals:
  /// `"100000.5"` -> `"1,00,000.50"`. Never rounds: extra decimals are kept.
  /// A value that is not a plain decimal is returned unchanged. The sign is
  /// dropped when [unsigned] is true (callers then add their own +/−).
  static String format(String amount, {bool unsigned = false}) {
    final trimmed = amount.trim();
    final m = _decimal.firstMatch(trimmed);
    if (m == null ||
        ((m.group(2) ?? '').isEmpty && (m.group(3) ?? '').isEmpty)) {
      return trimmed;
    }
    final sign = unsigned || m.group(1) != '-' || isZero(trimmed) ? '' : '-';
    var integer = (m.group(2) ?? '').replaceFirst(RegExp(r'^0+(?=\d)'), '');
    if (integer.isEmpty) integer = '0';
    var fraction = m.group(3) ?? '';
    if (fraction.length < 2) fraction = fraction.padRight(2, '0');
    return '$sign${_groupIndian(integer)}.$fraction';
  }

  /// [amount] as its plain decimal text with the currency's decimal places
  /// (`Money('INR', 10000.1)` -> `"10000.10"`).
  static String text(Money amount) =>
      amount.value.toStringAsFixed(Money.decimalsFor(amount.code));

  /// Display form of a [Money] amount, same grouping as [format]:
  /// `Money('INR', 100000.5)` -> `"1,00,000.50"`.
  /// A currency without minor units (JPY) shows no decimals.
  static String formatMoney(Money amount, {bool unsigned = false}) {
    final formatted = format(text(amount), unsigned: unsigned);
    if (Money.decimalsFor(amount.code) > 0) return formatted;
    final dot = formatted.lastIndexOf('.');
    return dot < 0 ? formatted : formatted.substring(0, dot);
  }

  static String _groupIndian(String digits) {
    if (digits.length <= 3) return digits;
    final last3 = digits.substring(digits.length - 3);
    var rest = digits.substring(0, digits.length - 3);
    final groups = <String>[];
    while (rest.length > 2) {
      groups.insert(0, rest.substring(rest.length - 2));
      rest = rest.substring(0, rest.length - 2);
    }
    if (rest.isNotEmpty) groups.insert(0, rest);
    return '${groups.join(',')},$last3';
  }
}
