import { StatusTone } from '../../shared/ui/ui.constants';
import { IrctcStatusCounts, IrctcStatusTab } from './irctc-accounts.models';

export const IRCTC_STATUS_TABS: readonly { value: IrctcStatusTab; labelKey: string }[] = [
  { value: 'All', labelKey: 'adminTrainIrctc.tabs.all' },
  { value: 'Active', labelKey: 'adminTrainIrctc.tabs.active' },
  { value: 'Deleted', labelKey: 'adminTrainIrctc.tabs.deleted' },
];

export const EMPTY_STATUS_COUNTS: IrctcStatusCounts = { All: 0, Active: 0, Deleted: 0 };

/** Row status codes as the server stores them (upper case). */
export const IRCTC_STATUS_TONES: Readonly<Record<string, StatusTone>> = {
  ACTIVE: 'success',
  DELETED: 'neutral',
};

export const IRCTC_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  ACTIVE: 'adminTrainIrctc.status.active',
  DELETED: 'adminTrainIrctc.status.deleted',
};

export const SEARCH_DEBOUNCE_MS = 350;

/** Columns of the accounts table (headings are translation keys; cell text is rendered by the screen). */
export const IRCTC_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'irctcUserLogin', labelKey: 'adminTrainIrctc.cols.login' },
  { key: 'userName', labelKey: 'adminTrainIrctc.cols.owner' },
  { key: 'userPhone', labelKey: 'adminTrainIrctc.cols.phone' },
  { key: 'isPrimary', labelKey: 'adminTrainIrctc.cols.primary' },
  { key: 'status', labelKey: 'adminTrainIrctc.cols.status' },
  { key: 'createdAt', labelKey: 'adminTrainIrctc.cols.linked' },
];

export const IRCTC_LINKED_DATE_FORMAT = 'medium';
