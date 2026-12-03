import { walletPath } from '../core/utils/wallet-host';
import { AgentLedgerAccount, WalletDirection } from './agent-wallet.models';

/** Audit screen keys (Rider_AuditService SCREEN_VIEW). Never rename or translate once released. */
export const AGENT_WALLET_SCREEN_KEYS = {
  overview: 'agent_wallet.overview',
  load: 'agent_wallet.load',
  transactions: 'agent_wallet.transactions',
  customers: 'agent_wallet.customers',
  customerStatement: 'agent_wallet.customer_statement',
  earnings: 'agent_wallet.earnings',
  team: 'agent_wallet.team',
  teamMovement: 'agent_wallet.team_movement',
  cash: 'agent_wallet.cash',
} as const;

/** Screen permission keys (rou-shared-lib ROU_PERMISSION_PRIVILEGES). */
export const AGENT_WALLET_PERMISSIONS = {
  view: 'view_agent_wallet',
  load: 'load_agent_wallet',
  customers: 'view_agent_customers',
  earnings: 'view_agent_earnings',
  team: 'distribute_team_wallet',
  teamMovement: 'view_team_movement',
  cash: 'hand_over_cash',
} as const;

/** Privilege codes (privilege.json names) of the actions on these screens. */
export const AGENT_WALLET_PRIVILEGES = {
  load: 'WALLET_AGENT_LOAD_CREATE',
  lookup: 'WALLET_AGENT_CUSTOMER_LOOKUP',
  transactions: 'WALLET_AGENT_TRANSACTION_LIST',
  customers: 'WALLET_AGENT_CUSTOMER_LIST',
  earnings: 'WALLET_AGENT_EARNINGS_LIST',
  teamList: 'WALLET_SELF_TEAM_LIST',
  teamDistribute: 'WALLET_SELF_TEAM_DISTRIBUTE_CREATE',
  teamMovement: 'WALLET_SELF_TEAM_MOVEMENT_READ',
  selfRead: 'WALLET_SELF_READ',
  cashHandoverList: 'WALLET_AGENT_CASH_HANDOVER_LIST',
  cashHandoverCreate: 'WALLET_AGENT_CASH_HANDOVER_CREATE',
  cashHandoverCancel: 'WALLET_AGENT_CASH_HANDOVER_CANCEL',
} as const;

/** Agent endpoint paths below environment.walletApiUrl (the gateway serves `/api/v1/wallet/...`). */
export const AGENT_WALLET_API = {
  summary: '/agent/me',
  apps: '/agent/apps',
  transactions: '/agent/me/transactions',
  loads: '/agent/loads',
  customers: '/agent/me/customers',
  customerStatement: (customerUserId: string) => `/agent/me/customers/${encodeURIComponent(customerUserId)}/statement`,
  customerStatementMonths: (customerUserId: string) =>
    `/agent/me/customers/${encodeURIComponent(customerUserId)}/statement/months`,
  earnings: '/agent/me/earnings',
  customerLookup: '/agent/customers/lookup',
  myWallet: '/me',
  team: '/me/team',
  teamDistributions: '/me/team/distributions',
  teamMovement: '/me/team/movement',
  cashHandovers: '/agent/cash-handovers',
  cashHandoverCancel: (id: string) => `/agent/cash-handovers/${encodeURIComponent(id)}/cancel`,
} as const;

/** Header carrying the client-generated key that makes a value-moving POST safe to retry. */
export const IDEMPOTENCY_KEY_HEADER = 'Idempotency-Key';

/** Child route paths of the agent area (relative to its mount point, /agent). */
export const AGENT_WALLET_ROUTE_PATHS = {
  overview: '',
  load: 'load',
  transactions: 'transactions',
  customers: 'customers',
  customerStatement: 'customers/:customerUserId',
  earnings: 'earnings',
  team: 'team',
  teamMovement: 'team/movement',
  cash: 'cash',
} as const;

/** Mount point of the agent area in the app router. */
export const AGENT_AREA_PATH = '/agent';

