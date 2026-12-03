/** Columns of the Vikalp opt-ins list (`key` is the row field the cell is rendered from). */
export const VIKALP_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'pnr', labelKey: 'adminTrainVikalp.cols.pnr' },
  { key: 'clientTxnId', labelKey: 'adminTrainVikalp.cols.booking' },
  { key: 'trainName', labelKey: 'adminTrainVikalp.cols.train' },
  { key: 'journeyDate', labelKey: 'adminTrainVikalp.cols.journey' },
  { key: 'optedAt', labelKey: 'adminTrainVikalp.cols.optedAt' },
  { key: 'selectedTrains', labelKey: 'adminTrainVikalp.cols.trains' },
  { key: 'specialTrainFlag', labelKey: 'adminTrainVikalp.cols.special' },
  { key: 'irctcMessage', labelKey: 'adminTrainVikalp.cols.message' },
  { key: 'optInCount', labelKey: 'adminTrainVikalp.cols.optIns' },
];

/** Angular `formatDate` patterns of the date cells. */
export const VIKALP_DATE_FORMAT = 'mediumDate';
export const VIKALP_DATE_TIME_FORMAT = 'medium';

/** Value of `specialTrainFlag` meaning special trains were included in the opt-in. */
export const VIKALP_SPECIAL_TRAIN_INCLUDED = '1';
