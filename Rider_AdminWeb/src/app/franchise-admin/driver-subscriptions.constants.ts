import { StatusTone } from '../shared/ui/ui.constants';
import { DriverSubscriptionFilter, DriverSubscriptionStatus, SubscriptionPeriod } from './driver-subscriptions.models';

/** Paths of the driver subscription API under the franchise base URL. */
export const DRIVER_SUBSCRIPTION_PATHS = {
  plans: '/driver-subscription-plans',
  subscriptions: '/driver-subscriptions',
  charges: (subscriptionId: string): string => `/driver-subscriptions/${encodeURIComponent(subscriptionId)}/charges`,
} as const;

/** Exact privilege names (privilege.json) behind the actions of the driver subscriptions screen. */
export const DRIVER_SUBSCRIPTION_PRIVILEGES = {
  planList: 'DRIVER_SUBSCRIPTION_PLAN_LIST',
  planCreate: 'DRIVER_SUBSCRIPTION_PLAN_CREATE',
  planUpdate: 'DRIVER_SUBSCRIPTION_PLAN_UPDATE',
  subscriptionList: 'DRIVER_SUBSCRIPTION_LIST',
  chargeList: 'DRIVER_SUBSCRIPTION_CHARGE_LIST',
} as const;

export const SUBSCRIPTION_PERIODS: readonly SubscriptionPeriod[] = ['DAILY', 'WEEKLY', 'MONTHLY'];
export const DRIVER_SUBSCRIPTION_STATUSES: readonly DriverSubscriptionStatus[] = ['ACTIVE', 'BLOCKED_DUES', 'EXPIRED'];

/** What a new plan starts with: ₹100 a day with 50% cashback (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md, D5). */
export const DEFAULT_PLAN_PERIOD: SubscriptionPeriod = 'DAILY';
export const DEFAULT_PLAN_PRICE = '100';
export const DEFAULT_CASHBACK_PERCENT = 50;
export const MAX_CASHBACK_PERCENT = 100;
export const MAX_SUBSCRIPTION_PLAN_NAME = 100;
export const MAX_DRIVER_USER_ID = 64;

/** The filter the subscriptions list opens with and resets to. */
export const EMPTY_SUBSCRIPTION_FILTER: DriverSubscriptionFilter = { status: '', franchiseId: '', driverUserId: '' };

/** Translation keys of the codes; a code with no key is shown as it is. The codes themselves go to the API untouched. */
export const SUBSCRIPTION_PERIOD_LABEL_KEYS: Readonly<Record<string, string>> = {
  DAILY: 'adminFranchise.enums.subscriptionPeriod.DAILY',
  WEEKLY: 'adminFranchise.enums.subscriptionPeriod.WEEKLY',
  MONTHLY: 'adminFranchise.enums.subscriptionPeriod.MONTHLY',
};
export const DRIVER_SUBSCRIPTION_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  ACTIVE: 'adminFranchise.enums.subscriptionStatus.ACTIVE',
  BLOCKED_DUES: 'adminFranchise.enums.subscriptionStatus.BLOCKED_DUES',
  EXPIRED: 'adminFranchise.enums.subscriptionStatus.EXPIRED',
};
export const BLOCKED_REASON_LABEL_KEYS: Readonly<Record<string, string>> = {
  DUES_LIMIT: 'adminFranchise.enums.blockedReason.DUES_LIMIT',
  PAYMENT_REFUSED: 'adminFranchise.enums.blockedReason.PAYMENT_REFUSED',
  PLAN_UNAVAILABLE: 'adminFranchise.enums.blockedReason.PLAN_UNAVAILABLE',
};
export const CHARGE_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  CHARGED: 'adminFranchise.enums.chargeStatus.CHARGED',
  QUEUED: 'adminFranchise.enums.chargeStatus.QUEUED',
  FAILED: 'adminFranchise.enums.chargeStatus.FAILED',
};
export const CASHBACK_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  PENDING: 'adminFranchise.enums.cashbackStatus.PENDING',
  CREDITED: 'adminFranchise.enums.cashbackStatus.CREDITED',
  NONE: 'adminFranchise.enums.cashbackStatus.NONE',
};

export const DRIVER_SUBSCRIPTION_STATUS_TONES: Readonly<Record<string, StatusTone>> = { ACTIVE: 'success', BLOCKED_DUES: 'danger', EXPIRED: 'neutral' };
export const CHARGE_STATUS_TONES: Readonly<Record<string, StatusTone>> = { CHARGED: 'success', QUEUED: 'warning', FAILED: 'danger' };
export const CASHBACK_STATUS_TONES: Readonly<Record<string, StatusTone>> = { PENDING: 'warning', CREDITED: 'success', NONE: 'neutral' };
