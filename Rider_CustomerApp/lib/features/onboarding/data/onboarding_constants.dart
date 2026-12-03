/// Client-side mirror of Rider_OnboardingService's built-in EMAIL pattern
/// (OnboardingSubmissionService#EMAIL_PATTERN). PHONE has no regex here: it is validated by the
/// shared phone layer (core/phone_numbers.dart, any country) and submitted as E.164. So a bad value is caught on the
/// step where it's typed instead of only after the final submit. A field's own `pattern`, when
/// the admin sets one, overrides these -- same precedence as the server.
const String kOnboardingEmailPattern = r'^[\w.+-]+@[\w-]+\.[a-zA-Z]{2,}$';

const String kOnboardingEmailError = 'Enter a valid email address.';
const String kOnboardingPhoneError = 'Enter a valid phone number for the selected country.';
