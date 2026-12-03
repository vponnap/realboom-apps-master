import { RouAmount } from 'rou-shared-lib';

export interface RideUser {
  id: string;
  name: string;
  phone?: string;
  email?: string;
}

export interface RideDriver {
  id: string;
  name: string;
  phone?: string;
  vehicleNumber?: string;
  vehicleModel?: string;
}

/** One row of the rides list (GET /admin/rides). The detail endpoint returns the same shape with more filled in. */
export interface Ride {
  id: string;
  userId?: string;
  driverId?: string | null;
  vehicleId?: string | null;
  user?: RideUser | null;
  driver?: RideDriver | null;
  pickupAddress: string;
  dropAddress: string;
  pickupLat?: number | null;
  pickupLng?: number | null;
  dropLat?: number | null;
  dropLng?: number | null;
  vehicleType: string;
  distanceKm?: number | null;
  /** Money is { code, value } (money stage 3); a legacy bare number is still read through rouAmountValue / rouMoney. */
  baseFare?: RouAmount | null;
  totalFare?: RouAmount | null;
  tipAmount?: RouAmount | null;
  cancellationFee?: RouAmount | null;
  surgeMultiplier?: number;
  fareOverridden?: boolean;
  overriddenFare?: RouAmount | null;
  overrideReason?: string | null;
  cancelReason?: string | null;
  cancelledBy?: string | null;
  polyline?: string | null;
  status: string;
  requestedAt?: string | null;
  startedAt?: string | null;
  completedAt?: string | null;
  createdAt: string;
  updatedAt?: string | null;
}

export interface RidesResponse {
  content: Ride[];
  totalElements: number;
  currentPage: number;
  pageSize: number;
}

/** One step of the ride timeline on the detail page. */
export interface RideTimelineStep {
  labelKey: string;
  value: string;
  tone: 'created' | 'started' | 'completed';
}
