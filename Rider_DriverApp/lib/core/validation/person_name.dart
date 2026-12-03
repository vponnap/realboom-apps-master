/// The person-name rule shared with the backend (Rider_UAM register, Rider_DispatchService driver profile and
/// Rider_OnboardingService): Unicode letters (Indian scripts included, with their combining marks), spaces, '.',
/// apostrophe and hyphen; starts with a letter; 2 to 80 characters once trimmed.
class PersonNameRule {
  const PersonNameRule._();

  static const String pattern = r"^[\p{L}\p{M}][\p{L}\p{M} .'’-]*$";
  static final RegExp _regExp = RegExp(pattern, unicode: true);

  static const int minLength = 2;
  static const int maxLength = 80;

  static const String invalidMessage = "Name may contain only letters, spaces, '.', apostrophe and hyphen.";
  static const String lengthMessage = 'Name must be between 2 and 80 characters.';
  static const String requiredMessage = 'Name is required.';

  /// Onboarding field keys that hold a person's name and get this rule when the form sets no pattern of its own.
  static const Set<String> onboardingFieldKeys = {'fullName', 'name', 'accountHolderName'};

  static bool isValid(String value) => _regExp.hasMatch(value.trim());

  /// Null when [value] is a valid name, else the message to show.
  static String? validate(String? value, {bool required = true}) {
    final text = value?.trim() ?? '';
    if (text.isEmpty) return required ? requiredMessage : null;
    if (text.length < minLength || text.length > maxLength) return lengthMessage;
    return isValid(text) ? null : invalidMessage;
  }
}

/// Minimum driver age, mirroring the backend default (Rider_DispatchService `dispatch.driver.min-age-years`,
/// Rider_OnboardingService `onboarding.driver.min-age-years`): no driver-onboarding setting exists in Config.
class DriverAgeRule {
  const DriverAgeRule._();

  static const int minAgeYears = 18;
  static const String dateOfBirthFieldKey = 'dateOfBirth';
  static const String tooYoungMessage = 'You must be at least 18 years old to register as a driver.';

  /// The latest date of birth allowed on [today] (that day [minAgeYears] years ago; 28 Feb for a 29 Feb birthday).
  static DateTime latestBirthDate(DateTime today) {
    final year = today.year - minAgeYears;
    final lastDay = DateTime(year, today.month + 1, 0).day;
    return DateTime(year, today.month, today.day > lastDay ? lastDay : today.day);
  }

  /// A stored yyyy-MM-dd date of birth as dd-MM-yyyy (a calendar date: no time zone applies). Null when absent or
  /// unreadable.
  static String? display(String? isoDate) {
    final parsed = parse(isoDate);
    if (parsed == null) return null;
    String two(int v) => v.toString().padLeft(2, '0');
    return '${two(parsed.day)}-${two(parsed.month)}-${parsed.year.toString().padLeft(4, '0')}';
  }

  /// yyyy-MM-dd to a date (no time zone involved).
  static DateTime? parse(String? isoDate) {
    final match = RegExp(r'^(\d{4})-(\d{2})-(\d{2})').firstMatch(isoDate?.trim() ?? '');
    if (match == null) return null;
    return DateTime(int.parse(match.group(1)!), int.parse(match.group(2)!), int.parse(match.group(3)!));
  }

  /// A date as yyyy-MM-dd, the form the backend stores.
  static String toIso(DateTime date) =>
      '${date.year.toString().padLeft(4, '0')}-${date.month.toString().padLeft(2, '0')}-${date.day.toString().padLeft(2, '0')}';

  static bool isOldEnough(DateTime birthDate, DateTime today) {
    final dob = DateTime(birthDate.year, birthDate.month, birthDate.day);
    return !dob.isAfter(latestBirthDate(today));
  }
}
