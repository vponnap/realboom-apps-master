import { StatusTone } from '../shared/ui/ui.constants';
import { SosAlert } from './sos.models';

/** Columns of the alerts list (`adminSos.cols.*`); the component formats each cell's text. */
export const SOS_TABLE_COLUMNS: readonly { key: keyof SosAlert; labelKey: string }[] = [
  { key: 'createdAt', labelKey: 'adminSos.cols.raised' },
  { key: 'rideId', labelKey: 'adminSos.cols.ride' },
  { key: 'userType', labelKey: 'adminSos.cols.raisedBy' },
  { key: 'lat', labelKey: 'adminSos.cols.location' },
  { key: 'message', labelKey: 'adminSos.cols.message' },
  { key: 'status', labelKey: 'adminSos.cols.status' },
  { key: 'handledAt', labelKey: 'adminSos.cols.handled' },
];

/** How often the list refreshes while the screen is open. */
export const SOS_POLL_MS = 15000;

export const SOS_STATUSES: readonly string[] = ['NEW', 'ACKNOWLEDGED', 'ESCALATED', 'RESOLVED'];
export const SOS_USER_TYPES: readonly string[] = ['CUSTOMER', 'DRIVER'];

/** Statuses an alert may be acknowledged from / resolved from (mirrors the server rules). */
export const SOS_ACKNOWLEDGE_FROM: readonly string[] = ['NEW', 'ESCALATED'];
export const SOS_RESOLVE_FROM: readonly string[] = ['NEW', 'ACKNOWLEDGED', 'ESCALATED'];

export const SOS_NOTE_MAX = 500;

export const SOS_STATUS_TONES: Readonly<Record<string, StatusTone>> = {
  NEW: 'danger',
  ESCALATED: 'danger',
  ACKNOWLEDGED: 'warning',
  RESOLVED: 'success',
};

export const SOS_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  NEW: 'adminSos.status.NEW',
  ACKNOWLEDGED: 'adminSos.status.ACKNOWLEDGED',
  ESCALATED: 'adminSos.status.ESCALATED',
  RESOLVED: 'adminSos.status.RESOLVED',
};

export const SOS_USER_TYPE_LABEL_KEYS: Readonly<Record<string, string>> = {
  CUSTOMER: 'adminSos.userType.CUSTOMER',
  DRIVER: 'adminSos.userType.DRIVER',
};

/** Opens a coordinate in the maps site; the numbers come from the alert, never from user input. */
export function sosMapUrl(lat: number, lng: number): string {
  return `https://maps.google.com/?q=${lat},${lng}`;
}
