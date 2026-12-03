/// Fixed values for [Money]: the wire keys, the currency the legacy (bare
/// number / string) amount shape is read in, and decimals per currency.
class MoneyConstants {
  MoneyConstants._();

  static const String codeKey = 'code';
  static const String valueKey = 'value';

  /// Currency of amounts sent by a backend not yet switched to the object.
  static const String defaultCurrency = 'INR';

  /// Locale used for digit grouping and the currency symbol.
  static const String displayLocale = 'en_IN';

  static const int defaultDecimals = 2;

  static const Map<String, int> decimalsByCurrency = {
    'INR': 2,
    'USD': 2,
    'EUR': 2,
    'GBP': 2,
    'AED': 2,
    'SAR': 2,
    'JPY': 0,
    'KRW': 0,
    'KWD': 3,
    'BHD': 3,
    'OMR': 3,
  };
}
