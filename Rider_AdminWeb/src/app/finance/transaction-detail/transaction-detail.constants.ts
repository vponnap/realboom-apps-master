/** Translation-key based constants for the Transaction Detail screen (Rider_PaymentService data). */

export const DEFAULT_REFUND_REASON = 'Customer request';

/** Rider_PaymentService statuses a refund is allowed from (PaymentRefundService). */
export const REFUNDABLE_STATUSES: readonly string[] = ['CAPTURED', 'SETTLED'];

export type StatusTone = 'success' | 'pending' | 'failed' | 'refunded';

/** Backend PaymentStatus code -> label key and badge tone. Unknown codes show as-is with a neutral badge. */
export const PAYMENT_STATUS_META: Record<string, { labelKey: string; tone: StatusTone }> = {
  INITIATED: { labelKey: 'adminFinance.transactionDetail.status.initiated', tone: 'pending' },
  AUTHORIZED: { labelKey: 'adminFinance.transactionDetail.status.authorized', tone: 'pending' },
  CAPTURED: { labelKey: 'adminFinance.transactionDetail.status.captured', tone: 'success' },
  SETTLED: { labelKey: 'adminFinance.transactionDetail.status.settled', tone: 'success' },
  FAILED: { labelKey: 'adminFinance.transactionDetail.status.failed', tone: 'failed' },
  CANCELLED: { labelKey: 'adminFinance.transactionDetail.status.cancelled', tone: 'failed' },
  EXPIRED: { labelKey: 'adminFinance.transactionDetail.status.expired', tone: 'failed' },
  REVERSED: { labelKey: 'adminFinance.transactionDetail.status.reversed', tone: 'refunded' },
  REFUNDED: { labelKey: 'adminFinance.transactionDetail.status.refunded', tone: 'refunded' },
  PARTIALLY_REFUNDED: { labelKey: 'adminFinance.transactionDetail.status.partiallyRefunded', tone: 'refunded' },
};

export const STATUS_TONE_CLASS: Record<StatusTone, string> = {
  success: 'badge-success',
  pending: 'badge-pending',
  failed: 'badge-failed',
  refunded: 'badge-refunded',
};

/** Statuses meaning the money has been received. */
export const SUCCESS_STATUSES: readonly string[] = ['CAPTURED', 'SETTLED'];

/** Statuses a payment can still leave by itself -- asking the gateway again may change them. */
export const PENDING_STATUSES: readonly string[] = ['INITIATED', 'AUTHORIZED'];

/** Lifecycle step source (history `source`) -> label key. Unknown sources are shown as-is. */
export const TRANSITION_SOURCE_LABEL_KEYS: Record<string, string> = {
  CHECKOUT: 'adminFinance.transactionDetail.lifecycle.source.checkout',
  STATUS_POLL: 'adminFinance.transactionDetail.lifecycle.source.statusPoll',
  RECONCILE: 'adminFinance.transactionDetail.lifecycle.source.reconcile',
  SETTLEMENT: 'adminFinance.transactionDetail.lifecycle.source.settlement',
  REFUND: 'adminFinance.transactionDetail.lifecycle.source.refund',
  PAYMENT_SERVICE: 'adminFinance.transactionDetail.lifecycle.source.paymentService',
  DERIVED: 'adminFinance.transactionDetail.lifecycle.source.derived',
};

/** Backend PaymentMethod / gateway code -> label key. */
export const PAYMENT_METHOD_LABEL_KEYS: Record<string, string> = {
  CASH: 'adminFinance.transactionDetail.methods.cash',
  RAZORPAY: 'adminFinance.transactionDetail.methods.razorpay',
  UPI_DIRECT: 'adminFinance.transactionDetail.methods.upiDirect',
  PAYU: 'adminFinance.transactionDetail.methods.payu',
  TOUCAN: 'adminFinance.transactionDetail.methods.toucan',
  PINELABS: 'adminFinance.transactionDetail.methods.pinelabs',
};

export interface DetailField {
  /** Property of PaymentTransaction to show. */
  prop: string;
  labelKey: string;
  kind?: 'text' | 'date' | 'method';
}

export interface DetailSection {
  titleKey: string;
  fields: DetailField[];
}

/** Read-only sections, in display order; a section is hidden when none of its fields has a value. */
export const DETAIL_SECTIONS: DetailSection[] = [
  {
    titleKey: 'adminFinance.transactionDetail.sections.references',
    fields: [
      { prop: 'paymentId', labelKey: 'adminFinance.transactionDetail.fields.paymentId' },
      { prop: 'invoiceNumber', labelKey: 'adminFinance.transactionDetail.fields.invoiceNumber' },
      { prop: 'receiptNumber', labelKey: 'adminFinance.transactionDetail.fields.receiptNumber' },
      { prop: 'providerOrderId', labelKey: 'adminFinance.transactionDetail.fields.providerOrderId' },
      { prop: 'transactionId', labelKey: 'adminFinance.transactionDetail.fields.providerPaymentId' },
    ],
  },
  {
    titleKey: 'adminFinance.transactionDetail.sections.method',
    fields: [
      { prop: 'paymentMode', labelKey: 'adminFinance.common.mode', kind: 'method' },
      { prop: 'gateway', labelKey: 'adminFinance.payments.gateway', kind: 'method' },
    ],
  },
  {
    titleKey: 'adminFinance.transactionDetail.sections.parties',
    fields: [
      { prop: 'customerName', labelKey: 'adminFinance.payments.name' },
      { prop: 'mobile', labelKey: 'adminFinance.payments.mobile' },
      { prop: 'email', labelKey: 'adminFinance.payments.email' },
      { prop: 'rideId', labelKey: 'adminFinance.transactionDetail.fields.rideId' },
      { prop: 'userId', labelKey: 'adminFinance.transactionDetail.fields.customerId' },
      { prop: 'driverId', labelKey: 'adminFinance.transactionDetail.fields.driverId' },
    ],
  },
  {
    titleKey: 'adminFinance.transactionDetail.sections.dates',
    fields: [
      { prop: 'createdAt', labelKey: 'adminFinance.payments.created', kind: 'date' },
      { prop: 'settledAt', labelKey: 'adminFinance.transactionDetail.fields.settledAt', kind: 'date' },
      { prop: 'updatedAt', labelKey: 'adminFinance.transactionDetail.fields.updatedAt', kind: 'date' },
    ],
  },
];
