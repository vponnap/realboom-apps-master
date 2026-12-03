import { RouAmount } from 'rou-shared-lib';

/**
 * Rider_WalletService DTOs used by the agent screens (docs/WALLET_API_CONTRACT.md, binding).
 * Amounts are `{ code, value }` (money stage 3; legacy decimal strings are still read by the amount helpers);
 * timestamps are ISO-8601 UTC strings.
 */

export type WalletAccountStatus = 'ACTIVE' | 'FROZEN' | 'CLOSED';
export type WalletDirection = 'DEBIT' | 'CREDIT';
export type WalletJournalType =
  | 'AGENT_LOAD'
  | 'ADMIN_GRANT'
  | 'PURCHASE'
  | 'CONSUME'
  | 'HOLD'
  | 'HOLD_CAPTURE'
  | 'HOLD_RELEASE'
  | 'REFUND'
  | 'AGENT_FLOAT_TOPUP'
  | 'AGENT_COMMISSION'
  | 'ADJUSTMENT'
  | 'REVERSAL'
  | 'OFFLINE_COLLECTION'
  | 'OFFLINE_SETTLEMENT'
  | 'MEMBER_TRANSFER'
  | 'RIDE_SETTLEMENT';
export type WalletJournalStatus = 'POSTED' | 'REVERSED';
export type WalletLinkSource = 'MATRIMONY_REFERRAL' | 'AGENT_CREATED_CUSTOMER' | 'AGENT_LOAD' | 'ADMIN';
/** Which agent ledger `GET /agent/me/transactions` reads. */
export type AgentLedgerAccount = 'FLOAT' | 'EARNINGS';

/** `CommonResponseObject` of Rider_WalletService. */
/** An app an agent can add credits in; `granted` is false when the agent's own access does not include it. */
/** Loading state of the wallet's app registry on a screen that offers apps. */
export type AppsLoadState = 'loading' | 'loaded' | 'failed';

export interface AgentApp {
  appCode: string;
  displayName: string;
  granted: boolean;
}

export interface WalletEnvelope<T> {
  success: boolean;
  message?: string | null;
  responseObject: T | null;
  errorCode?: string | null;
  timestamp?: string;
}

export interface WalletPage<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface AppTotals {
  appCode: string;
  totalCredit: RouAmount | null;
  totalDebit: RouAmount | null;
  lastEntryAt: string | null;
}

export interface AgentSummary {
  userId: string;
  floatAccountId: string | null;
  floatBalance: RouAmount | null;
  creditLimit: RouAmount | null;
  available: RouAmount | null;
  earningsAccountId: string | null;
  earningsBalance: RouAmount | null;
  status: WalletAccountStatus;
  floatPerApp: AppTotals[];
  earningsPerApp: AppTotals[];
}

export interface EntryView {
  entryId: string;
  journalId: string;
  journalType: WalletJournalType;
  direction: WalletDirection;
  amount: RouAmount | null;
  appCode: string;
  balanceAfter: RouAmount | null;
  postedAt: string;
  description: string | null;
  referenceType: string | null;
  referenceId: string | null;
  counterpartyUserId: string | null;
  journalStatus: WalletJournalStatus;
}

export interface AgentCustomer {
  customerUserId: string;
  linkId: string;
  appCode: string;
  source: WalletLinkSource;
  linkedAt: string;
  totalLoadedByAgent: RouAmount | null;
  totalConsumed: RouAmount | null;
  commissionGenerated: RouAmount | null;
  currentBalance: RouAmount | null;
}

export interface CustomerLookup {
  userId: string;
  displayName: string | null;
  maskedPhone: string | null;
  maskedEmail: string | null;
  apps: string[];
}

export interface JournalView {
  journalId: string;
  journalType: WalletJournalType;
  status: WalletJournalStatus;
  appCode: string;
  idempotencyKey: string;
  initiatedByUserId: string;
  initiatedByRole: string;
  subjectUserId: string | null;
  referenceType: string | null;
  referenceId: string | null;
  reversalOfJournalId: string | null;
  description: string | null;
  correlationId: string | null;
  postedAt: string;
  totalAmount: RouAmount | null;
  replayed: boolean;
}

/** Body of `POST /agent/loads`. */
export interface AgentLoadRequest {
  customerUserId: string;
  amount: RouAmount;
  appCode: string;
  note?: string;
  /** Where the value comes from: cash the agent took from the customer (no float needed) or the agent's float. */
  fundingSource: FundingSource;
}

