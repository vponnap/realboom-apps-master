import { RouAmount } from 'rou-shared-lib';

/**
 * Shapes of the franchise core API (docs/FRANCHISE_CORE_API.md). Every amount travels as `{ code, value }` (RouAmount) and is only ever
 * displayed; read it through rouAmountValue / the franchiseMoney pipe, which also accept a legacy bare number during the rollout.
 */

/**
 * Where a rule applies. PLAN is a named plan (fee schedules, commission and referral plans only): a reusable plan of one application that
 * franchise packages pick by its code; a franchise opened from such a package follows the plan.
 */
export type ScopeLevel = 'FRANCHISE' | 'PLAN' | 'CITY_VERTICAL' | 'PLACE_TYPE_VERTICAL' | 'EVENT_TYPE_VERTICAL' | 'VERTICAL' | 'PLATFORM';
/** The place types a commission plan can be set for (the platform's location types). */
export type PlaceType = 'STATE' | 'DISTRICT' | 'CITY' | 'MUNICIPALITY' | 'TOWN' | 'MANDAL' | 'WARD' | 'VILLAGE';
/** How commission plans per place type take part in finding the plan (franchise.commission.place-type-tier.mode). */
export type TierMode = 'OFF' | 'SHADOW' | 'ON';
export type FeeType = 'FIXED' | 'PERCENTAGE';
export type PercentageBase = 'GROSS_SUBSCRIPTION' | 'BASE_AFTER_GST' | 'MATRIMONY_SUCCESS_FEE' | 'FRANCHISE_FEE' | 'PAYOUT_AMOUNT';
export type GstTreatment = 'INCLUSIVE' | 'EXCLUSIVE' | 'NOT_APPLICABLE';
export type CommissionParty = 'PLATFORM' | 'OWNER' | 'AGENT' | 'REFERRER' | 'CUSTOMER_POOL' | 'MEMBER_CASHBACK' | 'PROVIDER' | 'TAX';
export type LineParty = Exclude<CommissionParty, 'TAX'>;
export type ValueType = 'FIXED' | 'PERCENTAGE';
export type RoundingMode = 'UP' | 'DOWN' | 'CEILING' | 'FLOOR' | 'HALF_UP' | 'HALF_DOWN' | 'HALF_EVEN';
export type CashbackCondition = 'ALWAYS' | 'ACTIVE_DAY';
export type RuleKind = 'FEE_SCHEDULE' | 'COMMISSION_PLAN' | 'REFERRAL_PLAN' | 'PAYOUT_RULE';
export type PayoutStatus = 'REQUESTED' | 'APPROVED' | 'REJECTED';
export type PayoutDecision = 'APPROVE' | 'REJECT';
/** The rule kinds that can be named plans (payout rules cannot). */
export type NamedPlanKind = Exclude<RuleKind, 'PAYOUT_RULE'>;

/** One page of a list; {@code page} is zero-based. */
export interface PageResult<T> {
  items: T[];
  page: number;
  size: number;
  totalElements: number;
}

export interface RuleScope {
  level: ScopeLevel;
  franchiseId: string;
  cityCode: string;
  vertical: string;
  /** Only on the PLACE_TYPE_VERTICAL level (commission plans). */
  placeType?: PlaceType | null;
  /** Only on the PLACE_TYPE_VERTICAL level; blank means every country. */
  countryCode?: string;
  /** The named plan's code on the PLAN level; "" for every other level. */
  planCode?: string;
  /** The event type of a commission plan: always on EVENT_TYPE_VERTICAL, optionally on FRANCHISE, PLAN, CITY_VERTICAL and PLACE_TYPE_VERTICAL; "" otherwise. */
  eventType?: string;
}

/** One named plan offered by the plan picker: its code (what a package picks) and its name. */
export interface NamedPlanOption {
  code: string;
  name: string;
}

export interface FeeTerms {
  feeType: FeeType;
  fixedAmount: RouAmount | null;
  percentageBp: number | null;
  percentageBase: PercentageBase | null;
  minAmount: RouAmount | null;
  maxAmount: RouAmount | null;
  gstTreatment: GstTreatment;
  gstRateBp: number | null;
}

