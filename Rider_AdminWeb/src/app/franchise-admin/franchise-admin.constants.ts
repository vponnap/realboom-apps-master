import { environment } from '../../environments/environment';
import { ADMIN_SUB_SCREEN_KEYS } from '../shared/constants/screen-keys';
import { StatusTone } from '../shared/ui/ui.constants';
import {
  CashbackCondition, CommissionParty, FeeType, GstTreatment, LineParty, PayoutStatus, PercentageBase, RoundingMode, RuleKind, ScopeLevel,
  PlaceType, ValueType,
} from './franchise-admin.models';

/** Rider_FranchiseService through the gateway (/api/v1/franchise/**). Not under apiUrl: a 401 here must not end the session. */
export const FRANCHISE_URL = `${environment.gatewayUrl}/v1/franchise`;

/** Screen permission keys (mapped to privilege codes in rou-shared-lib's privilege map). */
export const FRANCHISE_ADMIN_PERMISSIONS = {
  feeSchedule: 'view_franchise_fee_schedule',
  commissionPlans: 'view_commission_plans',
  referralPlans: 'view_referral_plans',
  payoutRules: 'view_payout_rules',
  ruleResolver: 'view_franchise_rule_resolver',
  payoutApprovals: 'view_payout_approvals',
  ledger: 'view_franchise_ledger',
  driverSubscriptions: 'view_driver_subscriptions',
} as const;

/** Stable audit screen keys: queryable history, never renamed, never translated (registered in ADMIN_SUB_SCREEN_KEYS). */
export const FRANCHISE_ADMIN_SCREEN_KEYS = {
  feeSchedule: ADMIN_SUB_SCREEN_KEYS.franchiseFeeSchedule,
  commissionPlans: ADMIN_SUB_SCREEN_KEYS.franchiseCommissionPlans,
  referralPlans: ADMIN_SUB_SCREEN_KEYS.franchiseReferralPlans,
  payoutRules: ADMIN_SUB_SCREEN_KEYS.franchisePayoutRules,
  ruleResolver: ADMIN_SUB_SCREEN_KEYS.franchiseRuleResolver,
  payoutApprovals: ADMIN_SUB_SCREEN_KEYS.franchisePayoutApprovals,
  ledger: ADMIN_SUB_SCREEN_KEYS.franchiseLedger,
  driverSubscriptions: ADMIN_SUB_SCREEN_KEYS.franchiseDriverSubscriptions,
} as const;

/** Screen keys of the add / change / new-version page of each rule screen (one key per page, whatever it is doing). */
export const FRANCHISE_ADMIN_FORM_SCREEN_KEYS = {
  feeSchedule: ADMIN_SUB_SCREEN_KEYS.franchiseFeeScheduleForm,
  commissionPlans: ADMIN_SUB_SCREEN_KEYS.franchiseCommissionPlansForm,
  referralPlans: ADMIN_SUB_SCREEN_KEYS.franchiseReferralPlansForm,
  payoutRules: ADMIN_SUB_SCREEN_KEYS.franchisePayoutRulesForm,
} as const;

/** Key in a route's `data` that opens a rule screen as its own form page instead of the list. */
export const RULE_FORM_MODE_ROUTE_DATA = 'ruleFormMode';

/** Key in a rule screen's route `data` holding its list path (e.g. `fee-schedule`), so the list and its form pages can reach each other. */
export const RULE_LIST_PATH_ROUTE_DATA = 'ruleListPath';

/** The route segments of a rule screen's form pages, under the list's path: `new`, `:id/edit`, `:id/new-version`. */
export const RULE_FORM_PATHS = {
  create: 'new',
  edit: 'edit',
  version: 'new-version',
} as const;

/** Key in `history.state` under which the list hands the chosen row to the form page. */
export const RULE_FORM_ROW_STATE = 'rule';

