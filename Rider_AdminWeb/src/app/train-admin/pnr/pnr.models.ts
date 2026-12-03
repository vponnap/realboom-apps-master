/** Passenger of GET /train/admin/pnr/{pnr}; other IRCTC fields pass through untyped. */
export interface PnrPassenger {
  passengerSerialNumber?: string;
  bookingStatus?: string;
  currentStatus?: string;
  bookingCoachId?: string;
  bookingBerthNo?: string;
  bookingBerthCode?: string;
  currentCoachId?: string;
  currentBerthNo?: string;
  currentBerthCode?: string;
}

/** PnrStatusResponse (flat; absent fields are omitted by the server). */
export interface PnrStatus {
  pnrNumber?: string;
  journeyDate?: string;
  trainNumber?: string;
  trainName?: string;
  journeyClass?: string;
  sourceStation?: string;
  sourceStationName?: string;
  destinationStation?: string;
  destinationStationName?: string;
  reservationUpto?: string;
  reservationUptoName?: string;
  boardingPoint?: string;
  boardingPointName?: string;
  chartStatus?: string;
  numberOfPassengers?: number;
  passengerList?: PnrPassenger[];
}
