/// Fixed values for the phone-number layer. Never changes at runtime.
library;

/// ISO 3166-1 alpha-2 code of the country used when a number has no country
/// code of its own (a bare 10-digit Indian number saved before E.164).
const String kDefaultPhoneIso = 'IN';

/// E.164 allows at most 15 digits including the country code; no national
/// number can be longer, so this is only an input guard, not a validation.
const int kPhoneMaxInputDigits = 15;

/// Placeholder shown in phone inputs (example only, never validated).
const String kPhoneInputHint = 'Enter mobile number';

/// Shown when the digits are not a valid number for the selected country.
const String kPhoneInvalidMessage = 'Enter a valid mobile number for the selected country';

/// Shown when a required phone number is empty.
const String kPhoneRequiredMessage = 'Enter your mobile number';

/// Title and search hint of the country picker sheet.
const String kPhonePickerTitle = 'Select country';
const String kPhonePickerSearchHint = 'Search country or code';

/// JSON keys a backend may use for the `{countryCode, number}` shape.
const List<String> kPhoneJsonCountryKeys = ['countryCode', 'dialCode', 'country_code'];
const List<String> kPhoneJsonNumberKeys = ['number', 'phoneNumber', 'nationalNumber', 'phone'];
