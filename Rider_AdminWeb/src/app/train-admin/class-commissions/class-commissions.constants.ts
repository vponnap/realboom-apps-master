import { RouStatTone } from 'rou-shared-lib';
import { CommissionType } from './class-commissions.models';

/** Screen permission that unlocks the add/edit/delete actions. */
export const COMMISSION_MANAGE_PERMISSION = 'manage_train_config';
/** Privilege codes (privilege.json) of the row actions; any one shows the actions column. */
export const COMMISSION_ROW_ACTION_PRIVILEGES: readonly string[] = ['TRAIN_ADMIN_COMMISSION_UPDATE', 'TRAIN_ADMIN_COMMISSION_DELETE'];

export const COMMISSION_TYPES: readonly CommissionType[] = ['flat', 'percentage'];

export const COMMISSION_CURRENCY_CODE = 'INR';
export const COMMISSION_VALUE_DIGITS = '1.0-2';

/** Columns of the commissions table (headings are translation keys; cell text is rendered by the screen). */
export const COMMISSION_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'class_code', labelKey: 'adminTrainCommissions.cols.class' },
  { key: 'commission_type', labelKey: 'adminTrainCommissions.cols.type' },
  { key: 'commission_value', labelKey: 'adminTrainCommissions.cols.value' },
  { key: 'description', labelKey: 'adminTrainCommissions.cols.description' },
];

/** Headline tiles above the list: all rules, then one per commission type. */
export interface CommissionStatCard {
  /** Commission type the tile counts, or null for every rule. */
  type: CommissionType | null;
  labelKey: string;
  icon: string;
  tone: RouStatTone;
}

export const COMMISSION_STAT_CARDS: readonly CommissionStatCard[] = [
  { type: null, labelKey: 'adminTrainCommissions.stats.total', icon: 'bi-collection', tone: 'blue' },
  { type: 'percentage', labelKey: 'adminTrainCommissions.types.percentage', icon: 'bi-percent', tone: 'green' },
  { type: 'flat', labelKey: 'adminTrainCommissions.types.flat', icon: 'bi-currency-rupee', tone: 'orange' },
];
export const DEFAULT_COMMISSION_TYPE: CommissionType = 'flat';

/** Translation key per commission type (falls back to the raw code). */
export const COMMISSION_TYPE_LABEL_KEYS: Readonly<Record<string, string>> = {
  flat: 'adminTrainCommissions.types.flat',
  percentage: 'adminTrainCommissions.types.percentage',
};

/** Mirrors Rider_TrainService AdminCommissionConstants; the server stays the authority. */
export const AC_CLASSES: readonly string[] = ['1A', 'EC', '2A', '3A', '3E', 'CC'];
export const NON_AC_CLASSES: readonly string[] = ['FC', 'SL', '2S'];
export const AC_CAP = 40;
export const NON_AC_CAP = 20;
export const PERCENTAGE_MAX = 100;
export const CLASS_CODE_MAX = 10;
export const DESCRIPTION_MAX = 200;
export const REASON_MAX = 200;
