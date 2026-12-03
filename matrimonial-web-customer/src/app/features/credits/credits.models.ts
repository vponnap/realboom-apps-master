import { RouAmount } from 'rou-shared-lib';

/** Rider_WalletService CommonResponseObject envelope (only the fields this app reads). */
export interface WalletEnvelope<T> {
  success?: boolean;
  message?: string;
  responseObject?: T;
}

/** Credits in and out for one application. Amounts are { code, value } in the ledger currency. */
export interface AppTotals {
  appCode: string;
  totalCredit: RouAmount | null;
  totalDebit: RouAmount | null;
  lastEntryAt?: string | null;
}

/** The member's wallet (Rider_WalletService WalletSummary). */
export interface WalletSummary {
  userId: string;
  status: string;
  balance: RouAmount | null;
  held: RouAmount | null;
  perApp: AppTotals[];
}

/** One line of the member's credit history (EntryView). */
export interface WalletEntry {
  entryId: string;
  journalId: string;
  journalType: string;
  direction: 'CREDIT' | 'DEBIT' | string;
  amount: RouAmount | null;
  appCode: string;
  balanceAfter: RouAmount | null;
  postedAt?: string | null;
  description?: string | null;
}

/** One page of history. */
export interface WalletEntryPage {
  content: WalletEntry[];
  last?: boolean;
  totalElements?: number;
}
