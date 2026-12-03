import { RouAmount } from 'rou-shared-lib';

/**
 * Rider_WalletService DTOs as fixed by docs/WALLET_API_CONTRACT.md. Amounts are `{ code, value }` (money stage 3) in
 * requests and responses, read through the shared amount helpers (which still accept legacy decimal strings);
 * timestamps are ISO-8601 UTC strings. Enum values travel to
 * and from the API untranslated (labels go through the key maps in wallet.constants.ts).
 */

export type AccountType =
  | 'CUSTOMER_WALLET'
  | 'CUSTOMER_HELD'
  | 'AGENT_FLOAT'
  | 'AGENT_EARNINGS'
  | 'SYS_ISSUANCE'
  | 'SYS_PURCHASE_CLEARING'
  | 'SYS_APP_REVENUE'
  | 'SYS_COMMISSION_EXPENSE'
  | 'SYS_EXPIRED'
  | 'SYS_ADJUSTMENT'
  | 'COLLECTOR_CASH'
  | 'SYS_CASH_RECEIVED'
  | 'SYS_WRITE_OFF';
export type OwnerType = 'CUSTOMER' | 'AGENT' | 'SYSTEM';
export type Direction = 'DEBIT' | 'CREDIT';
export type JournalType =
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
  | 'WRITE_OFF'
  | 'RIDE_SETTLEMENT';
export type JournalStatus = 'POSTED' | 'REVERSED';
export type AccountStatus = 'ACTIVE' | 'FROZEN' | 'CLOSED';
export type LinkStatus = 'ACTIVE' | 'ENDED';
export type LinkSource = 'MATRIMONY_REFERRAL' | 'AGENT_CREATED_CUSTOMER' | 'AGENT_LOAD' | 'ADMIN';
export type ReconciliationStatus = 'RUNNING' | 'PASSED' | 'FAILED';