/** In-app (absolute) routes of the agent wallet screens. */
export const AGENT_WALLET_ROUTES = {
  get overview(): string {
    return walletPath(AGENT_AREA_PATH);
  },
  get load(): string {
    return walletPath(`${AGENT_AREA_PATH}/${AGENT_WALLET_ROUTE_PATHS.load}`);
  },
  get transactions(): string {
    return walletPath(`${AGENT_AREA_PATH}/${AGENT_WALLET_ROUTE_PATHS.transactions}`);
  },
  get customers(): string {
    return walletPath(`${AGENT_AREA_PATH}/${AGENT_WALLET_ROUTE_PATHS.customers}`);
  },
  /** The statement of one linked customer. */
  customerStatement(customerUserId: string): string {
    return walletPath(`${AGENT_AREA_PATH}/${AGENT_WALLET_ROUTE_PATHS.customers}/${encodeURIComponent(customerUserId)}`);
  },
  get earnings(): string {
    return walletPath(`${AGENT_AREA_PATH}/${AGENT_WALLET_ROUTE_PATHS.earnings}`);
  },
  get team(): string {
    return walletPath(`${AGENT_AREA_PATH}/${AGENT_WALLET_ROUTE_PATHS.team}`);
  },
  get teamMovement(): string {
    return walletPath(`${AGENT_AREA_PATH}/${AGENT_WALLET_ROUTE_PATHS.teamMovement}`);
  },
};

/** Query parameters the customers list passes to the load screen. */
export const LOAD_PREFILL_PARAMS = {
  customer: 'customer',
  app: 'app',
} as const;

/** Page sizes of the agent wallet lists (the API caps a page at 100). */
export const AGENT_WALLET_PAGE_SIZE_OPTIONS: number[] = [10, 20, 50];
export const AGENT_WALLET_DEFAULT_PAGE_SIZE = 20;

/** The customer lookup needs at least this many characters (phone or email). */
export const CUSTOMER_LOOKUP_MIN_LENGTH = 5;

/** A positive amount with at most 2 decimals, e.g. "500" or "500.50". */
export const AMOUNT_PATTERN = /^\d{1,13}(\.\d{1,2})?$/;
export const LOAD_NOTE_MAX_LENGTH = 250;

/** UAM access-token claim listing the applications the user is granted (app codes). */
export const APPS_TOKEN_CLAIM = 'apps';

export const LEDGER_ACCOUNTS: readonly AgentLedgerAccount[] = ['FLOAT', 'EARNINGS'];
export const WALLET_DIRECTIONS: readonly WalletDirection[] = ['CREDIT', 'DEBIT'];

/** Shown where a value is missing. */
export const EMPTY_VALUE = '—';

/** Translation key per journal type; an unknown code is shown raw. */
export const JOURNAL_TYPE_LABEL_KEYS: Readonly<Record<string, string>> = {
  AGENT_LOAD: 'agentWallet.journalTypes.AGENT_LOAD',
  ADMIN_GRANT: 'agentWallet.journalTypes.ADMIN_GRANT',
  PURCHASE: 'agentWallet.journalTypes.PURCHASE',
  CONSUME: 'agentWallet.journalTypes.CONSUME',
  HOLD: 'agentWallet.journalTypes.HOLD',
  HOLD_CAPTURE: 'agentWallet.journalTypes.HOLD_CAPTURE',
  HOLD_RELEASE: 'agentWallet.journalTypes.HOLD_RELEASE',
  REFUND: 'agentWallet.journalTypes.REFUND',
  AGENT_FLOAT_TOPUP: 'agentWallet.journalTypes.AGENT_FLOAT_TOPUP',
  AGENT_COMMISSION: 'agentWallet.journalTypes.AGENT_COMMISSION',
  ADJUSTMENT: 'agentWallet.journalTypes.ADJUSTMENT',
  REVERSAL: 'agentWallet.journalTypes.REVERSAL',
  OFFLINE_COLLECTION: 'agentWallet.journalTypes.OFFLINE_COLLECTION',
  OFFLINE_SETTLEMENT: 'agentWallet.journalTypes.OFFLINE_SETTLEMENT',
  MEMBER_TRANSFER: 'agentWallet.journalTypes.MEMBER_TRANSFER',
  RIDE_SETTLEMENT: 'agentWallet.journalTypes.RIDE_SETTLEMENT',
};

/** Translation key per entry direction; an unknown code is shown raw. */
export const DIRECTION_LABEL_KEYS: Readonly<Record<string, string>> = {
  CREDIT: 'agentWallet.directions.CREDIT',
  DEBIT: 'agentWallet.directions.DEBIT',
};

