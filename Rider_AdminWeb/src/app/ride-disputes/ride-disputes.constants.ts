import { StatusTone } from '../shared/ui/ui.constants';
import { DisputeResolution, DisputedRide } from './ride-disputes.models';

/** AdminAPI path of the queue (relative to environment.apiUrl); one ride is `${RIDE_DISPUTES_PATH}/{rideId}`. */
export const RIDE_DISPUTES_PATH = '/admin/rides/disputes';

/** Privilege of the resolve actions (privilege.json). The list itself needs RIDE_DISPUTE_LIST (route permission). */
export const RIDE_DISPUTE_UPDATE_PRIVILEGE = 'RIDE_DISPUTE_UPDATE';

/** How often the queue refreshes while the screen is open. */
export const RIDE_DISPUTES_POLL_MS = 30000;

/** Longest note RideService stores. */
export const RIDE_DISPUTE_NOTE_MAX = 500;

/** Dispute status filter values; OPEN is the default view. */
export const RIDE_DISPUTE_OPEN = 'OPEN';
export const RIDE_DISPUTE_STATUSES: readonly string[] = [RIDE_DISPUTE_OPEN, 'RESOLVED_ACCEPTED', 'RESOLVED_ADJUSTED', 'RESOLVED_REFUNDED'];

export const RIDE_DISPUTE_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  OPEN: 'adminRideDisputes.status.OPEN',
  RESOLVED_ACCEPTED: 'adminRideDisputes.status.RESOLVED_ACCEPTED',
  RESOLVED_ADJUSTED: 'adminRideDisputes.status.RESOLVED_ADJUSTED',
  RESOLVED_REFUNDED: 'adminRideDisputes.status.RESOLVED_REFUNDED',
};

export const RIDE_DISPUTE_STATUS_TONES: Readonly<Record<string, StatusTone>> = {
  OPEN: 'danger',
  RESOLVED_ACCEPTED: 'success',
  RESOLVED_ADJUSTED: 'info',
  RESOLVED_REFUNDED: 'warning',
};

export const RIDE_DISPUTE_REASON_LABEL_KEYS: Readonly<Record<string, string>> = {
  EARLY_DROP_TIMEOUT: 'adminRideDisputes.reason.EARLY_DROP_TIMEOUT',
  EARLY_DROP_DISPUTED_BY_CALL: 'adminRideDisputes.reason.EARLY_DROP_DISPUTED_BY_CALL',
  COMPLETED_WITH_OVERRIDE: 'adminRideDisputes.reason.COMPLETED_WITH_OVERRIDE',
};

export const RIDE_PAYMENT_METHOD_LABEL_KEYS: Readonly<Record<string, string>> = {
  CASH: 'adminRideDisputes.paymentMethod.CASH',
  WALLET: 'adminRideDisputes.paymentMethod.WALLET',
  ONLINE: 'adminRideDisputes.paymentMethod.ONLINE',
  UPI: 'adminRideDisputes.paymentMethod.UPI',
  CARD: 'adminRideDisputes.paymentMethod.CARD',
};

/** Per resolution: dialog texts, button and toast keys, and dialog look. */
export interface ResolutionConfig {
  resolution: DisputeResolution;
  actionKey: string;
  titleKey: string;
  messageKey: string;
  toastKey: string;
  variant: 'primary' | 'warning' | 'danger';
  icon: string;
  buttonClass: string;
}

export const RIDE_DISPUTE_RESOLUTIONS: readonly ResolutionConfig[] = [
  {
    resolution: 'ACCEPT',
    actionKey: 'adminRideDisputes.actions.accept',
    titleKey: 'adminRideDisputes.confirm.acceptTitle',
    messageKey: 'adminRideDisputes.confirm.acceptMessage',
    toastKey: 'adminRideDisputes.toast.accepted',
    variant: 'primary',
    icon: 'bi-check2-circle',
    buttonClass: 'btn-primary',
  },
  {
    resolution: 'ADJUST',
    actionKey: 'adminRideDisputes.actions.adjust',
    titleKey: 'adminRideDisputes.confirm.adjustTitle',
    messageKey: 'adminRideDisputes.confirm.adjustMessage',
    toastKey: 'adminRideDisputes.toast.adjusted',
    variant: 'warning',
    icon: 'bi-pencil-square',
    buttonClass: 'btn-outline-primary',
  },
  {
    resolution: 'REFUND',
    actionKey: 'adminRideDisputes.actions.refund',
    titleKey: 'adminRideDisputes.confirm.refundTitle',
    messageKey: 'adminRideDisputes.confirm.refundMessage',
    toastKey: 'adminRideDisputes.toast.refunded',
    variant: 'danger',
    icon: 'bi-x-circle',
    buttonClass: 'btn-outline-danger',
  },
];

/** Keys of the resolve dialog's fields. */
export const RIDE_DISPUTE_FARE_FIELD = 'finalFare';
export const RIDE_DISPUTE_NOTE_FIELD = 'note';

/** Columns of the queue (`adminRideDisputes.cols.*`); the component formats each cell's text. */
export const RIDE_DISPUTE_TABLE_COLUMNS: readonly { key: keyof DisputedRide; labelKey: string }[] = [
  { key: 'id', labelKey: 'adminRideDisputes.cols.ride' },
  { key: 'cityCode', labelKey: 'adminRideDisputes.cols.city' },
  { key: 'customerId', labelKey: 'adminRideDisputes.cols.customer' },
  { key: 'driverId', labelKey: 'adminRideDisputes.cols.driver' },
  { key: 'actualDropLat', labelKey: 'adminRideDisputes.cols.dropGap' },
  { key: 'disputeReason', labelKey: 'adminRideDisputes.cols.reason' },
  { key: 'estimatedFare', labelKey: 'adminRideDisputes.cols.fare' },
  { key: 'waitingCharge', labelKey: 'adminRideDisputes.cols.waitingCharge' },
  { key: 'paymentMethod', labelKey: 'adminRideDisputes.cols.paymentMethod' },
  { key: 'disputeOpenedAt', labelKey: 'adminRideDisputes.cols.openedAt' },
  { key: 'disputeStatus', labelKey: 'adminRideDisputes.cols.status' },
];

/** Ride timeline rows of the drawer, in order; a step without a time is skipped. */
export const RIDE_DISPUTE_TIMELINE: readonly { field: keyof DisputedRide; labelKey: string }[] = [
  { field: 'createdAt', labelKey: 'adminRideDisputes.timeline.requested' },
  { field: 'arrivedAtPickupAt', labelKey: 'adminRideDisputes.timeline.arrived' },
  { field: 'startedAt', labelKey: 'adminRideDisputes.timeline.started' },
  { field: 'earlyDropRequestedAt', labelKey: 'adminRideDisputes.timeline.earlyDrop' },
  { field: 'completedAt', labelKey: 'adminRideDisputes.timeline.completed' },
  { field: 'disputeOpenedAt', labelKey: 'adminRideDisputes.timeline.disputeOpened' },
  { field: 'disputeResolvedAt', labelKey: 'adminRideDisputes.timeline.disputeResolved' },
];

/** Shown for an empty value. */
export const RIDE_DISPUTE_NO_VALUE = '—';

/** Distances below this many metres are shown in metres, above in km. */
export const RIDE_DISPUTE_METRES_LIMIT = 1000;

/** Mean Earth radius used for the straight-line distance between the booked and the real drop. */
export const EARTH_RADIUS_M = 6371000;

/** Google Maps directions link base (no new map library: the browser opens Maps). */
export const GOOGLE_MAPS_DIRECTIONS_URL = 'https://www.google.com/maps/dir/?api=1';