/** Exact privilege names (privilege.json) behind the actions of these screens. */
export const FRANCHISE_ADMIN_PRIVILEGES = {
  feeCreate: 'FRANCHISE_FEE_SCHEDULE_CREATE',
  feeUpdate: 'FRANCHISE_FEE_SCHEDULE_UPDATE',
  feeRead: 'FRANCHISE_FEE_SCHEDULE_READ',
  planRead: 'COMMISSION_PLAN_READ',
  planCreate: 'COMMISSION_PLAN_CREATE',
  planUpdate: 'COMMISSION_PLAN_UPDATE',
  referralCreate: 'REFERRAL_PLAN_CREATE',
  referralUpdate: 'REFERRAL_PLAN_UPDATE',
  referralRead: 'REFERRAL_PLAN_READ',
  payoutRuleCreate: 'PAYOUT_RULE_CREATE',
  payoutRuleUpdate: 'PAYOUT_RULE_UPDATE',
  payoutRuleRead: 'PAYOUT_RULE_READ',
  payoutDecide: 'PAYOUT_APPROVE_UPDATE',
  ledgerEntries: 'LEDGER_ENTRY_LIST',
  ledgerStatement: 'COMMISSION_STATEMENT_READ',
  eventTypeList: 'EVENT_TYPE_LIST',
  planDefaultsCreate: 'COMMISSION_PLAN_DEFAULTS_CREATE',
} as const;

/** "Apply default plans" of Rider_FranchiseService (POST): the franchise-model ride and driver subscription plans still missing. */
export const COMMISSION_PLAN_DEFAULTS_PATH = '/commission-plans/defaults';

export const DEFAULT_PAGE_SIZE = 20;
export const PAGE_SIZE_OPTIONS: readonly number[] = [10, 20, 50, 100];
export const MAX_PLAN_LINES = 20;
export const MAX_DECISION_NOTE = 500;
export const MAX_BASIS_POINTS = 10000;
export const DEFAULT_CURRENCY = 'INR';
export const CURRENCY_PATTERN = /^[A-Za-z]{3}$/;
/** Money text the API accepts: digits with at most two decimals. */
export const MONEY_PATTERN = /^\d+(\.\d{1,2})?$/;
/** City and vertical codes; surrounding spaces are trimmed when the request is built. */
export const CODE_PATTERN = /^\s*[A-Za-z0-9_-]{1,40}\s*$/;
export const FRANCHISE_ID_PATTERN = /^\s*[A-Za-z0-9_.:-]{1,64}\s*$/;
export const DAY_PATTERN = /^\d{4}-\d{2}-\d{2}$/;

/** Business lines a rule can be set for, offered as suggestions: the vertical is the text the calling service sends, so another value can still be typed. */
export const VERTICAL_SUGGESTIONS: readonly string[] = ['BESTRIDE_RIDER_APP', 'PASUPU_KUMKUMA_MATRIMONY_APP','FOOD_DELIVER_APP','ECOMMERCE_APP'];

/** The event type catalog of Rider_FranchiseService (GET /api/v1/franchise/event-types); codes are never translated. */
export const EVENT_TYPES_PATH = '/event-types';

/** The scope levels of a payout rule (a payout rule cannot be a named plan). */
export const SCOPE_LEVELS: readonly ScopeLevel[] = ['FRANCHISE', 'CITY_VERTICAL', 'VERTICAL', 'PLATFORM'];
/** The named-plan level: a reusable plan franchise packages pick by code. */
export const NAMED_PLAN_LEVEL: ScopeLevel = 'PLAN';
/**
 * Fee schedules and referral plans can also be named plans; the level sits in the order the rules are looked up in
 * (franchise, the franchise's named plan, city, vertical, platform).
 */
export const PLAN_SCOPE_LEVELS: readonly ScopeLevel[] = ['FRANCHISE', 'PLAN', 'CITY_VERTICAL', 'VERTICAL', 'PLATFORM'];
/** Only commission plans can be set per place type, so only their screen offers that level (between the city and the vertical). */
export const COMMISSION_SCOPE_LEVELS: readonly ScopeLevel[] = ['FRANCHISE', 'PLAN', 'CITY_VERTICAL', 'PLACE_TYPE_VERTICAL', 'EVENT_TYPE_VERTICAL', 'VERTICAL', 'PLATFORM'];
/**
 * The levels of a commission plan that may name an event type: required for EVENT_TYPE_VERTICAL, optional for the others (a plan for
 * that one event, which wins over the same scope's plan for every event). VERTICAL and PLATFORM never carry one.
 */
