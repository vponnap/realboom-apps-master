/** Shared constants of the train operations area (screen-specific ones live in each screen's own constants file). */
import { StatusTone } from '../shared/ui/ui.constants';

/** Page-size choices for train tables (server cap is 100). */
export const TRAIN_PAGE_SIZE_OPTIONS: readonly number[] = [10, 20, 50, 100];
export const TRAIN_DEFAULT_PAGE_SIZE = 20;

/** Tone per booking display status (the capitalised codes Rider_TrainService sends). */
export const TRAIN_BOOKING_STATUS_TONES: Readonly<Record<string, StatusTone>> = {
  Confirmed: 'success',
  Pending: 'warning',
  Failed: 'danger',
  Cancelled: 'neutral',
};

/** Translation key (adminTrain.enums.*) per booking display status; fall back to the raw code when absent. */
export const TRAIN_BOOKING_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  Confirmed: 'adminTrain.enums.confirmed',
  Pending: 'adminTrain.enums.pending',
  Failed: 'adminTrain.enums.failed',
  Cancelled: 'adminTrain.enums.cancelled',
};
