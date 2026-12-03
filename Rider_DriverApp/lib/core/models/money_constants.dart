/// Fixed values of the money wire shape (`{ "code": "INR", "value": 150.00 }`) and its display.
class MoneyConstants {
  const MoneyConstants._();

  static const String codeKey = 'code';
  static const String valueKey = 'value';

  /// Currency a legacy bare number is read in (the platform's default currency).
  static const String defaultCode = 'INR';

  /// Decimal places when a currency is not listed below.
  static const int defaultDecimals = 2;

  /// ISO 4217 minor units of the currencies whose decimals differ from 2, plus the common ones.
  static const Map<String, int> decimalsByCode = {
    'INR': 2,
    'USD': 2,
    'AED': 2,
    'EUR': 2,
    'GBP': 2,
    'JPY': 0,
    'KRW': 0,
    'KWD': 3,
    'BHD': 3,
    'OMR': 3,
  };

  /// Locale for grouping digits in amounts (Indian lakh/crore grouping, as the screens already used).
  static const String formatLocale = 'en_IN';
}
