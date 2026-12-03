/** One SOS alert as Rider_RideService returns it (`SosAlertEntity`). */
export interface SosAlert {
  id: string;
  rideId: string | null;
  userId: string | null;
  /** CUSTOMER or DRIVER. */
  userType: string | null;
  lat: number | null;
  lng: number | null;
  message: string | null;
  /** NEW, ACKNOWLEDGED, ESCALATED or RESOLVED. */
  status: string;
  createdAt: string | null;
  escalatedAt: string | null;
  handledBy: string | null;
  handledAt: string | null;
  resolutionNote: string | null;
}

/** Target an operator can move an alert to. */
export type SosTarget = 'ACKNOWLEDGED' | 'RESOLVED';

export interface SosStatusUpdate {
  status: SosTarget;
  note?: string;
}
