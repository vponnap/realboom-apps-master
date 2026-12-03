import { RouStatTone } from 'rou-shared-lib';
import { StatusTone } from '../shared/ui/ui.constants';
import { AdminCustomer, AdminCustomerStats } from './customers.models';

/** Columns of the customers list; `key` is the row field the cell reads when no renderer is attached. */
export const CUSTOMER_TABLE_COLUMNS: readonly { key: keyof AdminCustomer; labelKey: string }[] = [
  { key: 'name', labelKey: 'adminCustomers.cols.name' },
  { key: 'phoneNumber', labelKey: 'adminCustomers.cols.contact' },
  { key: 'city', labelKey: 'adminCustomers.cols.city' },
  { key: 'status', labelKey: 'adminCustomers.cols.status' },
  { key: 'createdAt', labelKey: 'adminCustomers.cols.joined' },
];

/** Headline tiles above the list, one per status count. */
export const CUSTOMER_STAT_CARDS: readonly { field: keyof AdminCustomerStats; labelKey: string; icon: string; tone: RouStatTone }[] = [
  { field: 'total', labelKey: 'adminCustomers.stats.total', icon: 'bi-people-fill', tone: 'blue' },
  { field: 'active', labelKey: 'adminCustomers.stats.active', icon: 'bi-person-check-fill', tone: 'green' },
  { field: 'suspended', labelKey: 'adminCustomers.stats.blocked', icon: 'bi-person-dash-fill', tone: 'orange' },
  { field: 'banned', labelKey: 'adminCustomers.stats.banned', icon: 'bi-person-x-fill', tone: 'purple' },
];

/** Account statuses Rider_CustomerService reports, in filter order. Codes go to/from the API untranslated. */
export const CUSTOMER_STATUSES: readonly string[] = ['ACTIVE', 'SUSPENDED', 'BANNED'];

export const CUSTOMER_STATUS_TONES: Readonly<Record<string, StatusTone>> = {
  ACTIVE: 'success',
  SUSPENDED: 'warning',
  BANNED: 'danger',
};

export const CUSTOMER_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  ACTIVE: 'adminCustomers.status.ACTIVE',
  SUSPENDED: 'adminCustomers.status.SUSPENDED',
  BANNED: 'adminCustomers.status.BANNED',
};

/** Statuses a customer may be blocked from / unblocked from. BANNED is set and lifted outside this screen. */
export const CUSTOMER_BLOCK_FROM: readonly string[] = ['ACTIVE'];
export const CUSTOMER_UNBLOCK_FROM: readonly string[] = ['SUSPENDED'];

/** Mirrors the server limits (AdminCustomerConstants). */
export const CUSTOMER_REASON_MAX = 1000;
export const CUSTOMER_SEARCH_MAX = 100;
export const CUSTOMER_SEARCH_DEBOUNCE_MS = 350;

/** Privilege that unlocks the status counts above the list (the list itself needs CUSTOMER_ADMIN_LIST). */
export const CUSTOMER_STATS_PRIVILEGE = 'CUSTOMER_ADMIN_STATS';

/** A temporary block ends at the close of the chosen day (UTC). */
export const CUSTOMER_BLOCK_UNTIL_TIME = 'T23:59:59Z';

export type CustomerAction = 'block' | 'unblock';
