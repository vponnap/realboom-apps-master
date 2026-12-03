import { RouCommonTableColumn } from 'rou-shared-lib';

import { PendingCustomer, RegistrationSource } from '../shared/models/models';
import { cellDate, cellText } from '../shared/utils/table-cells';

export const ACTIVATION_PAYMENT_REFERENCE_MAX_LENGTH = 1000;

/** Translation keys used by the screen's TypeScript (templates reference their keys directly). */
/** How many plans the picker reads; a deployment has a handful of tiers. */
export const ACTIVATION_PLANS_PAGE_SIZE = 50;

/** The "registered through" chips above the queue, in order; `null` is "all". */
export const REGISTRATION_SOURCE_FILTERS: readonly (RegistrationSource | null)[] = [null, 'SELF', 'AGENT', 'OPS'];

/** Query parameter of the queue call that narrows it to one source. */
export const SOURCE_QUERY_PARAM = 'source';

/** Translation key of a source's name (an unknown source shows as the raw code). */
export const REGISTRATION_SOURCE_KEYS: Readonly<Record<RegistrationSource, string>> = {
  SELF: 'matrimonyOps.activations.source.SELF',
  AGENT: 'matrimonyOps.activations.source.AGENT',
  OPS: 'matrimonyOps.activations.source.OPS',
};

export const ACTIVATION_I18N = {
  noProfile: 'matrimonyOps.activations.noProfile',
  columnCustomer: 'matrimonyOps.activations.columns.customer',
  columnPhone: 'matrimonyOps.activations.columns.phone',
  columnRegistered: 'matrimonyOps.activations.columns.registered',
  columnSource: 'matrimonyOps.activations.columns.source',
  activated: 'matrimonyOps.activations.toast.activated',
  activateFailed: 'matrimonyOps.activations.errors.activateFailed',
  emptyMessage: 'matrimonyOps.activations.empty',
} as const;

/** Columns of the pending-activation table; `t` translates a key in the active language. */
export function buildPendingCustomerColumns(t: (key: string) => string): RouCommonTableColumn<PendingCustomer>[] {
  return [
    {
      key: 'fullName',
      label: t(ACTIVATION_I18N.columnCustomer),
      render: (customer) => `${customer.fullName ?? t(ACTIVATION_I18N.noProfile)} · ${customer.email}`,
    },
    { key: 'phoneNumber', label: t(ACTIVATION_I18N.columnPhone), render: (customer) => cellText(customer.phoneNumber) },
    { key: 'registeredAt', label: t(ACTIVATION_I18N.columnRegistered), render: (customer) => cellDate(customer.registeredAt) },
    {
      key: 'registrationSource',
      label: t(ACTIVATION_I18N.columnSource),
      render: (customer) => {
        const source = customer.registrationSource;
        return source ? (REGISTRATION_SOURCE_KEYS[source] ? t(REGISTRATION_SOURCE_KEYS[source]) : source) : cellText(null);
      },
    },
  ];
}
