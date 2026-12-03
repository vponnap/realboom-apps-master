/// Client-side mirrors of Rider_OnboardingService's built-in PHONE/EMAIL patterns
/// (OnboardingSubmissionService#EMAIL_PATTERN / #PHONE_PATTERN), so a bad value is caught on the
/// step where it's typed instead of only after the final submit. A field's own `pattern`, when
/// the admin sets one, overrides these -- same precedence as the server.
const String kOnboardingEmailPattern = r'^[\w.+-]+@[\w-]+\.[a-zA-Z]{2,}$';
/// Server-side shape check; the app validates PHONE fields per country with the phone library
/// (PhoneNumbers) and only falls back to an admin-set `pattern` when one exists.
const String kOnboardingPhonePattern = r'^\+[1-9]\d{6,14}$';

const String kOnboardingEmailError = 'Enter a valid email address.';
const String kOnboardingPhoneError = 'Enter a valid phone number for the selected country.';
const String kOnboardingPhoneHint = '+919876543210';

/// Onboarding type code of driver registration (an admin-published DRIVER schema on the backend).
const String kDriverOnboardingType = 'DRIVER';

/// Wire names of the "Where will you drive?" step (organization and franchise of a new driver).
class DriveLocationApi {
  const DriveLocationApi._();

  /// The application whose self-signup organizations are listed (UAM application code).
  static const String applicationCode = 'BESTRIDE_RIDER_APP';
  static const String applicationCodeParam = 'applicationCode';
  static const String organizationCodeParam = 'organizationCode';

  /// Query parameter of `GET /{type}/active-schema`: the chosen city's name.
  static const String cityParam = 'city';

  /// UAM's envelope field holding the organization list.
  static const String uamListField = 'responseObject';

  /// Body fields of `POST /{type}/submissions`.
  static const String userIdField = 'userId';
  static const String organizationCodeField = 'organizationCode';
  static const String franchiseIdField = 'franchiseId';
}