export const COMMISSION_EVENT_TYPE_LEVELS: readonly ScopeLevel[] = ['FRANCHISE', 'PLAN', 'CITY_VERTICAL', 'PLACE_TYPE_VERTICAL', 'EVENT_TYPE_VERTICAL'];
/** The levels of every other rule: only the event-type level itself (which those rules never offer). */
export const DEFAULT_EVENT_TYPE_LEVELS: readonly ScopeLevel[] = ['EVENT_TYPE_VERTICAL'];
/** The level whose event type is required. */
export const EVENT_TYPE_LEVEL: ScopeLevel = 'EVENT_TYPE_VERTICAL';
/** The code of a named plan: upper-case letters, digits and underscores (the server makes it from the name). */
export const PLAN_CODE_PATTERN = /^[A-Z0-9_]{1,60}$/;
/** An event type: letters, digits and underscores (sent upper-case). */
export const EVENT_TYPE_PATTERN = /^\s*([A-Za-z0-9_]{1,60})?\s*$/;
export const MAX_PLAN_NAME = 120;
/** How many rows of the named-plan level are read to offer the existing plans of an application in the plan picker. */
export const NAMED_PLAN_LOOKUP_SIZE = 100;
/** The place types of the API (its LocationType enumeration), in the order of the hierarchy. */
export const PLACE_TYPES: readonly PlaceType[] = ['STATE', 'DISTRICT', 'CITY', 'MUNICIPALITY', 'TOWN', 'MANDAL', 'WARD', 'VILLAGE'];
/** A two-letter country code, or blank for every country. */
export const COUNTRY_CODE_PATTERN = /^\s*([A-Za-z]{2})?\s*$/;
export const FEE_TYPES: readonly FeeType[] = ['FIXED', 'PERCENTAGE'];
export const VALUE_TYPES: readonly ValueType[] = ['PERCENTAGE', 'FIXED'];
export const PERCENTAGE_BASES: readonly PercentageBase[] = ['GROSS_SUBSCRIPTION', 'BASE_AFTER_GST', 'MATRIMONY_SUCCESS_FEE', 'FRANCHISE_FEE', 'PAYOUT_AMOUNT'];
export const GST_TREATMENTS: readonly GstTreatment[] = ['NOT_APPLICABLE', 'INCLUSIVE', 'EXCLUSIVE'];
export const ROUNDING_MODES: readonly RoundingMode[] = ['HALF_UP', 'HALF_DOWN', 'HALF_EVEN', 'UP', 'DOWN', 'CEILING', 'FLOOR'];
export const CASHBACK_CONDITIONS: readonly CashbackCondition[] = ['ALWAYS', 'ACTIVE_DAY'];
export const LINE_PARTIES: readonly LineParty[] = ['PLATFORM', 'OWNER', 'AGENT', 'REFERRER', 'CUSTOMER_POOL', 'MEMBER_CASHBACK', 'PROVIDER'];
export const ALL_PARTIES: readonly CommissionParty[] = [...LINE_PARTIES, 'TAX'];
export const RULE_KINDS: readonly RuleKind[] = ['FEE_SCHEDULE', 'COMMISSION_PLAN', 'REFERRAL_PLAN', 'PAYOUT_RULE'];
export const PAYOUT_STATUSES: readonly PayoutStatus[] = ['REQUESTED', 'APPROVED', 'REJECTED'];
/** A payout fee in percent must use this base. */
export const PAYOUT_FEE_BASE: PercentageBase = 'PAYOUT_AMOUNT';
/** The party of a referrer line: it is paid from the referral plan, so its own share is a percentage of zero. */
export const REFERRER_PARTY: LineParty = 'REFERRER';

