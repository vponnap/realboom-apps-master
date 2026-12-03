import { Route } from '@angular/router';

/**
 * Stable screen keys reported to Rider_AuditService (SCREEN_VIEW events). Format: lower-case dotted,
 * `^[a-z][a-z0-9_-]*(\.[a-z0-9_-]+)*$`, max 100 characters. NEVER rename a key once released and
 * never translate it -- audit history is queried by these values.
 */
export const ADMIN_SCREEN_KEYS = {
  dashboard: 'admin.dashboard',
  'admin-users': 'admin.admin-users',
  drivers: 'admin.drivers',
  vendors: 'admin.vendors',
  rides: 'admin.rides',
  sos: 'admin.sos',
  // Ops dispute queue of early-drop rides (docs/RIDE_FLOW_FIXES_2026-11.md section 5).
  'ride-disputes': 'operations.ride-disputes',
  customers: 'admin.customers',
  'train-bookings': 'admin.train-bookings',
  'station-queue': 'admin.station-queue',
  'scheduled-cabs': 'admin.scheduled-cabs',
  finance: 'admin.finance',
  support: 'admin.support',
  'fare-engine': 'admin.fare-engine',
  fleet: 'admin.fleet',
  'fleet-map': 'admin.fleet-map',
  analytics: 'admin.analytics',
  notifications: 'admin.notifications',
  audit: 'admin.audit',
  'audit-events': 'admin.audit-events',
  settings: 'admin.settings',
  profile: 'admin.profile',
} as const satisfies Record<string, string>;

/**
 * Screen keys of screens below a top-level route (train operations, change requests, settings & content). The
 * route that mounts the screen carries `data: { screenKey: ADMIN_SUB_SCREEN_KEYS.<name> }` (the Screen View
 * Reporter reads the deepest `screenKey`; `withScreenKeys` only handles top-level paths). The feature reported
 * to the audit service is the first two segments, e.g. `admin.train-admin`.
 *
 * Adding a screen: add ONE line here (lower-case dotted, <= 100 chars, never rename once released), then put the
 * constant on its route. Detail/history sub-screens already have reserved keys below; add new ones only inside
 * the block of the feature you own to keep parallel merges clean.
 */
export const ADMIN_SUB_SCREEN_KEYS = {
  // --- train operations (feature admin.train-admin) ---
  trainDashboard: 'admin.train-admin.dashboard',
  trainBookings: 'admin.train-admin.bookings',
  trainRefunds: 'admin.train-admin.refunds',
  trainStuckPayments: 'admin.train-admin.stuck-payments',
  trainTdr: 'admin.train-admin.tdr',
  trainAlerts: 'admin.train-admin.alerts',
  trainVikalp: 'admin.train-admin.vikalp',
  trainPnr: 'admin.train-admin.pnr',
  trainReconciliation: 'admin.train-admin.reconciliation',
  trainClassCommissions: 'admin.train-admin.class-commissions',
  trainReports: 'admin.train-admin.reports',
  trainReportJobs: 'admin.train-admin.report-jobs',
  trainTravelUsers: 'admin.train-admin.travel-users',
  trainIrctcAccounts: 'admin.train-admin.irctc-accounts',
  // --- change requests (feature admin.change-requests) ---
  changeRequestsList: 'admin.change-requests.list',
  changeRequestsDetail: 'admin.change-requests.detail',
  // --- drivers (feature admin.drivers) ---
  driversDetail: 'admin.drivers.detail',
  driversOnboard: 'admin.drivers.onboard',
  // A franchise owner onboarding a driver into their own franchise (feature admin.franchise-drivers).
  franchiseDriversOnboard: 'admin.franchise-drivers.onboard',
  // --- rides (feature admin.rides) ---
  ridesDetail: 'admin.rides.detail',
  // --- notifications (feature admin.notifications) ---
  notificationsInApp: 'admin.notifications.in-app',
  // --- finance (feature admin.finance) ---
  financeTransactionDetail: 'admin.finance.transaction-detail',
  financeTransactionInvoice: 'admin.finance.transaction-invoice',
  // --- franchise money rules and ledger (feature franchise; keys fixed by docs/FRANCHISE_CORE_API.md) ---
  franchiseFeeSchedule: 'franchise.fee_schedule',
  franchiseCommissionPlans: 'franchise.commission_plans',
  franchiseReferralPlans: 'franchise.referral_plans',
  franchisePayoutRules: 'franchise.payout_rules',
  franchiseRuleResolver: 'franchise.rule_resolver',
  franchisePayoutApprovals: 'franchise.payout_approvals',
  franchiseLedger: 'franchise.ledger',
  franchiseDriverSubscriptions: 'franchise.driver_subscriptions',
  franchiseFeeScheduleForm: 'franchise.fee_schedule.form',
  franchiseCommissionPlansForm: 'franchise.commission_plans.form',
  franchiseReferralPlansForm: 'franchise.referral_plans.form',
  franchisePayoutRulesForm: 'franchise.payout_rules.form',
  // --- cash operations: driver payouts and offline sales cash (feature cash) ---
  cashDriverPayouts: 'cash.driver_payouts',
  cashOfflineHandovers: 'cash.offline_handovers',
  cashLedgerCheck: 'cash.ledger_check',
  // --- settings & content (feature admin.config-settings) ---
  configSettingsList: 'admin.config-settings.settings',
  configSettingsDetail: 'admin.config-settings.settings-detail',
  configSettingsHistory: 'admin.config-settings.settings-history',
  configCities: 'admin.config-settings.cities',
  configVehicleTypes: 'admin.config-settings.vehicle-types',
  configBanners: 'admin.config-settings.banners',
  configFaqs: 'admin.config-settings.faqs',
  configAppVersions: 'admin.config-settings.app-versions',
  // Serviceability check (key fixed by docs/CITY_SERVICE_AREA_RADIUS_AND_FARES.md section 7.8).
  configServiceability: 'config.serviceability',
} as const satisfies Record<string, string>;

/** Key under which a route's screen key lives in its `data`. */
export const SCREEN_KEY_ROUTE_DATA = 'screenKey';

/** Prefix of the sanitised-path fallback for routes without a screen key. */
export const SCREEN_KEY_FALLBACK_PREFIX = 'admin';

/** Max length the backend accepts. */
export const SCREEN_KEY_MAX_LENGTH = 100;

/** Adds `data.screenKey` to every route whose path has an entry in {@link ADMIN_SCREEN_KEYS}. */
export function withScreenKeys(routes: Route[]): Route[] {
  const keys = ADMIN_SCREEN_KEYS as Record<string, string>;
  return routes.map((route) => {
    const key = route.path !== undefined ? keys[route.path] : undefined;
    return key ? { ...route, data: { ...route.data, [SCREEN_KEY_ROUTE_DATA]: key } } : route;
  });
}
