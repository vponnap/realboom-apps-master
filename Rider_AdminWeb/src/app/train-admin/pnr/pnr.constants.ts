import { StatusTone } from '../../shared/ui/ui.constants';

/** A PNR is exactly 10 digits. */
export const PNR_PATTERN = /^\d{10}$/;
export const PNR_LENGTH = 10;

/** Translation key per HTTP status for a failed lookup; other statuses fall back to ApiErrorService text. */
export const PNR_ERROR_KEYS: Readonly<Record<number, string>> = {
  400: 'adminTrainPnr.errors.invalid',
  403: 'adminTrainPnr.errors.notPermitted',
  404: 'adminTrainPnr.errors.notFound',
  429: 'adminShared.errors.rateLimited',
  502: 'adminTrainPnr.errors.irctc',
  503: 'adminTrainPnr.errors.irctc',
  504: 'adminTrainPnr.errors.irctc',
};

/** Columns of the passenger table (headings are translation keys; cell text is rendered by the screen). */
export const PNR_PASSENGER_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'passengerSerialNumber', labelKey: 'adminTrainPnr.passenger.no' },
  { key: 'bookingStatus', labelKey: 'adminTrainPnr.passenger.bookingStatus' },
  { key: 'currentStatus', labelKey: 'adminTrainPnr.passenger.currentStatus' },
  { key: 'bookingBerth', labelKey: 'adminTrainPnr.passenger.bookingBerth' },
  { key: 'currentBerth', labelKey: 'adminTrainPnr.passenger.currentBerth' },
];

/** Tone of a passenger status ("CNF", "RAC/3", "WL/12", "CAN"...), matched on its leading code. */
export const PNR_STATUS_TONES: Readonly<Record<string, StatusTone>> = {
  CNF: 'success',
  RAC: 'warning',
  WL: 'danger',
  RLWL: 'danger',
  PQWL: 'danger',
  GNWL: 'danger',
  CAN: 'neutral',
};