/** Translation keys of the enumerations; a code with no key is shown as it is. The codes themselves go to the API untouched. */
export const SCOPE_LEVEL_LABEL_KEYS: Readonly<Record<string, string>> = {
  FRANCHISE: 'adminFranchise.enums.scope.FRANCHISE',
  PLAN: 'adminFranchise.enums.scope.PLAN',
  CITY_VERTICAL: 'adminFranchise.enums.scope.CITY_VERTICAL',
  PLACE_TYPE_VERTICAL: 'adminFranchise.enums.scope.PLACE_TYPE_VERTICAL',
  EVENT_TYPE_VERTICAL: 'adminFranchise.enums.scope.EVENT_TYPE_VERTICAL',
  VERTICAL: 'adminFranchise.enums.scope.VERTICAL',
  PLATFORM: 'adminFranchise.enums.scope.PLATFORM',
};
export const PLACE_TYPE_LABEL_KEYS: Readonly<Record<string, string>> = {
  STATE: 'adminFranchise.enums.placeType.STATE',
  DISTRICT: 'adminFranchise.enums.placeType.DISTRICT',
  CITY: 'adminFranchise.enums.placeType.CITY',
  MUNICIPALITY: 'adminFranchise.enums.placeType.MUNICIPALITY',
  TOWN: 'adminFranchise.enums.placeType.TOWN',
  MANDAL: 'adminFranchise.enums.placeType.MANDAL',
  WARD: 'adminFranchise.enums.placeType.WARD',
  VILLAGE: 'adminFranchise.enums.placeType.VILLAGE',
};
/**
 * Labels of the shared event type catalog's codes (Rider_FranchiseService V26, V31). The code itself is what goes to the API; a code an
 * organization added itself has no key here and is shown as it is.
 */
export const EVENT_TYPE_LABEL_KEYS: Readonly<Record<string, string>> = {
  RIDE_COMPLETED: 'adminFranchise.enums.eventType.RIDE_COMPLETED',
  DRIVER_SUBSCRIPTION: 'adminFranchise.enums.eventType.DRIVER_SUBSCRIPTION',
  MATRIMONY_SUBSCRIPTION: 'adminFranchise.enums.eventType.MATRIMONY_SUBSCRIPTION',
  MATRIMONY_CREDIT_PACK: 'adminFranchise.enums.eventType.MATRIMONY_CREDIT_PACK',
  MATRIMONY_OFFLINE_SALE: 'adminFranchise.enums.eventType.MATRIMONY_OFFLINE_SALE',
  MATRIMONY_ONBOARDING_FEE: 'adminFranchise.enums.eventType.MATRIMONY_ONBOARDING_FEE',
  MATRIMONY_ACTIVATION: 'adminFranchise.enums.eventType.MATRIMONY_ACTIVATION',
  MARRIAGE_CONFIRMED: 'adminFranchise.enums.eventType.MARRIAGE_CONFIRMED',
  FOOD_ORDER_DELIVERED: 'adminFranchise.enums.eventType.FOOD_ORDER_DELIVERED',
  PURCHASE_COMPLETED: 'adminFranchise.enums.eventType.PURCHASE_COMPLETED',
};
export const TIER_MODE_LABEL_KEYS: Readonly<Record<string, string>> = {
  OFF: 'adminFranchise.enums.tierMode.OFF',
  SHADOW: 'adminFranchise.enums.tierMode.SHADOW',
  ON: 'adminFranchise.enums.tierMode.ON',
};
export const FEE_TYPE_LABEL_KEYS: Readonly<Record<string, string>> = {
  FIXED: 'adminFranchise.enums.valueType.FIXED',
  PERCENTAGE: 'adminFranchise.enums.valueType.PERCENTAGE',
};
export const VALUE_TYPE_LABEL_KEYS = FEE_TYPE_LABEL_KEYS;
export const PERCENTAGE_BASE_LABEL_KEYS: Readonly<Record<string, string>> = {
  GROSS_SUBSCRIPTION: 'adminFranchise.enums.base.GROSS_SUBSCRIPTION',
  BASE_AFTER_GST: 'adminFranchise.enums.base.BASE_AFTER_GST',
  MATRIMONY_SUCCESS_FEE: 'adminFranchise.enums.base.MATRIMONY_SUCCESS_FEE',
  FRANCHISE_FEE: 'adminFranchise.enums.base.FRANCHISE_FEE',
  PAYOUT_AMOUNT: 'adminFranchise.enums.base.PAYOUT_AMOUNT',
};
export const GST_TREATMENT_LABEL_KEYS: Readonly<Record<string, string>> = {
  NOT_APPLICABLE: 'adminFranchise.enums.gst.NOT_APPLICABLE',
  INCLUSIVE: 'adminFranchise.enums.gst.INCLUSIVE',
  EXCLUSIVE: 'adminFranchise.enums.gst.EXCLUSIVE',
};
export const ROUNDING_LABEL_KEYS: Readonly<Record<string, string>> = {
  UP: 'adminFranchise.enums.rounding.UP',
  DOWN: 'adminFranchise.enums.rounding.DOWN',
  CEILING: 'adminFranchise.enums.rounding.CEILING',
  FLOOR: 'adminFranchise.enums.rounding.FLOOR',
  HALF_UP: 'adminFranchise.enums.rounding.HALF_UP',
  HALF_DOWN: 'adminFranchise.enums.rounding.HALF_DOWN',
  HALF_EVEN: 'adminFranchise.enums.rounding.HALF_EVEN',
};
export const CASHBACK_LABEL_KEYS: Readonly<Record<string, string>> = {
  ALWAYS: 'adminFranchise.enums.cashback.ALWAYS',
  ACTIVE_DAY: 'adminFranchise.enums.cashback.ACTIVE_DAY',
};
export const PARTY_LABEL_KEYS: Readonly<Record<string, string>> = {
  PLATFORM: 'adminFranchise.enums.party.PLATFORM',
  OWNER: 'adminFranchise.enums.party.OWNER',
  AGENT: 'adminFranchise.enums.party.AGENT',
  REFERRER: 'adminFranchise.enums.party.REFERRER',
  CUSTOMER_POOL: 'adminFranchise.enums.party.CUSTOMER_POOL',
  MEMBER_CASHBACK: 'adminFranchise.enums.party.MEMBER_CASHBACK',
  PROVIDER: 'adminFranchise.enums.party.PROVIDER',
  TAX: 'adminFranchise.enums.party.TAX',
};
export const RULE_KIND_LABEL_KEYS: Readonly<Record<string, string>> = {
  FEE_SCHEDULE: 'adminFranchise.enums.kind.FEE_SCHEDULE',
  COMMISSION_PLAN: 'adminFranchise.enums.kind.COMMISSION_PLAN',
  REFERRAL_PLAN: 'adminFranchise.enums.kind.REFERRAL_PLAN',
  PAYOUT_RULE: 'adminFranchise.enums.kind.PAYOUT_RULE',
};
export const PAYOUT_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  REQUESTED: 'adminFranchise.enums.payoutStatus.REQUESTED',
  APPROVED: 'adminFranchise.enums.payoutStatus.APPROVED',
  REJECTED: 'adminFranchise.enums.payoutStatus.REJECTED',
};
export const PAYOUT_STATUS_TONES: Readonly<Record<string, StatusTone>> = { REQUESTED: 'warning', APPROVED: 'success', REJECTED: 'danger' };

