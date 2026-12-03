import 'package:phone_numbers_parser/metadata.dart' show metadataByIsoCode;
import 'package:phone_numbers_parser/phone_numbers_parser.dart';

import 'phone_constants.dart';
import 'phone_country_names.dart';

/// One selectable country: ISO code, display name and dial code (`+91`).
class PhoneCountry {
  const PhoneCountry({required this.isoCode, required this.name, required this.dialCode});

  /// ISO 3166-1 alpha-2, e.g. `IN`.
  final String isoCode;
  final String name;

  /// Dial code including the plus sign, e.g. `+91`.
  final String dialCode;

  /// Same as [dialCode]; kept for call sites written against the old picker.
  String get code => dialCode;

  /// Flag emoji built from the ISO code (two regional-indicator symbols).
  String get flagEmoji {
    if (isoCode.length != 2) return '\u{1F310}';
    const base = 0x1F1E6 - 0x41;
    final up = isoCode.toUpperCase().codeUnits;
    return String.fromCharCodes([base + up[0], base + up[1]]);
  }

  @override
  bool operator ==(Object other) => other is PhoneCountry && other.isoCode == isoCode;

  @override
  int get hashCode => isoCode.hashCode;
}

/// A phone value split for display: country + national digits.
class SplitPhone {
  const SplitPhone(this.country, this.national);
  final PhoneCountry country;
  final String national;
}

/// Parsing, validation and splitting of phone numbers for any country, backed
/// by Google's libphonenumber metadata (via `phone_numbers_parser`).
/// All values leaving the app are E.164 (`+919876543210`).
abstract final class PhoneNumbers {
  static final Map<String, PhoneCountry> _byIso = _buildCountries();

  /// Every country, sorted by name.
  static final List<PhoneCountry> countries = (_byIso.values.toList()
    ..sort((a, b) => a.name.compareTo(b.name)));

  static final PhoneCountry defaultCountry = _byIso[kDefaultPhoneIso]!;

  static Map<String, PhoneCountry> _buildCountries() {
    final map = <String, PhoneCountry>{};
    for (final iso in IsoCode.values) {
      final meta = metadataByIsoCode[iso];
      if (meta == null) continue;
      map[iso.name] = PhoneCountry(
        isoCode: iso.name,
        name: kPhoneCountryNames[iso.name] ?? iso.name,
        dialCode: '+${meta.countryCode}',
      );
    }
    return map;
  }

  static PhoneCountry? countryByIso(String iso) => _byIso[iso.toUpperCase()];

  static String digitsOnly(String s) => s.replaceAll(RegExp(r'\D'), '');

  static IsoCode? _iso(String iso) {
    for (final c in IsoCode.values) {
      if (c.name == iso.toUpperCase()) return c;
    }
    return null;
  }

  /// Parses [raw] (E.164, `00`-prefixed, or national digits) into a
  /// [PhoneNumber]. Without a country code the number is read in
  /// [defaultIso]. Returns null when it is not a valid number.
  static PhoneNumber? parse(String? raw, {String defaultIso = kDefaultPhoneIso}) {
    final text = (raw ?? '').trim();
    if (text.isEmpty) return null;
    final digits = digitsOnly(text);
    if (digits.isEmpty) return null;
    final iso = _iso(defaultIso);
    final attempts = <PhoneNumber Function()>[
      if (text.startsWith('+')) () => PhoneNumber.parse('+$digits'),
      if (text.startsWith('00') && digits.length > 2) () => PhoneNumber.parse('+${digits.substring(2)}'),
      if (!text.startsWith('+') && iso != null) () => PhoneNumber.parse(digits, destinationCountry: iso),
      // "919876543210" style: country code typed without the plus sign.
      if (!text.startsWith('+')) () => PhoneNumber.parse('+$digits'),
    ];
    for (final attempt in attempts) {
      try {
        final parsed = attempt();
        if (parsed.isValid()) return parsed;
      } catch (_) {
        // Unparseable input: try the next interpretation.
      }
    }
    return null;
  }

  /// E.164 form of [raw] when it is a valid number, otherwise null.
  static String? toE164(String? raw, {String defaultIso = kDefaultPhoneIso}) =>
      parse(raw, defaultIso: defaultIso)?.international;

  /// Whether [raw] is a valid number (any country).
  static bool isValid(String? raw, {String defaultIso = kDefaultPhoneIso}) =>
      parse(raw, defaultIso: defaultIso) != null;

