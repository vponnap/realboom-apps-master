import { RouAmount } from 'rou-shared-lib';

/** One ride in the dispute queue as AdminAPI returns it (`GET /api/v1/admin/rides/disputes`). Money is { code, value }. */
export interface DisputedRide {
  id: string;
  /** RideService ride status code (RIDE_COMPLETED, PAYMENT_PENDING, ...). */
  status: string | null;
  cityCode: string | null;
  vehicleType: string | null;
  customerId: string | null;
  driverId: string | null;
  pickupAddress: string | null;
  dropAddress: string | null;
  pickupLat: number | null;
  pickupLng: number | null;
  /** Drop the customer booked. */
  dropLat: number | null;
  dropLng: number | null;
  /** Where the trip really ended. */
  actualDropLat: number | null;
  actualDropLng: number | null;
  estimatedFare: RouAmount | null;
  finalFare: RouAmount | null;
  waitingCharge: RouAmount | null;
  paymentMethod: string | null;
  paymentStatus: string | null;
  /** OPEN, RESOLVED_ACCEPTED, RESOLVED_ADJUSTED or RESOLVED_REFUNDED. */
  disputeStatus: string | null;
  /** EARLY_DROP_TIMEOUT, EARLY_DROP_DISPUTED_BY_CALL or COMPLETED_WITH_OVERRIDE. */
  disputeReason: string | null;
  disputeOpenedAt: string | null;
  disputeResolvedAt: string | null;
  disputeResolvedBy: string | null;
  disputeNote: string | null;
  earlyDropRequestedAt: string | null;
  createdAt: string | null;
  arrivedAtPickupAt: string | null;
  startedAt: string | null;
  completedAt: string | null;
}

/** One page of the queue as AdminAPI returns it (zero-based `page`). */
export interface DisputedRidePage {
  content: DisputedRide[];
  totalElements: number;
  totalPages: number;
  page: number;
  size: number;
}

/** How ops settle a dispute (wire values). */
export type DisputeResolution = 'ACCEPT' | 'ADJUST' | 'REFUND';

/** Body of `PATCH /api/v1/admin/rides/disputes/{rideId}`. */
export interface ResolveDisputeRequest {
  resolution: DisputeResolution;
  /** Only for ADJUST: { code, value } in the ride's currency. */
  finalFare?: RouAmount;
  note: string;
}

/** A coordinate pair. */
export interface LatLng {
  lat: number;
  lng: number;
}

/** One step of the ride timeline shown in the drawer. */
export interface DisputeTimelineStep {
  labelKey: string;
  at: string;
}
