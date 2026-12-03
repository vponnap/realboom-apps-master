import 'package:phone_numbers_parser/metadata.dart' show metadataByIsoCode;
import 'package:phone_numbers_parser/phone_numbers_parser.dart';

import 'phone_constants.dart';

/// A country the user can pick for a phone number.
class PhoneCountry {
  const PhoneCountry({
    required this.isoCode,
    required this.name,
    required this.dialCode,
  });

  /// ISO 3166-1 alpha-2 code, e.g. `IN`.
  final IsoCode isoCode;

  /// English display name.
  final String name;

  /// Calling code without the plus sign, e.g. `91`.
  final String dialCode;

  /// Calling code with the plus sign, e.g. `+91`. Kept as `code` for the
  /// call sites that used the old hand-written country list.
  String get code => '+$dialCode';

  /// Flag emoji built from the ISO code (regional indicator symbols).
  String get flagEmoji {
    final iso = isoCode.name;
    if (iso.length != 2) return kUnknownFlagEmoji;
    const base = 0x1F1E6 - 0x41;
    return String.fromCharCodes(iso.codeUnits.map((c) => base + c));
  }

  @override
  bool operator ==(Object other) =>
      other is PhoneCountry && other.isoCode == isoCode;

  @override
  int get hashCode => isoCode.hashCode;

  @override
  String toString() => 'PhoneCountry(${isoCode.name} $code)';
}

/// A phone value split for display: the country and the national digits.
class PhoneParts {
  const PhoneParts(this.country, this.national);

  final PhoneCountry country;

  /// National significant digits only (no country code, no separators).
  final String national;

  /// `country code + national` with no validity check.
  String get e164 => '+${country.dialCode}$national';
}

/// Single place for phone parsing, validation and E.164 normalisation,
/// backed by Google's libphonenumber metadata via `phone_numbers_parser`.
///
/// Values leave the app as E.164 (`+919876543210`). Old bare 10-digit Indian
/// numbers are read in the default country.
abstract final class PhoneNumbers {
  /// Every country in the metadata, sorted by name.
  static final List<PhoneCountry> countries = _buildCountries();

  static final Map<IsoCode, PhoneCountry> _byIso = {
    for (final c in countries) c.isoCode: c,
  };

  /// The default country (India).
  static PhoneCountry get defaultCountry =>
      _byIso[IsoCode.values.byName(kDefaultPhoneCountryIso)]!;

  static List<PhoneCountry> _buildCountries() {
    final list = <PhoneCountry>[
      for (final m in metadataByIsoCode.values)
        PhoneCountry(
          isoCode: m.isoCode,
          name: kPhoneCountryNames[m.isoCode.name] ?? m.isoCode.name,
          dialCode: m.countryCode,
        ),
    ];
    list.sort((a, b) => a.name.compareTo(b.name));
    return List.unmodifiable(list);
  }

  /// The country for [isoCode] (case-insensitive), or null.
  static PhoneCountry? countryByIso(String? isoCode) {
    if (isoCode == null || isoCode.isEmpty) return null;
    for (final c in countries) {
      if (c.isoCode.name.toLowerCase() == isoCode.toLowerCase()) return c;
    }
    return null;
  }

  /// Countries whose name, ISO code or dial code matches [query].
  static List<PhoneCountry> search(String query) {
    final q = query.trim().toLowerCase().replaceFirst(RegExp(r'^\+'), '');
    if (q.isEmpty) return countries;
    return countries.where((c) {
      return c.name.toLowerCase().contains(q) ||
          c.isoCode.name.toLowerCase() == q ||
          c.dialCode.startsWith(q);
    }).toList();
  }

  /// Removes everything but digits and a single leading '+'.
  static String clean(String? raw) {
    final trimmed = (raw ?? '').trim();
    if (trimmed.isEmpty) return '';
    final digits = trimmed.replaceAll(RegExp(r'[^0-9]'), '');
    return trimmed.startsWith('+') ? '+$digits' : digits;
  }