/** `CASH_FROM_CUSTOMER`: the agent took the money in person; `AGENT_FLOAT`: it is deducted from the agent's float. */
export type FundingSource = 'CASH_FROM_CUSTOMER' | 'AGENT_FLOAT';

/** Filters of the agent's float/earnings ledger. Empty strings mean "not filtered". */
export interface AgentTransactionFilters {
  account: AgentLedgerAccount;
  app: string;
  direction: WalletDirection | '';
  from: string;
  to: string;
}

/** Filters of the commission (earnings) list. */
export interface AgentEarningsFilters {
  app: string;
  from: string;
  to: string;
}

/** What the load screen receives from the customers list (router state / query params). */
export interface AgentLoadPrefill {
  customerUserId: string;
  appCode: string | null;
}

/** One row of the overview's per-app table: float and earnings totals of one app side by side. */
export interface AgentPerAppRow {
  appCode: string;
  floatCredit: RouAmount | null;
  floatDebit: RouAmount | null;
  earningsCredit: RouAmount | null;
  lastEntryAt: string | null;
}

/** A person who reports directly to the signed-in manager, from the organization structure. */
export interface TeamMember {
  userId: string;
  displayName: string | null;
}

/** One person and the amount they receive in a team distribution. */
export interface TeamDistributionItem {
  recipientUserId: string;
  amount: RouAmount;
}

/** Body of `POST /me/team/distributions`: credits shared from the manager's own wallet, one journal, all or nothing. */
export interface TeamDistributionRequest {
  appCode: string;
  note?: string;
  items: TeamDistributionItem[];
}

/** The part of `GET /me` this app reads: the signed-in user's own wallet balance. */
export interface MyWallet {
  balance: RouAmount | null;
}

/** One person in a team's money movement; amounts are `{ code, value }`. */
export interface TeamMovementNode {
  userId: string;
  displayName: string | null;
  /** Who they report to within the tree; null for the top. */
  managerUserId: string | null;
  /** 0 for the top, 1 for their direct reports, and so on. */
  depth: number;
  balance: RouAmount | null;
  /** Credits that came from outside the team (admin grants, agent loads, purchases). */
  funded: RouAmount | null;
  /** Credits a manager shared with them. */
  received: RouAmount | null;
  /** Credits they shared with their own team. */
  shared: RouAmount | null;
  /** Credits they used (consumption less refunds). */
  spent: RouAmount | null;
  /** Their balance plus everyone below them. */
  subtreeBalance: RouAmount | null;
  /** What they and everyone below them used. */
  subtreeSpent: RouAmount | null;
}

/** Where a manager's credits went down the team: the manager first, then their team in tree order. */
export interface TeamMovementView {
  rootUserId: string;
  nodes: TeamMovementNode[];
}

/** Filters of the team movement screens; empty strings mean "not filtered". */
export interface TeamMovementFilters {
  app: string;
  from: string;
  to: string;
}

/** A cash handover request: a staff member asking to hand collected cash over to the organization. */
export interface CashHandover {
  id: string;
  collectorUserId: string;
  amount: RouAmount | null;
  note: string | null;
  status: 'PENDING' | 'CONFIRMED' | 'REJECTED' | 'CANCELLED';
  requestedAt: string;
  decidedBy: string | null;
  decidedAt: string | null;
  decisionNote: string | null;
  appCode: string | null;
  journalId: string | null;
}

/** What a staff member holds in collected cash, how much is already waiting to be handed over, and their requests. */
export interface CashHandoverSummary {
  cashInHand: RouAmount | null;
  pending: RouAmount | null;
  available: RouAmount | null;
  items: CashHandover[];
}

/** One line of a linked customer's wallet statement: a credit raised the balance, a debit lowered it. */
export interface CustomerStatementLine {
  entryId: string;
  postedAt: string;
  description: string;
  journalType: string;
  category: string;
  appCode: string | null;
  credit: RouAmount | null;
  debit: RouAmount | null;
  balanceAfter: RouAmount | null;
}

/** A linked customer's wallet for one calendar month (GET /agent/me/customers/{id}/statement). */
export interface CustomerStatement {
  period: { month: string; timezone: string };
  openingBalance: RouAmount | null;
  closingBalance: RouAmount | null;
  totals: { credits: RouAmount | null; debits: RouAmount | null; count: number };
  reconciled: boolean;
  lines: CustomerStatementLine[];
  page: number;
  size: number;
  totalLines: number;
  totalPages: number;
}

/** Months in which a linked customer's wallet has activity, newest first. */
export interface CustomerStatementMonths {
  months: { month: string; count: number }[];
}
