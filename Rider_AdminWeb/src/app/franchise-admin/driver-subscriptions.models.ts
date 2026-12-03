import { RouAmount } from 'rou-shared-lib';

/**
 * Shapes of the driver subscription API of Rider_FranchiseService (/api/v1/franchise/driver-subscription-plans and
 * /driver-subscriptions). Amounts travel as `{ code, value }`; status and period codes go to and come from the API untranslated.
 */

export type SubscriptionPeriod = 'DAILY' | 'WEEKLY' | 'MONTHLY';
export type DriverSubscriptionStatus = 'ACTIVE' | 'BLOCKED_DUES' | 'EXPIRED';
export type SubscriptionChargeStatus = 'CHARGED' | 'QUEUED' | 'FAILED';
export type CashbackStatus = 'PENDING' | 'CREDITED' | 'NONE';

/** A plan drivers subscribe to: for the whole organization ({@code franchiseId} null) or for one franchise. */
export interface DriverSubscriptionPlan {
  id: string;
  franchiseId: string | null;
  name: string;
  period: SubscriptionPeriod;
  price: RouAmount;
  cashbackPercent: number;
  active: boolean;
  effectiveFrom: string;
  effectiveTo: string | null;
  version: number;
}

/** A new plan ({@code POST}); blank optional fields are left out. */
export interface DriverSubscriptionPlanCreate {
  franchiseId?: string;
  name: string;
  period: SubscriptionPeriod;
  price: RouAmount;
  cashbackPercent: number;
  active: boolean;
  effectiveFrom?: string;
  effectiveTo?: string;
}

/** A change to a plan ({@code PUT}): the period and the franchise cannot change. */
export interface DriverSubscriptionPlanUpdate {
  name: string;
  price: RouAmount;
  cashbackPercent: number;
  active: boolean;
  effectiveFrom: string;
  effectiveTo: string | null;
  version: number;
}

/** One driver's subscription. */
export interface DriverSubscription {
  id: string;
  driverUserId: string;
  franchiseId: string | null;
  planId: string;
  planName: string | null;
  nextPlanId: string | null;
  period: SubscriptionPeriod;
  price: RouAmount;
  status: DriverSubscriptionStatus;
  autoRenew: boolean;
  currentPeriodStart: string | null;
  currentPeriodEnd: string | null;
  validUntil: string | null;
  blockedReason: string | null;
  updatedAt: string | null;
}

/** One period's charge of a subscription and its next-day cashback. */
export interface DriverSubscriptionCharge {
  id: string;
  periodStart: string;
  periodEnd: string;
  amount: RouAmount;
  cashbackAmount: RouAmount | null;
  status: SubscriptionChargeStatus;
  cashbackDueOn: string | null;
  cashbackStatus: CashbackStatus;
  cashbackCreditedAt: string | null;
  chargedAt: string | null;
}

/** A page of a list, as these endpoints answer it (pages from zero). */
export interface SubscriptionPage<T> {
  items: T[];
  page: number;
  size: number;
  total: number;
}

/** The filter of the drivers' subscriptions list; blank values are not sent. */
export interface DriverSubscriptionFilter {
  status: DriverSubscriptionStatus | '';
  franchiseId: string;
  driverUserId: string;
}

/** The tabs of the screen. */
export type DriverSubscriptionTab = 'plans' | 'subscriptions';
