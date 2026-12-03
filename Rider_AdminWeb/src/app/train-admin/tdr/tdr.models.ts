import { RouAmount } from 'rou-shared-lib';
/** Row of GET /train/admin/tdr (a TrainBookingItem; only the fields this screen shows are modelled). */
export interface TdrBooking {
  id: string;
  pnr: string | null;
  userName: string | null;
  userPhone: string | null;
  userId: string | null;
  trainNumber: string | null;
  trainName: string | null;
  amount: RouAmount | null;
  bookingStatus: string | null;
  bookingDate: string | null;
  refundStatus: string | null;
  refundedAmount: RouAmount | null;
}

/** Row of GET /train/admin/tdr/filings (a TDR request filed with IRCTC). */
export interface TdrFiling {
  id: number;
  bookingId: number;
  clientTxnId: string | null;
  tdrReference: string | null;
  reasonIndex: string | null;
  remarks: string | null;
  status: string | null;
  refundAmount: RouAmount | null;
  filedBy: string | null;
  createdAt: string | null;
  updatedAt: string | null;
}
