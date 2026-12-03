/** Row of GET /train/admin/vikalp: a booking that opted for Vikalp alternate trains. */
export interface VikalpAllotment {
  bookingId: number;
  clientTxnId: string | null;
  pnr: string | null;
  trainName: string | null;
  journeyDate: string | null;
  optedAt: string | null;
  selectedTrains: number;
  specialTrainFlag: string | null;
  irctcMessage: string | null;
  optInCount: number;
}