/** What every rule row has in common (fee schedule, commission plan, referral plan, payout rule). */
export interface RuleRow {
  id: string;
  scope: RuleScope;
  effectiveFrom: string;
  effectiveTo: string | null;
  /** Lock counter to send back on a PUT; null when the row came from rules/resolve. */
  version: number | null;
  /** The named plan's name; null (or absent) unless the scope level is PLAN. */
  planName?: string | null;
}

export interface FeeScheduleRow extends RuleRow {
  /** The currency the rule applies in (kept by the franchise service even when the rule has no amount, e.g. a percentage). */
  currency?: string | null;
  terms: FeeTerms;
  maxAgents: number | null;
  maxMembers: number | null;
  scheduleVersion: number;
}

export interface CommissionLine {
  party: LineParty;
  valueType: ValueType;
  basisPoints: number | null;
  fixedAmount: RouAmount | null;
  minAmount: RouAmount | null;
  maxAmount: RouAmount | null;
  active: boolean;
}

export interface CommissionPlanRow extends RuleRow {
  planVersion: number;
  gstRateBp: number | null;
  gstTreatment: GstTreatment;
  roundingMode: RoundingMode;
  remainderParty: LineParty;
  cashbackCondition: CashbackCondition;
  unearnedCashbackParty: LineParty;
  agentMinBp: number | null;
  agentMaxBp: number | null;
  lines: CommissionLine[];
}

export interface ReferralRate {
  valueType: ValueType;
  basisPoints: number | null;
  fixedAmount: RouAmount | null;
  minAmount: RouAmount | null;
  maxAmount: RouAmount | null;
}

export interface ReferralPlanRow extends RuleRow {
  rate: ReferralRate;
  levels: number;
  maxReferralsPerMember: number | null;
  ruleVersion: number;
}

export interface PayoutRuleRow extends RuleRow {
  /** The currency the rule applies in; payouts are matched to their rule by it. */
  currency?: string | null;
  minimumAmount: RouAmount | null;
  fee: FeeTerms | null;
  ruleVersion: number;
}

/** The scope part of every rule request. */
export interface ScopeRequest {
  scopeLevel: ScopeLevel;
  franchiseId?: string;
  cityCode?: string;
  vertical?: string;
  placeType?: PlaceType;
  countryCode?: string;
  /** The event type of a commission plan: required on EVENT_TYPE_VERTICAL, optional on FRANCHISE, PLAN, CITY_VERTICAL and PLACE_TYPE_VERTICAL. */
  eventType?: string;
  /** PLAN level: the code of an existing named plan (a new version of it, or the plan to rename). */
  planCode?: string;
  /** PLAN level: the name of a new plan (the server makes its code from it), or the new name of the plan {@code planCode} names. */
  planName?: string;
}

/** The period part of every rule request. */
export interface PeriodRequest {
  effectiveFrom: string;
  effectiveTo?: string;
  version?: number;
}

export interface FeeTermsRequest {
  feeType: FeeType;
  fixedAmount?: RouAmount;
  percentageBp?: number;
  percentageBase?: PercentageBase;
  minAmount?: RouAmount;
  maxAmount?: RouAmount;
  gstTreatment: GstTreatment;
  gstRateBp?: number;
}

export interface FeeScheduleRequest extends ScopeRequest, PeriodRequest {
  /** The rule's currency; every amount of the request is in it. */
  currency: string;
  terms: FeeTermsRequest;
  maxAgents?: number;
  maxMembers?: number;
}

export interface CommissionLineRequest {
  party: LineParty;
  valueType: ValueType;
  basisPoints?: number;
  fixedAmount?: RouAmount;
  minAmount?: RouAmount;
  maxAmount?: RouAmount;
  active: boolean;
}

export interface CommissionPlanRequest extends ScopeRequest, PeriodRequest {
  gstTreatment: GstTreatment;
  gstRateBp?: number;
  roundingMode?: RoundingMode;
  remainderParty?: LineParty;
  cashbackCondition?: CashbackCondition;
  unearnedCashbackParty?: LineParty;
  agentMinBp?: number;
  agentMaxBp?: number;
  lines: CommissionLineRequest[];
}

