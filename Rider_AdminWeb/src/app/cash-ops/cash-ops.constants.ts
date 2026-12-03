import { environment } from '../../environments/environment';
import { ADMIN_SUB_SCREEN_KEYS } from '../shared/constants/screen-keys';
import { StatusTone } from '../shared/ui/ui.constants';

/** Driver payouts (Rider_DriverEarningsService, staff API) and offline sales cash (Rider_WalletService, admin API). */
export const DRIVER_PAYOUTS_URL = `${environment.gatewayUrl}/v1/driver-earnings/admin/payouts`;
export const OFFLINE_HANDOVERS_URL = `${environment.gatewayUrl}/v1/wallet/admin/sales/offline-handovers`;
export const OFFLINE_HOLDINGS_URL = `${environment.gatewayUrl}/v1/wallet/admin/sales/offline-holdings`;
export const LEDGER_CHECK_URL = `${environment.gatewayUrl}/v1/franchise/ledger/sale-checks`;

/** Header the wallet requires on every money call, and the key of one handover receipt (so a retry never records it twice). */
export const IDEMPOTENCY_KEY_HEADER = 'Idempotency-Key';
export const HANDOVER_KEY_PREFIX = 'offline-handover:';

/** Screen permission keys (mapped to privilege codes in rou-shared-lib's privilege map). */
export const CASH_OPS_PERMISSIONS = {
  driverPayouts: 'view_driver_payouts',
  offlineHandovers: 'record_offline_handover',
  ledgerCheck: 'view_ledger_check',
} as const;

/** Privilege codes of the actions (privilege.json names). */
export const CASH_OPS_PRIVILEGES = {
  payoutList: 'DRIVER_PAYOUT_LIST',
  payoutUpdate: 'DRIVER_PAYOUT_UPDATE',
  handoverCreate: 'WALLET_OFFLINE_HANDOVER_CREATE',
  holdingsList: 'WALLET_OFFLINE_SALES_HELD_LIST',
  ledgerCheck: 'FRANCHISE_SALE_CHECK_LIST',
} as const;

/** Audit screen keys (not translated, never renamed once released). */
export const CASH_OPS_SCREEN_KEYS = {
  driverPayouts: ADMIN_SUB_SCREEN_KEYS.cashDriverPayouts,
  offlineHandovers: ADMIN_SUB_SCREEN_KEYS.cashOfflineHandovers,
  ledgerCheck: ADMIN_SUB_SCREEN_KEYS.cashLedgerCheck,
} as const;

/** Payout statuses as the API stores them; shown through the label keys, the raw code when a key is missing. */
export const PAYOUT_STATUSES = ['PENDING', 'COMPLETED', 'REJECTED'] as const;
export const PAYOUT_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  PENDING: 'adminCashOps.payouts.status.PENDING',
  COMPLETED: 'adminCashOps.payouts.status.COMPLETED',
  REJECTED: 'adminCashOps.payouts.status.REJECTED',
};
export const PAYOUT_STATUS_TONES: Readonly<Record<string, StatusTone>> = {
  PENDING: 'warning',
  COMPLETED: 'success',
  REJECTED: 'danger',
};

/** Wallet apps whose sales may be paid in cash to an agent (the matrimony success fee). */
export const HANDOVER_APP_CODES = ['MATRIMONY'] as const;

/** Rows per page of the cash still held per agent. */
export const HOLDINGS_PAGE_SIZE = 20;

export const DEFAULT_PAGE_SIZE = 20;
export const PAGE_SIZE_OPTIONS = [10, 20, 50, 100] as const;
export const MAX_NOTE = 500;
export const MAX_UTR = 64;
export const MAX_REFERENCE = 100;

/** How many days the ledger check looks back by default (the trial is watched day by day). */
export const LEDGER_CHECK_DEFAULT_DAYS = 7;
/** The outcome of one event in the ledger check, as the API names it; shown through these label keys. */
export const LEDGER_CHECK_OUTCOME_LABEL_KEYS: Readonly<Record<string, string>> = {
  MATCHED: 'adminCashOps.ledgerCheck.outcome.MATCHED',
  NOT_IN_WALLET: 'adminCashOps.ledgerCheck.outcome.NOT_IN_WALLET',
  DIFFERENT: 'adminCashOps.ledgerCheck.outcome.DIFFERENT',
};
export const LEDGER_CHECK_OUTCOME_TONES: Readonly<Record<string, StatusTone>> = {
  MATCHED: 'success',
  NOT_IN_WALLET: 'neutral',
  DIFFERENT: 'danger',
};

/** The nightly Franchise-Wallet sale reconciliation runs (Rider_FranchiseService). */
export const NIGHTLY_CHECKS_URL = `${environment.gatewayUrl}/v1/franchise/ledger/sale-checks/nightly`;
/** Nightly runs shown on the ledger check (newest day first) and mismatches read per run. */
export const NIGHTLY_RUNS_PAGE_SIZE = 14;
export const NIGHTLY_MISMATCHES_PAGE_SIZE = 100;
/** Privilege codes of the nightly runs (privilege.json names). */
export const NIGHTLY_PRIVILEGES = {
  list: 'FRANCHISE_SALE_RECONCILIATION_LIST',
  read: 'FRANCHISE_SALE_RECONCILIATION_READ',
} as const;
/** Run statuses and mismatch types as the API names them; shown through these label keys, the raw code when a key is missing. */
export const NIGHTLY_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  RUNNING: 'adminCashOps.ledgerCheck.nightly.statusLabel.RUNNING',
  MATCHED: 'adminCashOps.ledgerCheck.nightly.statusLabel.MATCHED',
  MISMATCHED: 'adminCashOps.ledgerCheck.nightly.statusLabel.MISMATCHED',
  FAILED: 'adminCashOps.ledgerCheck.nightly.statusLabel.FAILED',
};
export const NIGHTLY_STATUS_TONES: Readonly<Record<string, StatusTone>> = {
  RUNNING: 'neutral',
  MATCHED: 'success',
  MISMATCHED: 'danger',
  FAILED: 'warning',
};
export const NIGHTLY_MISMATCH_LABEL_KEYS: Readonly<Record<string, string>> = {
  MISSING_IN_WALLET: 'adminCashOps.ledgerCheck.nightly.mismatchLabel.MISSING_IN_WALLET',
  MISSING_IN_FRANCHISE: 'adminCashOps.ledgerCheck.nightly.mismatchLabel.MISSING_IN_FRANCHISE',
  AMOUNT_DIFFERS: 'adminCashOps.ledgerCheck.nightly.mismatchLabel.AMOUNT_DIFFERS',
  SPLIT_DIFFERS: 'adminCashOps.ledgerCheck.nightly.mismatchLabel.SPLIT_DIFFERS',
};