/** `PageResult<T>` of the wallet service; `page` is zero-based. */
export interface WalletPageResult<T> {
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

export interface EntryView {
  entryId: string;
  journalId: string;
  journalType: JournalType;
  direction: Direction;
  amount: RouAmount | null;
  appCode: string;
  balanceAfter: RouAmount | null;
  postedAt: string;
  description: string | null;
  referenceType: string | null;
  referenceId: string | null;
  counterpartyUserId: string | null;
  journalStatus: JournalStatus;
}

export interface LotView {
  lotId: string;
  sourceAppCode: string;
  sourceType: string;
  sourceAgentId: string | null;
  originalAmount: RouAmount | null;
  remainingAmount: RouAmount | null;
  createdAt: string;
}

export interface AllocationView {
  lotId: string;
  sourceAppCode: string;
  sourceAgentId: string | null;
  amount: RouAmount | null;
  consumingAppCode: string;
}

export interface JournalEntryLine {
  accountId: string;
  accountNo: string;
  accountType: AccountType;
  ownerType: OwnerType;
  ownerId: string;
  direction: Direction;
  amount: RouAmount | null;
  appCode: string;
  balanceAfter: RouAmount | null;
}

export interface JournalView {
  journalId: string;
  journalType: JournalType;
  status: JournalStatus;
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

export interface JournalDetail extends JournalView {
  entries: JournalEntryLine[];
  lots: LotView[];
  allocations: AllocationView[];
}

export interface AccountView {
  accountId: string;
  accountNo: string;
  ownerType: OwnerType;
  ownerId: string;
  accountType: AccountType;
  appCode: string | null;
  normalSide: Direction;
  balance: RouAmount | null;
  creditLimit: RouAmount | null;
  status: AccountStatus;
  createdAt: string;
  updatedAt: string;
}

export interface AgentLinkView {
  linkId: string;
  customerUserId: string;
  agentUserId: string;
  appCode: string;
  source: LinkSource;
  status: LinkStatus;
  linkedAt: string;
  endedAt: string | null;
  endedBy: string | null;
}

export interface AccountAppTotals {
  accountId: string;
  perApp: AppTotals[];
}

export interface AdminUserWallet {
  userId: string;
  accounts: AccountView[];
  perAppByAccount: AccountAppTotals[];
  agentLink: AgentLinkView | null;
}

export interface ReconciliationMismatch {
  kind: string;
  ref: string;
  expected: string;
  actual: string;
}

export interface ReconciliationRun {
  runId: string;
  startedAt: string;
  finishedAt: string | null;
  status: ReconciliationStatus;
  accountsChecked: number;
  mismatchCount: number;
  mismatches: ReconciliationMismatch[];
}

export interface OverviewAppRow {
  appCode: string;
  issued: RouAmount | null;
  purchased: RouAmount | null;
  consumed: RouAmount | null;
  refunded: RouAmount | null;
  commission: RouAmount | null;
  expired: RouAmount | null;
}

export interface WalletOverview {
  customerOutstanding: RouAmount | null;
  customerHeld: RouAmount | null;
  agentFloatOutstanding: RouAmount | null;
  agentEarningsOwed: RouAmount | null;
  totalLiability: RouAmount | null;
  customerCount: number;
  agentCount: number;
  perApp: OverviewAppRow[];
  lastReconciliation: ReconciliationRun | null;
}

export interface WalletApp {
  appCode: string;
  displayName: string;
  enabled: boolean;
  canIssue: boolean;
  canConsume: boolean;
  version: number;
}

export interface AppSummaryRow {
  appCode: string;
  issued: RouAmount | null;
  purchased: RouAmount | null;
  consumed: RouAmount | null;
  refunded: RouAmount | null;
  commission: RouAmount | null;
}

export interface SettlementCell {
  sourceAppCode: string;
  consumingAppCode: string;
  amount: RouAmount | null;
}

// ---- request bodies ----

/** An active department of the organization and the user account of its head. */
export interface DepartmentHead {
  unitId: string;
  unitCode: string;
  unitName: string;
  userId: string;
  headName: string;
}

/** The organization confirms it received cash a staff member had collected. */
export interface CashSettlementRequest {
  collectorUserId: string;
  appCode: string;
  amount: RouAmount;
  note?: string;
}

/** Where a request for a second person's approval went: the Workflow change request that tracks it. */
export interface ApprovalSubmitted {
  changeRequestId: string;
  status: string;
}

export interface GrantRequest {
  userId: string;
  amount: RouAmount;
  appCode: string;
  reason: string;
}

export interface FloatTopupRequest {
  amount: RouAmount;
  appCode: string;
  reason: string;
}

export interface CreditLimitRequest {
  creditLimit: RouAmount;
  reason: string;
}

export interface AdjustmentRequest {
  accountId: string;
  /** CREDIT increases the holder's balance, DEBIT decreases it. */
  direction: Direction;
  amount: RouAmount;
  appCode: string;
  reason: string;
}

export interface ReverseRequest {
  reason: string;
}

export interface AccountStatusRequest {
  status: 'ACTIVE' | 'FROZEN';
  reason: string;
}

// ---- list filters (UI side; blank values are dropped from the query) ----

export interface AccountFilter {
  ownerType?: OwnerType | '';
  ownerId?: string;
  type?: AccountType | '';
  status?: AccountStatus | '';
  appCode?: string;
}

export interface EntryFilter {
  app?: string;
  direction?: Direction | '';
  from?: string;
  to?: string;
}

export interface JournalFilter {
  type: JournalType | '';
  app: string;
  user: string;
  agent: string;
  status: JournalStatus | '';
  /** yyyy-MM-dd (UI); sent as the start of the day, UTC. */
  from: string;
  /** yyyy-MM-dd (UI); sent as the end of the day, UTC. */
  to: string;
}

export interface DateRange {
  /** yyyy-MM-dd */
  from: string;
  /** yyyy-MM-dd */
  to: string;
}

/** An alert of the organization (see Rider_WalletService AlertView). */
export interface WalletAlert {
  id: string;
  type: string;
  appCode: string | null;
  subjectRef: string | null;
  amount: RouAmount | null;
  message: string;
  status: string;
  createdAt: string;
  notified: boolean;
  acknowledgedBy: string | null;
  acknowledgedAt: string | null;
}

/** Alerts with how many are still open. */
export interface WalletAlertList {
  open: number;
  alerts: WalletAlert[];
}

/** Who is told about alerts and the amounts that raise them; an amount of null is off. */
export interface WalletAlertSettings {
  enabled: boolean;
  recipients: string[];
  lowFloatThreshold: RouAmount | null;
  largeTransferThreshold: RouAmount | null;
}

/** Settings as sent: a null amount switches that rule off. */
export interface WalletAlertSettingsRequest {
  enabled: boolean;
  recipients: string[];
  lowFloatThreshold: RouAmount | null;
  largeTransferThreshold: RouAmount | null;
}

/** What was posted in a closed period for one app and posting type. */
export interface WalletPeriodSummaryRow {
  appCode: string;
  journalType: string;
  count: number;
  total: RouAmount | null;
}

/** A closed period. */
export interface WalletPeriodClose {
  id: string;
  periodEnd: string;
  closedBy: string;
  closedAt: string;
  note: string | null;
  summary: WalletPeriodSummaryRow[];
}

/** Close the books up to and including a day (yyyy-MM-dd). */
export interface WalletPeriodCloseRequest {
  periodEnd: string;
  note: string;
}

/** A dispute about a posting or a person's balance. */
export interface WalletDispute {
  id: string;
  journalId: string | null;
  subjectUserId: string | null;
  amount: RouAmount | null;
  reason: string;
  status: string;
  outcome: string | null;
  outcomeNote: string | null;
  raisedBy: string;
  raisedAt: string;
  resolvedBy: string | null;
  resolvedAt: string | null;
  resolutionJournalId: string | null;
}

/** Raise a dispute: blank fields are left out (a missing amount is null). */
export interface WalletDisputeRequest {
  journalId: string;
  subjectUserId: string;
  amount: RouAmount | null;
  reason: string;
}

/** Resolve a dispute; the app and amount are for a write-off only. */
export interface WalletDisputeResolutionRequest {
  outcome: string;
  note: string;
  appCode: string;
  amount: RouAmount | null;
}

/** What may still be issued in one app. */
export interface WalletTreasuryBudget {
  appCode: string;
  balance: RouAmount | null;
  updatedAt: string;
}

/** One movement of the issuing budget. */
export interface WalletTreasuryMovement {
  appCode: string;
  kind: string;
  amount: RouAmount | null;
  balanceAfter: RouAmount | null;
  actor: string;
  note: string | null;
  createdAt: string;
}

/** The organization's issuing budgets and recent movements. */
export interface WalletTreasury {
  budgets: WalletTreasuryBudget[];
  movements: WalletTreasuryMovement[];
}

/** Add to or remove from a budget; direction is ADD or REMOVE. */
export interface WalletTreasuryAllocationRequest {
  appCode: string;
  amount: RouAmount;
  direction: string;
  note: string;
}