export interface ReferralPlanRequest extends ScopeRequest, PeriodRequest {
  valueType: ValueType;
  basisPoints?: number;
  fixedAmount?: RouAmount;
  minAmount?: RouAmount;
  maxAmount?: RouAmount;
  maxReferralsPerMember?: number;
}

export interface PayoutRuleRequest extends ScopeRequest, PeriodRequest {
  /** The rule's currency; every amount of the request is in it. */
  currency: string;
  minimumAmount?: RouAmount;
  fee?: FeeTermsRequest;
}

/** The query of every rule list. */
export interface RuleListFilter {
  scopeLevel?: ScopeLevel | '';
  franchiseId?: string;
  cityCode?: string;
  vertical?: string;
  activeOn?: string;
}

export interface RuleResolution {
  kind: RuleKind;
  date: string;
  scope: RuleScope;
  rule: FeeScheduleRow | CommissionPlanRow | ReferralPlanRow | PayoutRuleRow;
  /** Commission plans only: the mode of the place-type tier (null for the other kinds). */
  tierMode?: TierMode | null;
  /** Commission plans in SHADOW or ON mode: the scope the place-type-aware lookup found its plan in. */
  tierScope?: RuleScope | null;
  /** The plan that lookup found. In SHADOW mode it is only what the tier would apply; {@code rule} stays the applied plan. */
  tierRule?: CommissionPlanRow | null;
}

export interface ResolveQuery {
  kind: RuleKind;
  franchiseId?: string;
  cityCode?: string;
  vertical?: string;
  date?: string;
  /** Commission plans: simulate a place type instead of the franchise's own place. */
  placeType?: PlaceType;
  countryCode?: string;
}

export interface LedgerEntry {
  id: string;
  /** Null for a company-run sale (the organization ran it itself). */
  franchiseId: string | null;
  eventId: string;
  eventType: string;
  party: CommissionParty;
  partyRef: string | null;
  amount: RouAmount | null;
  planId: string | null;
  planVersion: number | null;
  postedAt: string;
  reversesEntryId: string | null;
}

export interface StatementLine {
  party: CommissionParty;
  amount: RouAmount | null;
  entries: number;
}

export interface StatementSummary {
  net: RouAmount | null;
  gst: RouAmount | null;
  gross: RouAmount | null;
}

export interface CommissionStatement {
  franchiseId: string | null;
  fromDay: string | null;
  toDay: string | null;
  lines: StatementLine[];
  summaries: StatementSummary[];
}

export interface LedgerFilter {
  franchiseId?: string;
  party?: CommissionParty | '';
  partyRef?: string;
  eventType?: string;
  from?: string;
  to?: string;
}

export interface PayoutRequestRow {
  id: string;
  franchiseId: string;
  party: CommissionParty;
  partyUserId: string;
  amount: RouAmount | null;
  feeNet: RouAmount | null;
  feeGst: RouAmount | null;
  feeGross: RouAmount | null;
  payable: RouAmount | null;
  status: PayoutStatus;
  requestedBy: string;
  approvedBy: string | null;
  decidedAt: string | null;
  decisionNote: string | null;
  createdAt: string;
  version: number;
}

export interface PayoutFilter {
  status?: PayoutStatus | '';
  franchiseId?: string;
  partyUserId?: string;
}

export interface PayoutDecisionRequest {
  decision: PayoutDecision;
  note?: string;
}

/** "Apply default plans": optional first day (yyyy-MM-dd), driver share of a ride and owner share of a subscription, in basis points. */
export interface DefaultPlansRequest {
  effectiveFrom?: string;
  rideProviderBp?: number;
  subscriptionOwnerBp?: number;
}

/** One default plan: CREATED now, or EXISTING (the scope already had a plan, kept as it is; then no planId). */
export interface DefaultPlanResult {
  scope: RuleScope;
  outcome: 'CREATED' | 'EXISTING';
  planId: string | null;
}

/** One entry of the event type catalog as the organization sees it (shared: the shared row, not one of the organization's own). */
export interface EventTypeEntry {
  code: string;
  applicationCode: string;
  description: string;
  locationBased: boolean;
  active: boolean;
  shared: boolean;
  version: number;
}

/** How many rules a list has, by phase, over every page (the numbers on the summary cards). */
export interface RuleSummary {
  total: number;
  inForce: number;
  upcoming: number;
  ended: number;
}
