/** Translation-key based constants for the Finance screen. Values are `adminFinance.*` keys. */

export type FinanceTab =
  | 'overview'
  | 'gst'
  | 'payouts'
  | 'invoices'
  | 'earnings'
  | 'disputes'
  | 'audit'
  | 'payments';

export interface FinanceTabDef {
  value: FinanceTab;
  labelKey: string;
}

export interface PaymentStatusFilter {
  /** Value sent to the backend (never translated). */
  v: string;
  labelKey: string;
}

export const FINANCE_TABS: FinanceTabDef[] = [
  { value: 'overview', labelKey: 'adminFinance.tabs.overview' },
  { value: 'gst', labelKey: 'adminFinance.tabs.gst' },
  { value: 'payouts', labelKey: 'adminFinance.tabs.payouts' },
  { value: 'invoices', labelKey: 'adminFinance.tabs.invoices' },
  { value: 'earnings', labelKey: 'adminFinance.tabs.earnings' },
  { value: 'disputes', labelKey: 'adminFinance.tabs.disputes' },
  { value: 'audit', labelKey: 'adminFinance.tabs.audit' },
  { value: 'payments', labelKey: 'adminFinance.tabs.payments' },
];

export const PAYMENT_STATUS_FILTERS: PaymentStatusFilter[] = [
  { v: '', labelKey: 'adminFinance.payments.filterAll' },
  { v: 'CAPTURED', labelKey: 'adminFinance.transactionDetail.status.captured' },
  { v: 'SETTLED', labelKey: 'adminFinance.transactionDetail.status.settled' },
  { v: 'INITIATED', labelKey: 'adminFinance.transactionDetail.status.initiated' },
  { v: 'FAILED', labelKey: 'adminFinance.transactionDetail.status.failed' },
  { v: 'REFUNDED', labelKey: 'adminFinance.transactionDetail.status.refunded' },
];

/** A table column: `key` is the dot-path into the row, `labelKey` the heading's translation key. */
export interface FinanceColumnDef {
  key: string;
  labelKey: string;
}

export const PAYOUT_TABLE_COLUMNS: readonly FinanceColumnDef[] = [
  { key: 'batchReference', labelKey: 'adminFinance.payouts.batchReference' },
  { key: 'payoutType', labelKey: 'adminFinance.common.type' },
  { key: 'status', labelKey: 'adminFinance.common.status' },
  { key: 'periodFrom', labelKey: 'adminFinance.common.period' },
  { key: 'totalAmount', labelKey: 'adminFinance.common.amount' },
];

export const INVOICE_TABLE_COLUMNS: readonly FinanceColumnDef[] = [
  { key: 'invoiceNumber', labelKey: 'adminFinance.invoices.invoiceNo' },
  { key: 'entityId', labelKey: 'adminFinance.invoices.entity' },
  { key: 'weekStartDate', labelKey: 'adminFinance.invoices.weekStart' },
  { key: 'status', labelKey: 'adminFinance.common.status' },
  { key: 'totalAmount', labelKey: 'adminFinance.invoices.total' },
];

export const EARNING_TABLE_COLUMNS: readonly FinanceColumnDef[] = [
  { key: 'rideId', labelKey: 'adminFinance.earnings.rideRef' },
  { key: 'weekStart', labelKey: 'adminFinance.earnings.weekDate' },
  { key: 'grossEarning', labelKey: 'adminFinance.common.gross' },
  { key: 'commission', labelKey: 'adminFinance.earnings.colCommission' },
  { key: 'netEarning', labelKey: 'adminFinance.earnings.netEarning' },
  { key: 'status', labelKey: 'adminFinance.common.status' },
];

