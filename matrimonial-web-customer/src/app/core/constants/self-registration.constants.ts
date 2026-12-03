/** Matrimony API call (below `matrimonyApiUrl`) that lists the deployment's sign-up and plan switches; public, so the login page can read it. */
export const FEATURES_PATH = '/config/self-registration';

/**
 * The switches this app reads from {@link FEATURES_PATH}. Each is a deployment setting (matrimonial-api `app.self-registration.*`),
 * never a constant of the app; the values below are only what is assumed when the setting cannot be read.
 */
export const FEATURE_KEYS = {
  /** "Create account" is offered. */
  registrationEnabled: 'enabled',
  /** The member sets their own password during sign-up. */
  passwordAtSignup: 'passwordAtSignup',
  /** The plans screen is available to a member whose account is not active yet. */
  plansVisible: 'showPlans',
  /** The member may buy a plan themselves (needs a payment gateway). */
  selfPurchase: 'selfPurchaseEnabled',
} as const;

/** Key of the organization every sign-up of this deployment belongs to (blank when the platform picks it). */
export const ORGANIZATION_CODE_KEY = 'defaultOrganizationCode';

/** Key of the calling code a mobile number typed without one gets, and the code assumed when the setting cannot be read. */
export const COUNTRY_CODE_KEY = 'defaultCountryCode';
export const DEFAULT_COUNTRY_CODE = '+91';

/** What is assumed when the switches cannot be read: nothing new is offered and nothing can be bought. */
export const FEATURE_FALLBACK = {
  registrationEnabled: false,
  passwordAtSignup: true,
  plansVisible: true,
  selfPurchase: false,
} as const;

/** The member's own account, read for its activation state. */
export const ACCOUNT_ME_PATH = '/account/me';

/** The account state of a customer who signed up and waits for Ops or an agent to activate a plan. */
export const PENDING_ACTIVATION_STATUS = 'PENDING_ACTIVATION';

/** Where a member adds their photo after signing up: the photos tab of their profile. */
export const ADD_PHOTO_PATH = '/profile';
export const ADD_PHOTO_QUERY = { tab: 'photos' } as const;
