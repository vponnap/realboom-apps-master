/** Onboarding type that carries a matrimony member's sign-up (Rider_OnboardingService). */
export const REGISTER_TYPE_CODE = 'MATRIMONY_MEMBER';

/** Onboarding call (below `gatewayUrl`) the form is built from and answered through. */
export const ONBOARDING_BASE_PATH = `/v1/onboarding/${REGISTER_TYPE_CODE}`;

/** Rider_UAM calls (below `uamApiUrl`) that prove the applicant owns the email before the account exists. Public. */
export const SELF_REGISTER_PATHS = {
  sendOtp: '/identity/auth/self-register/send-otp',
  verifyOtp: '/identity/auth/self-register/verify-otp',
} as const;

/** Answer keys the sign-up uses beyond the schema's own fields. */
export const ANSWER_KEYS = {
  email: 'email',
  verificationToken: 'emailVerificationToken',
  fullName: 'fullName',
} as const;

/** Routes of the sign-up (absolute, for navigation). */
export const REGISTER_PATHS = {
  form: '/register',
  verify: '/register/verify',
  done: '/register/done',
} as const;

/** Where the finished sign-up ended, which the last screen words differently. */
export type RegisterOutcome = 'ready' | 'signIn' | 'review' | 'checkEmail';

/** The outcomes the last screen can be opened with (anything else in the address is ignored). */
export const REGISTER_OUTCOMES: readonly RegisterOutcome[] = ['ready', 'signIn', 'review', 'checkEmail'];

/** Query parameter of the last screen that carries the outcome. */
export const OUTCOME_PARAM = 'outcome';

/** Submission states the applicant can be told about. */
export const SUBMISSION_APPROVED = 'APPROVED';
export const SUBMISSION_FAILED = 'ACCOUNT_CREATION_FAILED';
export const SUBMISSION_REJECTED = 'REJECTED';

/** What a valid mobile number looks like to the onboarding service: `+`, a non-zero digit, then 6 to 14 more digits. */
export const E164_PATTERN = /^\+[1-9]\d{6,14}$/;

/** Example shown in the mobile number message (a real-looking, non-routable number). */
export const PHONE_EXAMPLE = '+919876543210';

/** Field type of a mobile number in the published form. */
export const PHONE_FIELD_TYPE = 'PHONE';

/** Translation keys for what the server says is wrong with the submitted details (see `describeIssue`). */
export const REJECTION_KEYS = {
  required: 'customerApp.register.rejection.required',
  phone: 'customerApp.register.rejection.phone',
  email: 'customerApp.register.rejection.email',
  notPast: 'customerApp.register.rejection.notPast',
  tooYoung: 'customerApp.register.rejection.tooYoung',
  invalidDate: 'customerApp.register.rejection.invalidDate',
  invalidChoice: 'customerApp.register.rejection.invalidChoice',
  height: 'customerApp.register.rejection.height',
  other: 'customerApp.register.rejection.other',
} as const;

/** The rules the onboarding service names in a rejection, as it words them. */
export const REJECTION_RULES = {
  required: 'is required',
  phone: 'must be a valid phone number',
  email: 'must be a valid email address',
  notPast: 'must be in the past',
  invalidDate: 'must be a valid date (YYYY-MM-DD)',
  invalidChoice: 'is not a valid choice',
  height: 'must be a whole number from 50 to 272 cm',
  /** Starts the "younger than the minimum age" sentence, which ends with the age and "years". */
  tooYoungPrefix: 'means you are younger than the minimum age of ',
} as const;

/** The form field that holds the date of birth, which must be a past date and an adult's. */
export const DATE_OF_BIRTH_FIELD_KEY = 'dateOfBirth';

/** Youngest age (years) the form accepts when the server does not say otherwise; the server's own rule always wins. */
export const DEFAULT_MINIMUM_AGE_YEARS = 18;

/** Oldest age (years) the date picker offers. */
export const MAXIMUM_AGE_YEARS = 80;

/** The profile enum whose labels a select field of the form shows (`customerApp.profile.enums.<ENUM>.<CODE>`); other selects show their option as sent. */
export const SELECT_ENUM_BY_FIELD: Readonly<Record<string, string>> = {
  gender: 'Gender',
  maritalStatus: 'MaritalStatus',
  diet: 'Diet',
  bodyType: 'BodyType',
  familyType: 'FamilyType',
  familyValues: 'FamilyValues',
  createdBy: 'CreatedBy',
};

/** The range the server accepts for a height, as it words it in a rejection. */
export const HEIGHT_RANGE_CM = { min: 50, max: 272 } as const;

export { ADD_PHOTO_PATH, ADD_PHOTO_QUERY } from '../../core/constants/self-registration.constants';

/** Seconds before another email code may be asked for when UAM does not say. */
export const REGISTER_RESEND_SECONDS = 30;