export const DISPUTE_TABLE_COLUMNS: readonly FinanceColumnDef[] = [
  { key: 'beneficiaryId', labelKey: 'adminFinance.common.beneficiary' },
  { key: 'rideId', labelKey: 'adminFinance.common.rideId' },
  { key: 'status', labelKey: 'adminFinance.common.status' },
  { key: 'claimedAmount', labelKey: 'adminFinance.disputes.claimed' },
  { key: 'reason', labelKey: 'adminFinance.common.reason' },
  { key: 'raisedAt', labelKey: 'adminFinance.disputes.raisedOn' },
];

export const PAYMENT_TABLE_COLUMNS: readonly FinanceColumnDef[] = [
  { key: 'paymentId', labelKey: 'adminFinance.common.orderId' },
  { key: 'customerName', labelKey: 'adminFinance.common.customer' },
  { key: 'transactionAmount', labelKey: 'adminFinance.common.amount' },
  { key: 'paymentMode', labelKey: 'adminFinance.common.mode' },
  { key: 'status', labelKey: 'adminFinance.common.status' },
  { key: 'refundStatus', labelKey: 'adminFinance.payments.refundDate' },
  { key: 'createdAt', labelKey: 'adminFinance.common.date' },
];

/** Gateway name shown when a transaction carries no payment mode (a product name, never translated). */
export const PAYMENT_MODE_FALLBACK = 'Razorpay';

/** Dispute status code (upper-cased) that may still be resolved. */
export const DISPUTE_OPEN_STATUS = 'OPEN';

export type FinanceStatTone = 'blue' | 'purple' | 'orange' | 'green';

/** Icon and tone of a headline stat tile; label and value are computed by the screen. */
export interface FinanceStatTile {
  icon: string;
  tone: FinanceStatTone;
}

/** Overview tiles, in order: gross revenue, platform commission, pending payouts, GST payable. */
export const OVERVIEW_STAT_TILES: readonly FinanceStatTile[] = [
  { icon: 'bi-cash-stack', tone: 'green' },
  { icon: 'bi-send-fill', tone: 'blue' },
  { icon: 'bi-receipt-cutoff', tone: 'orange' },
  { icon: 'bi-exclamation-triangle', tone: 'purple' },
];

export interface FinanceLabelledStatTile extends FinanceStatTile {
  labelKey: string;
}

export const EARNINGS_STAT_TILES: readonly FinanceLabelledStatTile[] = [
  { labelKey: 'adminFinance.earnings.totalGross', icon: 'bi-cash-stack', tone: 'blue' },
  { labelKey: 'adminFinance.earnings.commission', icon: 'bi-percent', tone: 'orange' },
  { labelKey: 'adminFinance.earnings.netEarnings', icon: 'bi-wallet2', tone: 'green' },
];

/** Razorpay tiles, in order: total transactions, success amount, refunded, success rate. */
export const PAYMENT_STAT_TILES: readonly FinanceLabelledStatTile[] = [
  { labelKey: 'adminFinance.payments.totalTransactions', icon: 'bi-credit-card-2-front-fill', tone: 'blue' },
  { labelKey: 'adminFinance.payments.successAmount', icon: 'bi-check-circle-fill', tone: 'green' },
  { labelKey: 'adminFinance.payments.refunded', icon: 'bi-arrow-counterclockwise', tone: 'orange' },
  { labelKey: 'adminFinance.payments.successRate', icon: 'bi-graph-up-arrow', tone: 'purple' },
];

/** Lower-cased backend enum code -> display label key. Unknown codes are shown as-is. */
export const FINANCE_ENUM_LABEL_KEYS: Record<string, string> = {
  open: 'adminFinance.enums.open',
  resolved: 'adminFinance.enums.resolved',
  settled: 'adminFinance.enums.settled',
  success: 'adminFinance.enums.success',
  processed: 'adminFinance.enums.processed',
  pending: 'adminFinance.enums.pending',
  initiated: 'adminFinance.enums.initiated',
  failed: 'adminFinance.enums.failed',
  rejected: 'adminFinance.enums.rejected',
  driver: 'adminFinance.enums.driver',
  vendor: 'adminFinance.enums.vendor',
};