  static PhoneNumber? _tryParse(String input, {IsoCode? caller}) {
    try {
      return PhoneNumber.parse(input, callerCountry: caller);
    } on Exception {
      return null;
    }
  }

  static String _toE164(PhoneNumber p) => '+${p.countryCode}${p.nsn}';

  /// Normalises [raw] to E.164, or returns null when it is not a valid number.
  ///
  /// - `+…` is read as international.
  /// - Digits only are read as a national number of [country] (default
  ///   India), so an old bare `9876543210` becomes `+919876543210`.
  /// - When [allowDialCodePrefix] is set, digits that are not valid nationally
  ///   but are valid with a leading '+' (e.g. `919876543210`) are accepted.
  static String? normalize(
    String? raw, {
    PhoneCountry? country,
    bool allowDialCodePrefix = true,
  }) {
    final cleaned = clean(raw);
    if (cleaned.isEmpty || cleaned == '+') return null;
    final home = country ?? defaultCountry;

    if (cleaned.startsWith('+')) {
      final p = _tryParse(cleaned);
      return (p != null && p.isValid()) ? _toE164(p) : null;
    }

    final national = _tryParse(cleaned, caller: home.isoCode);
    if (national != null && national.isValid()) return _toE164(national);

    if (allowDialCodePrefix) {
      final intl = _tryParse('+$cleaned');
      if (intl != null && intl.isValid()) return _toE164(intl);
    }
    return null;
  }

  /// Whether [raw] is a valid number (see [normalize]).
  static bool isValid(
    String? raw, {
    PhoneCountry? country,
    bool allowDialCodePrefix = true,
  }) =>
      normalize(raw,
          country: country, allowDialCodePrefix: allowDialCodePrefix) !=
      null;

  /// Validates digits typed in a field whose country is already chosen.
  static bool isValidNational(PhoneCountry country, String? national) =>
      normalize(national, country: country, allowDialCodePrefix: false) !=
      null;

  /// Builds the E.164 value from a chosen [country] and typed [national]
  /// digits. Returns the validated, canonical form when valid (e.g. drops a
  /// national trunk '0'), otherwise a best-effort `+<code><digits>`.
  static String compose(PhoneCountry country, String? national) {
    final valid = normalize(national, country: country, allowDialCodePrefix: false);
    if (valid != null) return valid;
    final digits = clean(national).replaceAll('+', '');
    return '+${country.dialCode}$digits';
  }

  /// Splits [raw] into country and national digits for prefilling a field.
  ///
  /// Handles E.164 (`+919876543210`), `91…` without plus, bare national
  /// digits (read in [fallbackCountry], default India) and values that are
  /// not valid numbers (kept as typed). Returns null for empty input.
  static PhoneParts? split(String? raw, {PhoneCountry? fallbackCountry}) {
    final cleaned = clean(raw);
    if (cleaned.isEmpty || cleaned == '+') return null;
    final home = fallbackCountry ?? defaultCountry;

    final valid = normalize(cleaned, country: home);
    if (valid != null) {
      final p = _tryParse(valid);
      if (p != null) {
        final c = _byIso[p.isoCode];
        if (c != null) return PhoneParts(c, p.nsn);
      }
    }

    if (cleaned.startsWith('+')) {
      final p = _tryParse(cleaned);
      final c = p == null ? null : _byIso[p.isoCode];
      if (p != null && c != null) return PhoneParts(c, p.nsn);
      return PhoneParts(home, cleaned.substring(1));
    }
    return PhoneParts(home, cleaned);
  }

  /// A readable form for display, e.g. `+91 98765 43210`; falls back to the
  /// input when it cannot be parsed.
  static String display(String? raw) {
    final e164 = normalize(raw);
    if (e164 == null) return (raw ?? '').trim();
    final p = _tryParse(e164);
    if (p == null) return e164;
    return '+${p.countryCode} ${p.formatNsn(format: NsnFormat.international)}';
  }
}
