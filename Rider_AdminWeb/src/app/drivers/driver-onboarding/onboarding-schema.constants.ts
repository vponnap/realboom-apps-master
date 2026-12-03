/** Onboarding type code authored in Onboarding Forms for drivers. */
export const ONBOARDING_TYPE_DRIVER = 'DRIVER';

/** Mirrors Rider_OnboardingService's built-in EMAIL pattern (PHONE is checked with rouPhoneValidator), so a bad value is caught on its own step. */
export const ONBOARDING_EMAIL_PATTERN = /^[\w.+-]+@[\w-]+\.[a-zA-Z]{2,}$/;

/** File types and size accepted for DOCUMENT fields (the same set the driver app sends). */
export const ONBOARDING_DOCUMENT_ACCEPT = 'image/jpeg,image/png,image/webp,application/pdf';
export const ONBOARDING_DOCUMENT_TYPES: ReadonlySet<string> = new Set([
  'image/jpeg',
  'image/png',
  'image/webp',
  'application/pdf',
]);
/** The accepted formats as shown in the drop area hint (format names, not translated). */
export const ONBOARDING_DOCUMENT_HINTS = 'JPG, PNG, WebP, PDF';
export const ONBOARDING_DOCUMENT_MAX_MB = 10;
export const ONBOARDING_DOCUMENT_MAX_BYTES = ONBOARDING_DOCUMENT_MAX_MB * 1024 * 1024;

/** Value the review step shows for an unanswered field. */
export const ONBOARDING_NO_ANSWER = '—';

/** Translation key per validation failure; the page fills `{{min}}` / `{{max}}` where the key has them. */
export const ONBOARDING_ERROR_KEYS = {
  required: 'adminDrivers.onboardingForm.errors.required',
  phone: 'adminDrivers.onboardingForm.errors.phone',
  email: 'adminDrivers.onboardingForm.errors.email',
  pattern: 'adminDrivers.onboardingForm.errors.invalid',
  min: 'adminDrivers.onboardingForm.errors.min',
  max: 'adminDrivers.onboardingForm.errors.max',
  minlength: 'adminDrivers.onboardingForm.errors.minLength',
  maxlength: 'adminDrivers.onboardingForm.errors.maxLength',
} as const;
