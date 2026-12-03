import { RouOnboardingDateLimit } from 'rou-shared-lib';

import { ConfigCategory } from '../../shared/models/models';

const NS = 'matrimonyOps.agent.addCustomer';

/** The onboarding type whose active schema is this screen's form (Rider_OnboardingService). */
export const ADD_CUSTOMER_ONBOARDING_TYPE = 'MATRIMONY_AGENT_MEMBER';

/** Key of the schema step holding the offline fee fields; shown only when an onboarding fee is configured. */
export const ADD_CUSTOMER_PAYMENT_STEP_KEY = 'payment';

/** Schema field keys the request body maps out of the profile: the account and the fee. */
export const ADD_CUSTOMER_FIELD_KEYS = {
  email: 'email',
  mobile: 'mobile',
  feeCollected: 'feeCollected',
  paymentMode: 'paymentMode',
  paymentReference: 'paymentReference',
  consentCollected: 'consentCollected',
  dateOfBirth: 'dateOfBirth',
} as const;

/** Every answer except these goes into `profile` under its own key. */
/** Profile answers that are amounts: sent as { code, value } (money stage 3), not as a bare number. */
export const ADD_CUSTOMER_AMOUNT_KEYS: readonly string[] = ['annualIncome'];

export const ADD_CUSTOMER_NON_PROFILE_KEYS: readonly string[] = [
  ADD_CUSTOMER_FIELD_KEYS.email,
  ADD_CUSTOMER_FIELD_KEYS.mobile,
  ADD_CUSTOMER_FIELD_KEYS.feeCollected,
  ADD_CUSTOMER_FIELD_KEYS.paymentMode,
  ADD_CUSTOMER_FIELD_KEYS.paymentReference,
  ADD_CUSTOMER_FIELD_KEYS.consentCollected,
];

/**
 * Schema fields that offer the values Ops configured in Platform Config as type-ahead suggestions. The field stays free
 * text underneath, so a value that is not listed ("Other") can still be typed and nothing blocks the onboarding.
 */
export const ADD_CUSTOMER_CONFIG_CATEGORY_BY_FIELD: Readonly<Record<string, ConfigCategory>> = {
  community: 'COMMUNITY',
  religion: 'RELIGION',
  motherTongue: 'MOTHER_TONGUE',
  gothram: 'GOTHRAM',
  nakshatra: 'NAKSHATRA',
  education: 'EDUCATION',
  profession: 'PROFESSION',
  country: 'COUNTRY',
};

/** The flat lists fetched from `/config/options`. */
export const ADD_CUSTOMER_CONFIG_CATEGORIES: readonly ConfigCategory[] = [
  'COMMUNITY',
  'RELIGION',
  'EDUCATION',
  'PROFESSION',
  'MOTHER_TONGUE',
  'GOTHRAM',
  'NAKSHATRA',
  'COUNTRY',
];

/** Page size when reading a category's options (the cities list is the longest). */
export const ADD_CUSTOMER_CONFIG_OPTIONS_PAGE_SIZE = 1000;

/** Where-you-live fields: a state is suggested from the chosen country, a city from the chosen state. */
export const ADD_CUSTOMER_GEO_FIELDS = { country: 'country', state: 'state', city: 'city' } as const;

/** Child field -> the field whose answer it follows; the child answer is cleared when the parent changes. */
export const ADD_CUSTOMER_DEPENDS_ON: Readonly<Record<string, string>> = {
  [ADD_CUSTOMER_GEO_FIELDS.state]: ADD_CUSTOMER_GEO_FIELDS.country,
  [ADD_CUSTOMER_GEO_FIELDS.city]: ADD_CUSTOMER_GEO_FIELDS.state,
};

/** A customer's height is entered in centimetres within this range (the API accepts a wider one). */
export const ADD_CUSTOMER_FIELD_LIMITS: Readonly<Record<string, { min: number; max: number }>> = {
  heightCm: { min: 120, max: 220 },
};

/** Translation namespace of the codes of a select field (`<namespace>.<CODE>`); other fields show the schema's text. */
export const ADD_CUSTOMER_OPTION_LABEL_NAMESPACES: Readonly<Record<string, string>> = {
  gender: `${NS}.gender`,
  maritalStatus: `${NS}.maritalStatus`,
  paymentMode: `${NS}.paymentMode`,
};

/** A customer must be an adult - the API enforces it too. */
export const ADD_CUSTOMER_MIN_AGE_YEARS = 18;

/** Payment details are only asked for once the fee box is ticked. */
export const ADD_CUSTOMER_PAYMENT_DETAIL_KEYS: readonly string[] = [
  ADD_CUSTOMER_FIELD_KEYS.paymentMode,
  ADD_CUSTOMER_FIELD_KEYS.paymentReference,
  ADD_CUSTOMER_FIELD_KEYS.consentCollected,
];
export const ADD_CUSTOMER_NO_HIDDEN_FIELDS: readonly string[] = [];

export const ADD_CUSTOMER_ERROR_KEYS = {
  choosePaymentMode: `${NS}.errors.choosePaymentMode`,
  chooseConsent: `${NS}.errors.chooseConsent`,
  choosePlan: `${NS}.errors.choosePlan`,
  addFailed: `${NS}.errors.addFailed`,
  duplicateMobile: `${NS}.errors.duplicateMobile`,
  contactInfo: `${NS}.errors.contactInfo`,
  schemaLoadFailed: `${NS}.errors.schemaLoadFailed`,
  schemaEmpty: `${NS}.errors.schemaEmpty`,
} as const;

/** API error codes that have their own translated message here, and the key of each. */
export const ADD_CUSTOMER_CODE_ERROR_KEYS: Readonly<Record<string, string>> = {
  DUPLICATE_MOBILE: `${NS}.errors.duplicateMobile`,
  CONTACT_INFO_NOT_ALLOWED: `${NS}.errors.contactInfo`,
};

export const ADD_CUSTOMER_ADDED_TOAST_KEY = `${NS}.toast.added`;

/** The date limits of the form: the latest birth date that still makes the customer an adult. */
export function addCustomerDateLimits(today: Date): Record<string, RouOnboardingDateLimit> {
  const latest = new Date(today);
  latest.setFullYear(latest.getFullYear() - ADD_CUSTOMER_MIN_AGE_YEARS);
  return { [ADD_CUSTOMER_FIELD_KEYS.dateOfBirth]: { max: latest.toISOString().slice(0, 10) } };
}

/**
 * The text fields drawn as a searchable drop-down over the reference lists (the same lists the public sign-up form reads),
 * each with "Other / not listed" for a value that is not on the list. The stored value stays the plain text.
 */
export const ADD_CUSTOMER_SEARCHABLE_FIELDS: readonly string[] = [
  ...Object.keys(ADD_CUSTOMER_CONFIG_CATEGORY_BY_FIELD),
  ADD_CUSTOMER_GEO_FIELDS.state,
  ADD_CUSTOMER_GEO_FIELDS.city,
];
