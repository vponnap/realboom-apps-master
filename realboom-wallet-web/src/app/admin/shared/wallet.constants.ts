import { ADMIN_PERMISSIONS } from '../../core/constants/wallet-access.constants';
import { WALLET_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { StatusTone } from '../../shared/ui/ui.constants';
import {
  AccountStatus,
  AccountType,
  Direction,
  JournalStatus,
  JournalType,
  LinkSource,
  LinkStatus,
  OwnerType,
  ReconciliationStatus,
} from './wallet.models';

// ---------------------------------------------------------------------------------------------------------------
// Routes, screen keys and screen permissions of the admin area (mounted at /admin)
// ---------------------------------------------------------------------------------------------------------------

/** Child route paths below /admin (links between the screens are relative to these). */
export const ADMIN_WALLET_ROUTES = {
  overview: '',
  users: 'users',
  user: 'users/:userId',
  agents: 'agents',
  agent: 'agents/:userId',
  journals: 'journals',
  journal: 'journals/:journalId',
  systemAccounts: 'system-accounts',
  reports: 'reports',
  reconciliation: 'reconciliation',
  teamMovement: 'team-movement',
  departmentFunding: 'department-funding',
  alerts: 'alerts',
  periodClose: 'period-close',
  disputes: 'disputes',
  treasury: 'treasury',
} as const;

/**
 * Audit screen keys (Rider_AuditService SCREEN_VIEW), identical to Rider_AdminWeb's wallet screens so the audit
 * history stays continuous. Never rename or translate once released.
 */
export const ADMIN_WALLET_SCREEN_KEYS = {
  overview: 'admin.wallet',
  users: 'admin.wallet.users',
  agents: 'admin.wallet.agents',
  journals: 'admin.wallet.journals',
  systemAccounts: 'admin.wallet.system-accounts',
  reports: 'admin.wallet.reports',
  reconciliation: 'admin.wallet.reconciliation',
  teamMovement: 'admin.wallet.team-movement',
  departmentFunding: 'admin.wallet.department-funding',
  alerts: 'admin.wallet.alerts',
  periodClose: 'admin.wallet.period-close',
  disputes: 'admin.wallet.disputes',
  treasury: 'admin.wallet.treasury',
  // Detail screens report a key of their own, so the audit trail tells a list from a record. Never rename once released.
  userDetail: 'admin.wallet.user-detail',
  agentDetail: 'admin.wallet.agent-detail',
  journalDetail: 'admin.wallet.journal-detail',
} as const;

/** Screen permission keys of the admin wallet (rou-shared-lib ROU_PERMISSION_PRIVILEGES). */
export const ADMIN_WALLET_PERMISSIONS = ADMIN_PERMISSIONS;

// ---------------------------------------------------------------------------------------------------------------
// API paths (relative to Rider_WalletService's admin base, see docs/WALLET_API_CONTRACT.md)
// ---------------------------------------------------------------------------------------------------------------

export const WALLET_API = {
  overview: `${WALLET_ADMIN_URL}/overview`,
  accounts: `${WALLET_ADMIN_URL}/accounts`,
  accountEntries: (accountId: string) => `${WALLET_ADMIN_URL}/accounts/${encodeURIComponent(accountId)}/entries`,
  accountStatus: (accountId: string) => `${WALLET_ADMIN_URL}/accounts/${encodeURIComponent(accountId)}/status`,
  userWallet: (userId: string) => `${WALLET_ADMIN_URL}/users/${encodeURIComponent(userId)}/wallet`,
  teamMovement: (userId: string) => `${WALLET_ADMIN_URL}/users/${encodeURIComponent(userId)}/team-movement`,
  departmentHeads: `${WALLET_ADMIN_URL}/department-heads`,
  personNames: `${WALLET_ADMIN_URL}/people/names`,
  treasury: `${WALLET_ADMIN_URL}/treasury`,
  treasuryAllocations: `${WALLET_ADMIN_URL}/treasury/allocations`,
  disputes: `${WALLET_ADMIN_URL}/disputes`,
  disputeResolution: (id: string) => `${WALLET_ADMIN_URL}/disputes/${encodeURIComponent(id)}/resolution`,
  periodCloses: `${WALLET_ADMIN_URL}/period-closes`,
  alerts: `${WALLET_ADMIN_URL}/alerts`,
  alertAcknowledgement: (id: string) => `${WALLET_ADMIN_URL}/alerts/${encodeURIComponent(id)}/acknowledgement`,
  alertSettings: `${WALLET_ADMIN_URL}/alerts/settings`,
  cashSettlements: `${WALLET_ADMIN_URL}/cash-settlements`,
  approvalGrant: `${WALLET_ADMIN_URL}/approvals/grants`,
  approvalFloatTopup: (agentUserId: string) => `${WALLET_ADMIN_URL}/approvals/float-topups/${encodeURIComponent(agentUserId)}`,
  approvalAdjustment: `${WALLET_ADMIN_URL}/approvals/adjustments`,
  cashHandovers: `${WALLET_ADMIN_URL}/cash-handovers`,
  cashHandoverConfirm: (id: string) => `${WALLET_ADMIN_URL}/cash-handovers/${encodeURIComponent(id)}/confirm`,
  cashHandoverReject: (id: string) => `${WALLET_ADMIN_URL}/cash-handovers/${encodeURIComponent(id)}/reject`,
  journals: `${WALLET_ADMIN_URL}/journals`,
  journal: (journalId: string) => `${WALLET_ADMIN_URL}/journals/${encodeURIComponent(journalId)}`,
  journalReverse: (journalId: string) => `${WALLET_ADMIN_URL}/journals/${encodeURIComponent(journalId)}/reverse`,
  grants: `${WALLET_ADMIN_URL}/grants`,
  floatTopups: (agentUserId: string) => `${WALLET_ADMIN_URL}/agents/${encodeURIComponent(agentUserId)}/float-topups`,
  creditLimit: (agentUserId: string) => `${WALLET_ADMIN_URL}/agents/${encodeURIComponent(agentUserId)}/credit-limit`,
  adjustments: `${WALLET_ADMIN_URL}/adjustments`,
  apps: `${WALLET_ADMIN_URL}/apps`,
  reportAppSummary: `${WALLET_ADMIN_URL}/reports/app-summary`,
  reportSettlement: `${WALLET_ADMIN_URL}/reports/inter-app-settlement`,
  reconciliationRuns: `${WALLET_ADMIN_URL}/reconciliation/runs`,
} as const;

/** Header every value-moving POST carries (1-100 chars). */
export const IDEMPOTENCY_HEADER = 'Idempotency-Key';

// ---------------------------------------------------------------------------------------------------------------
// Privileges (exact names from privilege.json / design doc section 11)
// ---------------------------------------------------------------------------------------------------------------

export const WALLET_PRIVILEGES = {
  overviewRead: 'WALLET_ADMIN_OVERVIEW_READ',
  accountList: 'WALLET_ADMIN_ACCOUNT_LIST',
  accountEntryList: 'WALLET_ADMIN_ACCOUNT_ENTRY_LIST',
  userWalletRead: 'WALLET_ADMIN_USER_WALLET_READ',
  teamMovementRead: 'WALLET_ADMIN_TEAM_MOVEMENT_READ',
  departmentHeadList: 'WALLET_ADMIN_DEPARTMENT_HEAD_LIST',
  treasuryList: 'WALLET_ADMIN_TREASURY_LIST',
  treasuryAllocationCreate: 'WALLET_ADMIN_TREASURY_ALLOCATION_CREATE',
  disputeList: 'WALLET_ADMIN_DISPUTE_LIST',
  disputeCreate: 'WALLET_ADMIN_DISPUTE_CREATE',
  disputeResolutionCreate: 'WALLET_ADMIN_DISPUTE_RESOLUTION_CREATE',
  periodCloseList: 'WALLET_ADMIN_PERIOD_CLOSE_LIST',
  periodCloseCreate: 'WALLET_ADMIN_PERIOD_CLOSE_CREATE',
  alertList: 'WALLET_ADMIN_ALERT_LIST',
  alertAcknowledgementUpdate: 'WALLET_ADMIN_ALERT_ACKNOWLEDGEMENT_UPDATE',
  alertSettingsRead: 'WALLET_ADMIN_ALERT_SETTINGS_READ',
  alertSettingsUpdate: 'WALLET_ADMIN_ALERT_SETTINGS_UPDATE',
  cashSettlementCreate: 'WALLET_ADMIN_CASH_SETTLEMENT_CREATE',
  cashHandoverList: 'WALLET_ADMIN_CASH_HANDOVER_LIST',
  cashHandoverConfirm: 'WALLET_ADMIN_CASH_HANDOVER_CONFIRM',
  cashHandoverReject: 'WALLET_ADMIN_CASH_HANDOVER_REJECT',
  journalList: 'WALLET_ADMIN_JOURNAL_LIST',
  journalRead: 'WALLET_ADMIN_JOURNAL_READ',
  grantCreate: 'WALLET_ADMIN_GRANT_CREATE',
  agentFloatTopup: 'WALLET_ADMIN_AGENT_FLOAT_TOPUP',
  agentCreditLimitUpdate: 'WALLET_ADMIN_AGENT_CREDIT_LIMIT_UPDATE',
  adjustmentCreate: 'WALLET_ADMIN_ADJUSTMENT_CREATE',
  journalReverse: 'WALLET_ADMIN_JOURNAL_REVERSE',
  accountStatusUpdate: 'WALLET_ADMIN_ACCOUNT_STATUS_UPDATE',
  appList: 'WALLET_ADMIN_APP_LIST',
  reportAppSummary: 'WALLET_ADMIN_REPORT_APP_SUMMARY',
  reportSettlement: 'WALLET_ADMIN_REPORT_SETTLEMENT',
  reconciliationList: 'WALLET_ADMIN_RECONCILIATION_LIST',
} as const;

// ---------------------------------------------------------------------------------------------------------------
// Paging and limits
// ---------------------------------------------------------------------------------------------------------------

export const WALLET_PAGE_SIZE = 20;
export const WALLET_PAGE_SIZE_OPTIONS: readonly number[] = [10, 20, 50, 100];
/** Server cap on `size`. */
export const WALLET_MAX_PAGE_SIZE = 100;
/** System accounts are few (one per type and app); one large page shows them all. */
export const WALLET_SYSTEM_ACCOUNTS_PAGE_SIZE = 100;
export const WALLET_REASON_MAX = 500;
/** A reason must contain at least one non-space character (a blank reason is rejected by the service). */
export const WALLET_NON_BLANK_PATTERN = /\S/;
export const WALLET_NOTE_MAX = 200;
export const WALLET_USER_ID_MAX = 100;
export const WALLET_DISPLAY_NAME_MAX = 100;
/** Amount as typed: up to 13 integer digits and 2 decimals, no sign. */
export const WALLET_AMOUNT_PATTERN = /^\d{1,13}(\.\d{1,2})?$/;
/** App codes are UAM application codes (upper snake). */
export const WALLET_APP_CODE_PATTERN = /^[A-Z][A-Z0-9_]{1,49}$/;
export const WALLET_PERCENT_MAX = 100;
/** Time appended to a yyyy-MM-dd filter to make an inclusive UTC range. */
export const WALLET_DAY_START = 'T00:00:00Z';
export const WALLET_DAY_END = 'T23:59:59Z';
export const WALLET_SEARCH_DEBOUNCE_MS = 350;
/** Days covered by the default report range (today and the 29 days before). */
export const WALLET_REPORT_DEFAULT_DAYS = 30;

// ---------------------------------------------------------------------------------------------------------------
// Enum value lists (filter order); values go to the API untranslated
// ---------------------------------------------------------------------------------------------------------------

export const ACCOUNT_TYPES: readonly AccountType[] = [
  'CUSTOMER_WALLET', 'CUSTOMER_HELD', 'AGENT_FLOAT', 'AGENT_EARNINGS', 'SYS_ISSUANCE', 'SYS_PURCHASE_CLEARING',
  'SYS_APP_REVENUE', 'SYS_COMMISSION_EXPENSE', 'SYS_EXPIRED', 'SYS_ADJUSTMENT', 'COLLECTOR_CASH', 'SYS_CASH_RECEIVED',
  'SYS_WRITE_OFF',
];
export const SYSTEM_ACCOUNT_TYPES: readonly AccountType[] = ACCOUNT_TYPES.filter((t) => t.startsWith('SYS_'));
export const JOURNAL_TYPES: readonly JournalType[] = [
  'AGENT_LOAD', 'ADMIN_GRANT', 'PURCHASE', 'CONSUME', 'HOLD', 'HOLD_CAPTURE', 'HOLD_RELEASE', 'REFUND',
  'AGENT_FLOAT_TOPUP', 'AGENT_COMMISSION', 'ADJUSTMENT', 'REVERSAL', 'OFFLINE_COLLECTION', 'OFFLINE_SETTLEMENT', 'MEMBER_TRANSFER',
  'WRITE_OFF', 'RIDE_SETTLEMENT',
];
export const JOURNAL_STATUSES: readonly JournalStatus[] = ['POSTED', 'REVERSED'];
export const ACCOUNT_STATUSES: readonly AccountStatus[] = ['ACTIVE', 'FROZEN', 'CLOSED'];
export const DIRECTIONS: readonly Direction[] = ['CREDIT', 'DEBIT'];
export const LINK_STATUSES: readonly LinkStatus[] = ['ACTIVE', 'ENDED'];

// ---------------------------------------------------------------------------------------------------------------
// Label keys (code -> translation key). Unknown codes are shown raw (WalletLabelPipe).
// ---------------------------------------------------------------------------------------------------------------

function keysFor<T extends string>(prefix: string, codes: readonly T[]): Readonly<Record<string, string>> {
  return Object.fromEntries(codes.map((c) => [c, `${prefix}.${c}`]));
}

export const ACCOUNT_TYPE_LABEL_KEYS = keysFor('adminWallet.enums.accountType', ACCOUNT_TYPES);
export const OWNER_TYPE_LABEL_KEYS = keysFor<OwnerType>('adminWallet.enums.ownerType', ['CUSTOMER', 'AGENT', 'SYSTEM']);
export const DIRECTION_LABEL_KEYS = keysFor('adminWallet.enums.direction', DIRECTIONS);
export const JOURNAL_TYPE_LABEL_KEYS = keysFor('adminWallet.enums.journalType', JOURNAL_TYPES);
export const JOURNAL_STATUS_LABEL_KEYS = keysFor('adminWallet.enums.journalStatus', JOURNAL_STATUSES);
export const ACCOUNT_STATUS_LABEL_KEYS = keysFor('adminWallet.enums.accountStatus', ACCOUNT_STATUSES);
export const LINK_STATUS_LABEL_KEYS = keysFor('adminWallet.enums.linkStatus', LINK_STATUSES);
export const LINK_SOURCE_LABEL_KEYS = keysFor<LinkSource>('adminWallet.enums.linkSource', [
  'MATRIMONY_REFERRAL', 'AGENT_CREATED_CUSTOMER', 'AGENT_LOAD', 'ADMIN',
]);
export const RECON_STATUS_LABEL_KEYS = keysFor<ReconciliationStatus>('adminWallet.enums.reconStatus', ['RUNNING', 'PASSED', 'FAILED']);

/** Lookup used by WalletLabelPipe (`code | walletLabel: 'journalType' | translate`). */
export const WALLET_LABEL_MAPS = {
  accountType: ACCOUNT_TYPE_LABEL_KEYS,
  ownerType: OWNER_TYPE_LABEL_KEYS,
  direction: DIRECTION_LABEL_KEYS,
  journalType: JOURNAL_TYPE_LABEL_KEYS,
  journalStatus: JOURNAL_STATUS_LABEL_KEYS,
  accountStatus: ACCOUNT_STATUS_LABEL_KEYS,
  linkStatus: LINK_STATUS_LABEL_KEYS,
  linkSource: LINK_SOURCE_LABEL_KEYS,
  reconStatus: RECON_STATUS_LABEL_KEYS,
} as const;
export type WalletLabelKind = keyof typeof WALLET_LABEL_MAPS;

// ---------------------------------------------------------------------------------------------------------------
// Status tones
// ---------------------------------------------------------------------------------------------------------------

export const ACCOUNT_STATUS_TONES: Readonly<Record<string, StatusTone>> = { ACTIVE: 'success', FROZEN: 'warning', CLOSED: 'neutral' };
export const JOURNAL_STATUS_TONES: Readonly<Record<string, StatusTone>> = { POSTED: 'success', REVERSED: 'warning' };
export const LINK_STATUS_TONES: Readonly<Record<string, StatusTone>> = { ACTIVE: 'success', ENDED: 'neutral' };
export const RECON_STATUS_TONES: Readonly<Record<string, StatusTone>> = { RUNNING: 'info', PASSED: 'success', FAILED: 'danger' };
export const DIRECTION_TONES: Readonly<Record<string, StatusTone>> = { CREDIT: 'success', DEBIT: 'info' };

// ---------------------------------------------------------------------------------------------------------------
// Error codes (contract) -> translation key. Anything else falls back to ApiErrorService's generic text.
// ---------------------------------------------------------------------------------------------------------------

export const WALLET_ERROR_KEYS: Readonly<Record<string, string>> = {
  VALIDATION_ERROR: 'walletAdminShared.errors.validation',
  INSUFFICIENT_BALANCE: 'adminWallet.errors.INSUFFICIENT_BALANCE',
  ACCOUNT_FROZEN: 'adminWallet.errors.ACCOUNT_FROZEN',
  APP_NOT_ENABLED: 'adminWallet.errors.APP_NOT_ENABLED',
  APP_NOT_GRANTED: 'adminWallet.errors.APP_NOT_GRANTED',
  IDEMPOTENCY_KEY_REQUIRED: 'adminWallet.errors.IDEMPOTENCY_KEY_REQUIRED',
  IDEMPOTENCY_CONFLICT: 'adminWallet.errors.IDEMPOTENCY_CONFLICT',
  HOLD_NOT_OPEN: 'adminWallet.errors.HOLD_NOT_OPEN',
  LIMIT_EXCEEDED: 'adminWallet.errors.LIMIT_EXCEEDED',
  CUSTOMER_NOT_FOUND: 'adminWallet.errors.CUSTOMER_NOT_FOUND',
  NOT_FOUND: 'walletAdminShared.errors.notFound',
  FORBIDDEN: 'walletAdminShared.errors.forbidden',
  PURCHASE_DISABLED: 'adminWallet.errors.PURCHASE_DISABLED',
  PERIOD_CLOSED: 'adminWallet.errors.PERIOD_CLOSED',
  FOUR_EYES_REQUIRED: 'adminWallet.errors.FOUR_EYES_REQUIRED',
  TREASURY_EXHAUSTED: 'adminWallet.errors.TREASURY_EXHAUSTED',
  DOWNSTREAM_UNAVAILABLE: 'walletAdminShared.errors.unavailable',
};

// ---------------------------------------------------------------------------------------------------------------
// Overview tiles
// ---------------------------------------------------------------------------------------------------------------

export type OverviewAmountField = 'totalLiability' | 'customerOutstanding' | 'customerHeld' | 'agentFloatOutstanding' | 'agentEarningsOwed';
export type OverviewCountField = 'customerCount' | 'agentCount';
export type WalletStatIcon = 'blue' | 'green' | 'orange' | 'purple' | 'red' | 'teal';

export interface OverviewTile {
  field: OverviewAmountField | OverviewCountField;
  kind: 'amount' | 'count';
  labelKey: string;
  hintKey?: string;
  icon: string;
  tone: WalletStatIcon;
}

export const OVERVIEW_TILES: readonly OverviewTile[] = [
  { field: 'totalLiability', kind: 'amount', labelKey: 'adminWallet.overview.tiles.totalLiability', hintKey: 'adminWallet.overview.tiles.totalLiabilityHint', icon: 'bi-bank', tone: 'purple' },
  { field: 'customerOutstanding', kind: 'amount', labelKey: 'adminWallet.overview.tiles.customerOutstanding', icon: 'bi-wallet2', tone: 'blue' },
  { field: 'customerHeld', kind: 'amount', labelKey: 'adminWallet.overview.tiles.customerHeld', icon: 'bi-lock-fill', tone: 'orange' },
  { field: 'agentFloatOutstanding', kind: 'amount', labelKey: 'adminWallet.overview.tiles.agentFloat', icon: 'bi-briefcase-fill', tone: 'teal' },
  { field: 'agentEarningsOwed', kind: 'amount', labelKey: 'adminWallet.overview.tiles.agentEarnings', icon: 'bi-cash-coin', tone: 'green' },
  { field: 'customerCount', kind: 'count', labelKey: 'adminWallet.overview.tiles.customerCount', icon: 'bi-people-fill', tone: 'blue' },
  { field: 'agentCount', kind: 'count', labelKey: 'adminWallet.overview.tiles.agentCount', icon: 'bi-person-badge-fill', tone: 'teal' },
];

/** Route data key telling the user-wallet screen whether it was opened from the agents list. */
export const WALLET_MODE_ROUTE_DATA = 'walletMode';
export type WalletUserMode = 'user' | 'agent';

/** Report tabs and the privilege each needs. */
export type WalletReportTab = 'appSummary' | 'settlement';
export const WALLET_REPORT_TABS: readonly { id: WalletReportTab; labelKey: string; icon: string; privilege: string }[] = [
  { id: 'appSummary', labelKey: 'adminWallet.reports.tabs.appSummary', icon: 'bi-table', privilege: WALLET_PRIVILEGES.reportAppSummary },
  { id: 'settlement', labelKey: 'adminWallet.reports.tabs.settlement', icon: 'bi-grid-3x3', privilege: WALLET_PRIVILEGES.reportSettlement },
];

/** Names are asked for in batches: ids seen within this delay go out together, at most this many per request. */
export const PERSON_NAME_DELAY_MS = 50;
export const PERSON_NAME_BATCH_SIZE = 100;

/**
 * The admin reads that can show every organization together (they take `scope=ALL`; the server allows it to the platform
 * organization only): accounts and their entries, journals and one journal, the app summary and the inter-app settlement.
 */
export const WALLET_SCOPE_READ_PATTERN = /\/admin\/(accounts(\/[^/]+\/entries)?|journals(\/[^/]+)?|reports\/(app-summary|inter-app-settlement))$/;

/** The query parameter that asks for every organization together. */
export const WALLET_SCOPE_PARAM = { scope: 'ALL' } as const;
