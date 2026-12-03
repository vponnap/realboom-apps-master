import { RouAmount } from 'rou-shared-lib';

/** matrimonial-api SubscriptionPlanResponse. */
export interface Plan {
  id: string;
  name: string;
  durationDays: number;
  /** { code, value }; the currency is inside it. */
  price: RouAmount | null;
  active: boolean;
  tier: 'SILVER' | 'GOLD' | 'PLATINUM' | null;
  tagline: string | null;
  /** Extra benefit lines Ops wrote for the plan. */
  benefits: string[];
  /** -1 unlimited, 0 none, n a cap while the plan runs. */
  contactViews: number;
  unlimitedInterests: boolean;
  premiumSearchFilters: boolean;
  profileHighlight: boolean;
  relationshipManager: boolean;
  recommended: boolean;
  /** The price before a discount, or null. */
  listPrice: RouAmount | null;
  discountPercent: number | null;
}

/** matrimonial-api SubscriptionResponse. */
export interface Subscription {
  id: string;
  planId: string;
  planName: string;
  startedAt: string;
  expiresAt: string;
  status: 'ACTIVE' | 'EXPIRED' | 'CANCELLED';
}

/** matrimonial-api PaymentTransactionResponse. */
export interface PaymentTransaction {
  id: string;
  type: 'SUBSCRIPTION' | 'CREDIT_PACK' | 'ONBOARDING_FEE';
  productName: string;
  amount: RouAmount | null;
  status: 'CREATED' | 'PENDING' | 'SUCCEEDED' | 'FAILED' | 'CANCELLED' | 'EXPIRED';
  gatewayType: string;
  createdAt: string;
}

/** matrimonial-api SubscriptionHistoryResponse: one plan the member had, with what they used while it ran. */
export interface PlanHistoryEntry {
  id: string;
  planId: string;
  planName: string | null;
  tier: 'SILVER' | 'GOLD' | 'PLATINUM' | null;
  startedAt: string;
  expiresAt: string;
  status: 'ACTIVE' | 'EXPIRED' | 'CANCELLED';
  current: boolean;
  amount: RouAmount | null;
  contactViewsUsed: number;
  /** -1 unlimited, 0 none, n a cap. */
  contactViewsIncluded: number;
  interestsSent: number;
  /** Messages sent while the plan ran. */
  messagesSent: number;
  /** Members who looked at the profile while the plan ran. */
  profileViewsReceived: number;
  /** Profiles saved to favourites while the plan ran. */
  profilesSaved: number;
  /** Searches run with a premium filter while the plan ran. */
  premiumSearches: number;
}