  /// Parses the FULL international number (dial code of [country] + typed
  /// national digits) with no country restriction, so any country sharing the
  /// dial code is accepted (+44 7911... is Guernsey whichever of GB/GG is
  /// selected). A single trunk-prefix 0 is tolerated. Null when invalid.
  static PhoneNumber? _parseNational(PhoneCountry country, String national) {
    var digits = digitsOnly(national);
    if (digits.isEmpty) return null;
    final dial = country.dialCode.substring(1);
    for (final d in [digits, if (digits.startsWith('0')) digits.substring(1)]) {
      try {
        final parsed = PhoneNumber.parse('+$dial$d');
        if (parsed.countryCode == dial && parsed.isValid()) return parsed;
      } catch (_) {
        // try next interpretation
      }
    }
    return null;
  }

  /// E.164 for [national] digits typed under [country], or null if invalid.
  static String? nationalToE164(PhoneCountry country, String national) =>
      _parseNational(country, national)?.international;

  /// The country the typed number actually belongs to when [country] shares
  /// its dial code with others (GB/GG/JE/IM, US/CA...); otherwise [country].
  static PhoneCountry resolveCountry(PhoneCountry country, String national) {
    final parsed = _parseNational(country, national);
    return (parsed == null ? null : _byIso[parsed.isoCode.name]) ?? country;
  }

  static bool isValidNational(PhoneCountry country, String national) =>
      nationalToE164(country, national) != null;

  /// Best-effort E.164 for a value still being typed or invalid: dial code +
  /// digits. Lets validators report the error instead of dropping input.
  static String joinLoose(PhoneCountry country, String national) {
    final digits = digitsOnly(national);
    return digits.isEmpty ? '' : '${country.dialCode}$digits';
  }

  /// Splits [raw] into country + national digits for prefill. Handles E.164,
  /// `00...`, bare national numbers (read in [defaultIso]) and numbers whose
  /// country code is recognisable but whose digits are not (yet) valid.
  static SplitPhone? split(String? raw, {String defaultIso = kDefaultPhoneIso}) {
    final text = (raw ?? '').trim();
    final digits = digitsOnly(text);
    if (digits.isEmpty) return null;
    final fallback = _byIso[defaultIso.toUpperCase()] ?? defaultCountry;

    final parsed = parse(text, defaultIso: defaultIso);
    if (parsed != null) {
      final country = _byIso[parsed.isoCode.name] ?? fallback;
      return SplitPhone(country, parsed.nsn);
    }
    if (text.startsWith('+') || text.startsWith('00')) {
      final intl = text.startsWith('+') ? digits : digits.substring(2);
      // Longest dial-code prefix (country codes are 1-3 digits).
      for (var len = 3; len >= 1; len--) {
        if (intl.length <= len) continue;
        final match = _countryWithDialCode('+${intl.substring(0, len)}');
        if (match != null) return SplitPhone(match, intl.substring(len));
      }
    }
    return SplitPhone(fallback, digits);
  }

  /// Splits any API shape: a String (`9876543210`, `+919876543210`), or a Map
  /// `{countryCode: '+91' | 91, number: '9876543210'}`.
  static SplitPhone? splitValue(Object? value, {String defaultIso = kDefaultPhoneIso}) {
    if (value == null) return null;
    if (value is Map) {
      Object? pick(List<String> keys) {
        for (final k in keys) {
          if (value[k] != null) return value[k];
        }
        return null;
      }

      final number = pick(kPhoneJsonNumberKeys)?.toString() ?? '';
      final cc = digitsOnly(pick(kPhoneJsonCountryKeys)?.toString() ?? '');
      if (cc.isEmpty) return split(number, defaultIso: defaultIso);
      return split('+$cc${digitsOnly(number)}', defaultIso: defaultIso);
    }
    return split(value.toString(), defaultIso: defaultIso);
  }

  static PhoneCountry? _countryWithDialCode(String dial) {
    // Prefer the main country of the dial code (e.g. US for +1).
    for (final entry in metadataByIsoCode.entries) {
      if ('+${entry.value.countryCode}' == dial && entry.value.isMainCountryForDialCode) {
        return _byIso[entry.key.name];
      }
    }
    for (final c in countries) {
      if (c.dialCode == dial) return c;
    }
    return null;
  }
}