/** Translation key per agent-link source; an unknown code is shown raw. */
export const LINK_SOURCE_LABEL_KEYS: Readonly<Record<string, string>> = {
  MATRIMONY_REFERRAL: 'agentWallet.linkSources.MATRIMONY_REFERRAL',
  AGENT_CREATED_CUSTOMER: 'agentWallet.linkSources.AGENT_CREATED_CUSTOMER',
  AGENT_LOAD: 'agentWallet.linkSources.AGENT_LOAD',
  ADMIN: 'agentWallet.linkSources.ADMIN',
};

/** Translation key per account status; an unknown code is shown raw. */
export const ACCOUNT_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  ACTIVE: 'agentWallet.accountStatuses.ACTIVE',
  FROZEN: 'agentWallet.accountStatuses.FROZEN',
  CLOSED: 'agentWallet.accountStatuses.CLOSED',
};

/** Translation key per ledger tab. */
export const LEDGER_ACCOUNT_LABEL_KEYS: Readonly<Record<AgentLedgerAccount, string>> = {
  FLOAT: 'agentWallet.transactions.tabs.FLOAT',
  EARNINGS: 'agentWallet.transactions.tabs.EARNINGS',
};

/** Translation key per wallet API error code; anything else falls back to {@link GENERIC_ERROR_KEY}. */
export const WALLET_ERROR_KEYS: Readonly<Record<string, string>> = {
  INSUFFICIENT_BALANCE: 'agentWallet.errors.INSUFFICIENT_BALANCE',
  LIMIT_EXCEEDED: 'agentWallet.errors.LIMIT_EXCEEDED',
  APP_NOT_GRANTED: 'agentWallet.errors.APP_NOT_GRANTED',
  APP_NOT_ENABLED: 'agentWallet.errors.APP_NOT_ENABLED',
  CUSTOMER_NOT_FOUND: 'agentWallet.errors.CUSTOMER_NOT_FOUND',
  ACCOUNT_FROZEN: 'agentWallet.errors.ACCOUNT_FROZEN',
  DOWNSTREAM_UNAVAILABLE: 'agentWallet.errors.DOWNSTREAM_UNAVAILABLE',
  IDEMPOTENCY_CONFLICT: 'agentWallet.errors.IDEMPOTENCY_CONFLICT',
  VALIDATION_ERROR: 'agentWallet.errors.VALIDATION_ERROR',
  FORBIDDEN: 'agentWallet.errors.FORBIDDEN',
};
export const GENERIC_ERROR_KEY = 'agentWallet.errors.GENERIC';
/** HTTP status the wallet API answers when a downstream service (e.g. UAM) is unavailable. */
export const HTTP_SERVICE_UNAVAILABLE = 503;
/** HTTP status 0: the request never reached the server (offline, timeout); the same key may be retried. */
export const HTTP_NO_RESPONSE = 0;

/** Number format of displayed amounts (grouping only, no currency: credits are not money). */
export const AMOUNT_DISPLAY_LOCALE = 'en-IN';
export const AMOUNT_SCALE = 2;

/** Shown on a summary card while its figure is unknown (loading, or the summary could not be read). */
export const EMPTY_STAT = '—';

/**
 * An administrator who opens the agent screens is looking at their own (usually empty) agent wallet. Putting money
 * into an agent's account is an admin action done on the Agents screen: pick the agent there, then top up the float.
 */
export const ADMIN_AGENTS_HINT = {
  /** Shown only to someone who may top up an agent's float (privilege.json WALLET_ADMIN_AGENT_FLOAT_TOPUP). */
  privilege: 'WALLET_ADMIN_AGENT_FLOAT_TOPUP',
  get link(): string {
    return walletPath('/admin/agents');
  },
};

/** How a load can be paid for, in the order the screen offers them (cash first: an agent needs no float for it). */
export const LOAD_FUNDING_SOURCES = ['CASH_FROM_CUSTOMER', 'AGENT_FLOAT'] as const;
export const DEFAULT_LOAD_FUNDING_SOURCE = 'CASH_FROM_CUSTOMER';

/** Longest note a team distribution may carry (the API caps it too). */
export const TEAM_NOTE_MAX_LENGTH = LOAD_NOTE_MAX_LENGTH;

/** Statement lines per page of the customer statement screen. */
export const CUSTOMER_STATEMENT_PAGE_SIZE = 50;