/** Stable error codes the sign-up services answer with (the screens turn them into words). */
export const REGISTER_ERROR_CODES = {
  disabled: 'SELF_REGISTRATION_DISABLED',
  notVerified: 'EMAIL_NOT_VERIFIED',
  otpInvalid: 'OTP_INVALID',
  otpExpired: 'OTP_EXPIRED',
  otpRateLimited: 'OTP_RATE_LIMITED',
  organizationUnavailable: 'ORGANIZATION_NOT_AVAILABLE',
  botCheckFailed: 'BOT_CHECK_FAILED',
  emailNotAllowed: 'EMAIL_NOT_ALLOWED',
} as const;

/** Translation key of the message for each error code, and the fallback for anything else. */
export const REGISTER_ERROR_KEYS: Readonly<Record<string, string>> = {
  [REGISTER_ERROR_CODES.disabled]: 'customerApp.register.errors.disabled',
  [REGISTER_ERROR_CODES.notVerified]: 'customerApp.register.errors.notVerified',
  [REGISTER_ERROR_CODES.otpInvalid]: 'customerApp.register.errors.otpInvalid',
  [REGISTER_ERROR_CODES.otpExpired]: 'customerApp.register.errors.otpExpired',
  [REGISTER_ERROR_CODES.otpRateLimited]: 'customerApp.register.errors.otpRateLimited',
  [REGISTER_ERROR_CODES.organizationUnavailable]: 'customerApp.register.errors.organization',
  [REGISTER_ERROR_CODES.botCheckFailed]: 'customerApp.register.errors.botCheck',
  [REGISTER_ERROR_CODES.emailNotAllowed]: 'customerApp.register.errors.emailNotAllowed',
};
export const REGISTER_ERROR_FALLBACK_KEY = 'customerApp.register.errors.generic';

/** Translation keys used by the sign-up screens. */
export const REGISTER_I18N = {
  ariaLabel: 'customerApp.register.ariaLabel',
  logoAlt: 'customerApp.login.logoAlt',
  title: 'customerApp.register.title',
  subtitle: 'customerApp.register.subtitle',
  loading: 'customerApp.register.loading',
  loadFailed: 'customerApp.register.loadFailed',
  retry: 'customerApp.register.retry',
  disabledTitle: 'customerApp.register.disabledTitle',
  disabledText: 'customerApp.register.disabledText',
  required: 'customerApp.register.required',
  invalid: 'customerApp.register.invalid',
  choose: 'customerApp.register.choose',
  continue: 'customerApp.register.actions.continue',
  continuing: 'customerApp.register.actions.continuing',
  haveAccount: 'customerApp.register.haveAccount',
  signIn: 'customerApp.register.signIn',
  stepOf: 'customerApp.register.stepOf',
  verifyTitle: 'customerApp.register.verify.title',
  verifyText: 'customerApp.register.verify.text',
  codeLabel: 'customerApp.register.verify.codeLabel',
  codeInvalid: 'customerApp.register.verify.codeInvalid',
  verifyAction: 'customerApp.register.verify.action',
  verifying: 'customerApp.register.verify.verifying',
  resend: 'customerApp.register.verify.resend',
  resendIn: 'customerApp.register.verify.resendIn',
  changeEmail: 'customerApp.register.verify.changeEmail',
  passwordTitle: 'customerApp.register.password.title',
  passwordText: 'customerApp.register.password.text',
  passwordCodeLabel: 'customerApp.register.password.codeLabel',
  passwordLabel: 'customerApp.register.password.label',
  passwordPlaceholder: 'customerApp.register.password.placeholder',
  passwordInvalid: 'customerApp.register.password.invalid',
  confirmLabel: 'customerApp.register.password.confirmLabel',
  confirmInvalid: 'customerApp.register.password.confirmInvalid',
  passwordAction: 'customerApp.register.password.action',
  passwordSaving: 'customerApp.register.password.saving',
  show: 'customerApp.password.show',
  hide: 'customerApp.password.hide',
  phoneInvalid: 'customerApp.register.phoneInvalid',
  phoneHint: 'customerApp.register.phoneHint',
  dateInFuture: 'customerApp.register.dateInFuture',
  dateTooYoung: 'customerApp.register.dateTooYoung',
  addPhoto: 'customerApp.register.done.addPhoto',
  doneTitle: 'customerApp.register.done.title',
  nextProfile: 'customerApp.register.done.nextProfile',
  nextPlans: 'customerApp.register.done.nextPlans',
  nextActivation: 'customerApp.register.done.nextActivation',
  outcomeTitle: 'customerApp.register.done.outcome',
  outcomeText: 'customerApp.register.done.outcomeText',
  goProfile: 'customerApp.register.done.goProfile',
  goHome: 'customerApp.register.done.goHome',
  goSignIn: 'customerApp.register.done.goSignIn',
} as const;
