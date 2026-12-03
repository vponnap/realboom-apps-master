import { RouAmount } from 'rou-shared-lib';

/** One driver payout request as Rider_DriverEarningsService answers it (account number masked). */
export interface DriverPayoutRow {
  id: string;
  driverId: string;
  requestedAmount: RouAmount | null;
  status: string;
  accountNumber: string | null;
  bankName: string | null;
  utrNumber: string | null;
  adminNotes: string | null;
  requestedAt: string | null;
  processedAt: string | null;
}

/** A Spring Data page (zero-based). */
export interface SpringPage<T> {
  content: T[];
  totalElements: number;
  number: number;
  size: number;
}

/** Staff decision on a payout. */
export type PayoutDecision = 'COMPLETED' | 'REJECTED';

export interface ProcessPayoutRequest {
  status: PayoutDecision;
  utrNumber?: string;
  note?: string;
}

/** Cash an agent collected for sales, handed over to the organization. */
export interface OfflineHandoverRequest {
  collectorUserId: string;
  appCode: string;
  amount: RouAmount;
  reference: string;
  note?: string;
}

/** The wallet journal the handover was booked as (only what the screen shows). */
export interface HandoverJournal {
  journalId: string;
  journalType: string;
  replayed?: boolean;
}

/** The wallet's answer envelope. */
/** The offline sales cash one agent collected, handed over and still holds for one application (amounts are `{ code, value }`). */
export interface OfflineHolding {
  collectorUserId: string;
  appCode: string;
  collected: RouAmount | null;
  handedOver: RouAmount | null;
  held: RouAmount | null;
  lastMovedAt: string | null;
}

/** A page as the wallet answers it. */
export interface WalletPage<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface WalletEnvelope<T> {
  success: boolean;
  message?: string;
  responseObject: T;
  errorCode?: string;
}

/** One event of the ledger check that does not match, and why. */
export interface LedgerCheckEvent {
  eventId: string;
  eventType: string;
  outcome: string;
  differences: string[];
}

/** The ledger-versus-Wallet comparison over a window, for the caller's organization. */
export interface LedgerCheckReport {
  from: string;
  to: string;
  checked: number;
  matched: number;
  notInWallet: number;
  different: number;
  truncated: boolean;
  events: LedgerCheckEvent[];
}

/** The franchise service's answer envelope. */
export interface FranchiseEnvelope<T> {
  success: boolean;
  message?: string;
  responseObject: T;
}

/** One page of the franchise service's lists (zero-based). */
export interface FranchisePage<T> {
  items: T[];
  page: number;
  size: number;
  totalElements: number;
}

/** One organization's nightly Franchise-Wallet sale reconciliation of one UTC day. */
export interface NightlyRun {
  id: string;
  businessDay: string;
  status: string;
  attempts: number;
  startedAt: string;
  finishedAt: string | null;
  franchiseEvents: number;
  walletEvents: number;
  matched: number;
  mismatches: number;
  truncated: boolean;
  failureReason: string | null;
}

/** Per vertical (request type) of a nightly run: what each side holds. */
export interface NightlyVertical {
  vertical: string;
  franchiseCount: number;
  franchiseGross: number;
  walletCount: number;
  walletGross: number;
  matched: number;
  mismatched: number;
}

/** One sale that does not agree; a gross is null on the side that does not have it. */
export interface NightlyMismatch {
  eventId: string;
  vertical: string;
  type: string;
  franchiseGross: number | null;
  walletGross: number | null;
  detail: string;
}

/** One nightly run with its verticals and a page of its mismatches. */
export interface NightlyRunDetail {
  run: NightlyRun;
  verticals: NightlyVertical[];
  mismatches: FranchisePage<NightlyMismatch>;
}
