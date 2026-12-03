import { PageView } from '../../shared/models/api-envelopes.models';
import { RouAmount } from 'rou-shared-lib';

/** Status tabs of the bookings list (the server accepts exactly these; anything else means All). */
export type BookingTab = 'All' | 'Confirmed' | 'Pending' | 'Failed' | 'Cancelled';

export interface TrainFare {
  ticketFare: RouAmount | null;
  irctcConvenienceFee: RouAmount | null;
  irctcTotal: RouAmount | null;
  paymentFee: RouAmount | null;
  paymentFeeGst: RouAmount | null;
  paymentFeePct: number | null;
  platformCommission: RouAmount | null;
  platformGst: RouAmount | null;
}

export interface TrainPassenger {
  name: string;
  age: number;
  gender: string;
  berth: string;
  seat: string;
  status: string;
  idType: string;
  idNumber: string;
}

export interface PriceLine {
  label: string;
  price: RouAmount | null;
  subItem: boolean | null;
}

/** `TrainBookingItem` of Rider_TrainService (admin list, detail, refunds and stuck lists). */
export interface TrainBooking {
  id: string;
  pnr: string | null;
  userName: string | null;
  userPhone: string | null;
  userId: string | null;
  trainNumber: string | null;
  trainName: string | null;
  journeyDate: string | null;
  from: string | null;
  fromName: string | null;
  to: string | null;
  toName: string | null;
  travelClass: string | null;
  passengers: TrainPassenger[] | null;
  amount: RouAmount | null;
  fare: TrainFare | null;
  priceBreakdown: PriceLine[] | null;
  paymentStatus: string | null;
  paymentMethod: string | null;
  transactionId: string | null;
  razorpayOrderId: string | null;
  razorpayPaymentId: string | null;
  razorpayRefundId: string | null;
  refundEligible: boolean;
  refundAmount: RouAmount | null;
  refundedAt: string | null;
  failureReason: string | null;
  bookingStatus: string | null;
  bookingDate: string | null;
  irctcUser: string | null;
  irctcTxnId: string | null;
  boardingPoint: string | null;
  distance: number | null;
  quota: string | null;
  refundStatus: string | null;
  refundedAmount: RouAmount | null;
  refundFlaggedAt: string | null;
}

export interface BookingStatusCounts {
  All: number;
  Confirmed: number;
  Pending: number;
  Failed: number;
  Cancelled: number;
}

/** What the list endpoint answers (`TrainBookingListResponse`). */
export interface BookingListResponse {
  items: TrainBooking[];
  total: number;
  page: number;
  pageSize: number;
  statusCounts?: Partial<BookingStatusCounts> | null;
}

/** One normalised page of bookings plus the per-tab counts. */
export interface BookingListView extends PageView<TrainBooking> {
  statusCounts: BookingStatusCounts;
}

/** Filters of the bookings screen (empty string = not set). */
export interface BookingFilter {
  status: BookingTab;
  query: string;
  /** Journey date range, `yyyy-MM-dd`. */
  fromDate: string;
  toDate: string;
  travelClass: string;
  /** `''` or `All` = no restriction. */
  paymentStatus: string;
}

/** Which footer actions apply to one booking (pure function of its state, see bookingActionState). */
export interface BookingActionState {
  refundCancelled: boolean;
  refundPayment: boolean;
  syncRefund: boolean;
  reconcile: boolean;
  cancel: boolean;
  ticket: boolean;
}

/** Body of the admin cancel call. */
export interface AdminCancelBody {
  psgnToken: string;
  reason: string;
}

/** Body of the admin cancellation-charges preview. */
export interface AdminChargesBody {
  psgnToken: string;
}

/** The charges preview comes back as a free-form map (mobile-app field names); only scalar entries are shown. */
export type CancellationCharges = Record<string, unknown>;

/** One timeline entry of a booking, derived from its dates. */
export interface BookingTimelineEntry {
  labelKey: string;
  at: string;
}
