import { PaymentTransaction } from './store.models';

/** Audit screen keys (never rename or translate once released). */
export const STORE_SCREEN_KEYS = {
  plans: 'store.plans',
  payments: 'store.payments',
} as const;

/** Plans read for the store (every active plan is wanted). */
export const PLANS_PAGE_SIZE = 50;

/** Payments per page of the history. */
export const PAYMENTS_PAGE_SIZE = 20;

/** Translation key of each payment status; an unknown status shows its code. */
export function paymentStatusKey(status: PaymentTransaction['status']): string {
  return `customerApp.store.paymentStatus.${status}`;
}

/** Locale for money amounts. */
export const MONEY_LOCALE = 'en-IN';

/** A plan whose length is a whole number of these is shown in months. */
export const PLAN_DAYS_PER_MONTH = 30;

/** Prefix of the translation keys of the plan cards. */
export const STORE_I18N = 'customerApp.store';
