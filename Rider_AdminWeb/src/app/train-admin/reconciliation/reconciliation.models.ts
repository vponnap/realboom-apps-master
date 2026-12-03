import { RouAmount } from 'rou-shared-lib';
export interface ReconciliationStatus {
  running: boolean;
  enabled: boolean;
  paused: boolean;
  checkIntervalMs: number;
  batchSize: number;
}

export interface ReconciliationToggle {
  message: string;
  running: boolean;
}

export type ReconciliationResult =
  | 'CONFIRMED'
  | 'FAILED'
  | 'STILL_PENDING'
  | 'MANUAL_REVIEW'
  | 'ALREADY_SETTLED'
  | 'NOT_FOUND'
  | 'CONFLICT';

export interface ReconciliationOutcome {
  bookingId: number;
  result: string;
  status: string | null;
  reconciliationStatus: string | null;
  notes: string | null;
}

export interface ReconciliationPendingItem {
  bookingId: number;
  pnr: string | null;
  capturedAt: string | null;
  amount: RouAmount | null;
}

export interface ReconciliationQueueItem {
  bookingId: number;
  clientTxnId: string | null;
  pnr: string | null;
  irctcStatus: string | null;
  reconciliationStatus: string | null;
  attemptsCount: number;
  lastCheckedAt: string | null;
  nextCheckAt: string | null;
  notes: string | null;
  createdAt: string | null;
  refundFlaggedAt: string | null;
}

export interface UnverifiedPayment {
  bookingId: number;
  clientTxnId: string | null;
  razorpayOrderId: string | null;
  amount: RouAmount | null;
  createdAt: string | null;
}

/** `PageResult` of the queue endpoint (Spring page shape, zero-based `number`). */
export interface ReconciliationQueuePageResponse {
  content: ReconciliationQueueItem[];
  totalElements: number;
  totalPages: number;
  size: number;
  number: number;
}

/** Queue page normalised to a one-based UI page. */
export interface ReconciliationQueuePage {
  items: ReconciliationQueueItem[];
  total: number;
  /** One-based. */
  page: number;
  pageSize: number;
}

export type ReconciliationTab = 'pending' | 'queue' | 'unverified';
