import { RouStatTone } from 'rou-shared-lib';

/** Gender filter values the server understands (blank = All) with the translation key of each label. */
export const GENDER_FILTERS: readonly { value: string; labelKey: string }[] = [
  { value: '', labelKey: 'adminShared.fields.all' },
  { value: 'Male', labelKey: 'adminTrainTravelUsers.gender.male' },
  { value: 'Female', labelKey: 'adminTrainTravelUsers.gender.female' },
  { value: 'Other', labelKey: 'adminTrainTravelUsers.gender.other' },
];

/** Translation keys per gender code as stored (the server may send the full word or a single letter). */
export const GENDER_LABEL_KEYS: Readonly<Record<string, string>> = {
  Male: 'adminTrainTravelUsers.gender.male',
  M: 'adminTrainTravelUsers.gender.male',
  Female: 'adminTrainTravelUsers.gender.female',
  F: 'adminTrainTravelUsers.gender.female',
  Other: 'adminTrainTravelUsers.gender.other',
  O: 'adminTrainTravelUsers.gender.other',
  T: 'adminTrainTravelUsers.gender.other',
};

export const SEARCH_DEBOUNCE_MS = 350;

/** Columns of the saved-passengers list (`key` is the row field the cell is rendered from). */
export const TRAVEL_USER_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'fullName', labelKey: 'adminTrainTravelUsers.cols.name' },
  { key: 'age', labelKey: 'adminTrainTravelUsers.cols.age' },
  { key: 'gender', labelKey: 'adminTrainTravelUsers.cols.gender' },
  { key: 'berthPreference', labelKey: 'adminTrainTravelUsers.cols.berth' },
  { key: 'ownerName', labelKey: 'adminTrainTravelUsers.cols.owner' },
];

/** The single headline tile above the list: total saved passengers. */
export const TRAVEL_USER_STAT_CARD: { labelKey: string; icon: string; tone: RouStatTone } = {
  labelKey: 'adminTrainTravelUsers.title',
  icon: 'bi-people-fill',
  tone: 'blue',
};
