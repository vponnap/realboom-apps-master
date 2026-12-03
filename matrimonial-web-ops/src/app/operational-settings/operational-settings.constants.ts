import { PaymentGatewayType } from '../shared/models/models';

/** Prefix of every translation key owned by this screen. */
export const OPERATIONAL_SETTINGS_I18N = 'matrimonyOps.operationalSettings';

export type SettingsGroup =
  | 'weights'
  | 'interest'
  | 'boost'
  | 'rateLimits'
  | 'paymentGateway'
  | 'accountLimits'
  | 'moderation'
  | 'onboarding';

export const BYTES_PER_MB = 1024 * 1024;

/** `labelKey` is a translation key. */
export const OPERATIONAL_SETTINGS_TABS: { id: SettingsGroup; labelKey: string; icon: string }[] = [
  { id: 'weights', labelKey: `${OPERATIONAL_SETTINGS_I18N}.tabs.weights`, icon: 'bi-heart-pulse' },
  { id: 'interest', labelKey: `${OPERATIONAL_SETTINGS_I18N}.tabs.interest`, icon: 'bi-send-heart' },
  { id: 'boost', labelKey: `${OPERATIONAL_SETTINGS_I18N}.tabs.boost`, icon: 'bi-rocket-takeoff' },
  { id: 'paymentGateway', labelKey: `${OPERATIONAL_SETTINGS_I18N}.tabs.paymentGateway`, icon: 'bi-credit-card' },
  { id: 'accountLimits', labelKey: `${OPERATIONAL_SETTINGS_I18N}.tabs.accountLimits`, icon: 'bi-sliders2' },
  { id: 'onboarding', labelKey: `${OPERATIONAL_SETTINGS_I18N}.tabs.onboarding`, icon: 'bi-cash-coin' },
  { id: 'moderation', labelKey: `${OPERATIONAL_SETTINGS_I18N}.tabs.moderation`, icon: 'bi-person-check' },
  { id: 'rateLimits', labelKey: `${OPERATIONAL_SETTINGS_I18N}.tabs.rateLimits`, icon: 'bi-speedometer2' },
];

/** `value` is the API code; `labelKey` is a translation key. */
export const PAYMENT_GATEWAY_OPTIONS: { value: PaymentGatewayType; labelKey: string }[] = [
  { value: 'DEV_LOGGING', labelKey: `${OPERATIONAL_SETTINGS_I18N}.gateways.DEV_LOGGING` },
  { value: 'RAZORPAY', labelKey: `${OPERATIONAL_SETTINGS_I18N}.gateways.RAZORPAY` },
  { value: 'PAYU', labelKey: `${OPERATIONAL_SETTINGS_I18N}.gateways.PAYU` },
  { value: 'TOUCAN', labelKey: `${OPERATIONAL_SETTINGS_I18N}.gateways.TOUCAN` },
];

export const SETTINGS_SAVED_KEY = `${OPERATIONAL_SETTINGS_I18N}.toast.saved`;
export const SETTINGS_SAVE_FAILED_KEY = `${OPERATIONAL_SETTINGS_I18N}.toast.saveFailed`;

/** Update privilege (privilege.json) that guards the save of each settings card. */
export const SETTINGS_UPDATE_PRIVILEGES: Record<SettingsGroup, string> = {
  weights: 'MATRIMONY_SETTINGS_MATCHING_WEIGHTS_UPDATE',
  interest: 'MATRIMONY_SETTINGS_INTEREST_UPDATE',
  boost: 'MATRIMONY_SETTINGS_BOOST_UPDATE',
  rateLimits: 'MATRIMONY_SETTINGS_RATE_LIMITS_UPDATE',
  paymentGateway: 'MATRIMONY_SETTINGS_PAYMENT_GATEWAY_UPDATE',
  accountLimits: 'MATRIMONY_SETTINGS_ACCOUNT_LIMITS_UPDATE',
  moderation: 'MATRIMONY_SETTINGS_PROFILE_MODERATION_UPDATE',
  onboarding: 'MATRIMONY_SETTINGS_ONBOARDING_FEE_UPDATE',
};
