import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn } from 'rou-shared-lib';

import {
  OpsPaymentTransaction,
  PaymentGatewayType,
  PaymentStatus,
  PaymentTransactionType,
} from '../shared/models/models';
import { cellAmount, cellTimestamp } from '../shared/utils/table-cells';

/** Prefix of every translation key owned by this screen. */
export const PAYMENTS_I18N = 'matrimonyOps.payments';

export const PAYMENT_STATUSES: PaymentStatus[] = [
  'CREATED',
  'PENDING',
  'SUCCEEDED',
  'FAILED',
  'CANCELLED',
  'EXPIRED',
];

/** `labelKey` is a translation key; `value` is the API code. */
export const PAYMENT_TYPES: { value: PaymentTransactionType; labelKey: string }[] = [
  { value: 'SUBSCRIPTION', labelKey: `${PAYMENTS_I18N}.types.SUBSCRIPTION` },
  { value: 'CREDIT_PACK', labelKey: `${PAYMENTS_I18N}.types.CREDIT_PACK` },
];

export const PAYMENT_GATEWAYS: PaymentGatewayType[] = ['RAZORPAY', 'PAYU', 'TOUCAN', 'DEV_LOGGING'];

/** Larger pages than the other screens: payments are scanned by reference, not read row by row. */
export const PAYMENTS_PAGE_SIZE_OPTIONS: number[] = [20, 50, 100];

export const PAYMENT_DELETED_PROFILE_KEY = `${PAYMENTS_I18N}.deletedProfile`;
/** Marker appended to the status cell of a payment that has a refund against it (translation key). */
export const PAYMENT_REFUNDED_MARKER_KEY = `${PAYMENTS_I18N}.refundedMarker`;
export const PAYMENTS_EMPTY_MESSAGE_KEY = `${PAYMENTS_I18N}.empty`;
export const PAYMENTS_LOAD_ERROR_KEY = `${PAYMENTS_I18N}.loadError`;

/**
 * Translates an API code through `<prefix>.<code>`, falling back to the raw code when the
 * bundle has no entry for it (new backend enum values must still display something).
 */
export function codeLabel(translate: TranslateService, prefix: string, code: string): string {
  const key = `${PAYMENTS_I18N}.${prefix}.${code}`;
  const label = translate.instant(key) as string;
  return label === key ? code : label;
}

/** Table columns with headings and cell text resolved through the translate service at render time. */
export function buildPaymentsColumns(translate: TranslateService): RouCommonTableColumn<OpsPaymentTransaction>[] {
  const t = (key: string): string => translate.instant(key) as string;
  return [
    {
      key: 'customerName',
      label: t(`${PAYMENTS_I18N}.columns.customer`),
      render: (payment) => `${payment.customerName ?? t(PAYMENT_DELETED_PROFILE_KEY)} · ${payment.profileId}`,
    },
    {
      key: 'productName',
      label: t(`${PAYMENTS_I18N}.columns.product`),
      render: (payment) => payment.productName ?? codeLabel(translate, 'types', payment.type),
    },
    {
      key: 'amount',
      label: t(`${PAYMENTS_I18N}.columns.amount`),
      render: (payment) => cellAmount(payment.amount),
    },
    {
      key: 'status',
      label: t(`${PAYMENTS_I18N}.columns.status`),
      render: (payment) => {
        const status = codeLabel(translate, 'statuses', payment.status);
        return payment.refund ? `${status} · ${t(PAYMENT_REFUNDED_MARKER_KEY)}` : status;
      },
    },
    {
      key: 'gatewayType',
      label: t(`${PAYMENTS_I18N}.columns.gateway`),
      render: (payment) => codeLabel(translate, 'gateways', payment.gatewayType),
    },
    {
      key: 'createdAt',
      label: t(`${PAYMENTS_I18N}.columns.started`),
      render: (payment) => cellTimestamp(payment.createdAt),
    },
  ];
}

/** Privilege codes (privilege.json) behind the change actions on this screen. */
export const PAYMENTS_PRIVILEGES = {
  recheck: 'MATRIMONY_PAYMENT_RECHECK',
  overrideStatus: 'MATRIMONY_PAYMENT_STATUS_UPDATE',
  refund: 'MATRIMONY_PAYMENT_REFUND',
} as const;