/** Where a rule row is in its life, worked out from its days. */
export type RulePhase = 'UPCOMING' | 'IN_FORCE' | 'ENDED';
export const RULE_PHASE_LABEL_KEYS: Readonly<Record<RulePhase, string>> = {
  UPCOMING: 'adminFranchise.phase.UPCOMING',
  IN_FORCE: 'adminFranchise.phase.IN_FORCE',
  ENDED: 'adminFranchise.phase.ENDED',
};
export const RULE_PHASE_TONES: Readonly<Record<RulePhase, StatusTone>> = { UPCOMING: 'info', IN_FORCE: 'success', ENDED: 'neutral' };

/** API error code to the translation key of its message; used where the server text is not shown as sent. */
export const FRANCHISE_ERROR_CODE_KEYS: Readonly<Record<string, string>> = {
  VALIDATION_ERROR: 'adminFranchise.errors.validation',
  INVALID: 'adminFranchise.errors.invalid',
  FORBIDDEN: 'adminFranchise.errors.forbidden',
  NOT_FOUND: 'adminFranchise.errors.notFound',
  CONFLICT: 'adminFranchise.errors.conflict',
  DOWNSTREAM_UNAVAILABLE: 'adminFranchise.errors.unavailable',
  UNKNOWN_EVENT_TYPE: 'adminFranchise.errors.unknownEventType',
};
/** The server text of a stale lock version contains this; the screen then reloads the list. */
export const STALE_VERSION_MARKER = 'changed by someone else';
