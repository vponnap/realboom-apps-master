import { Injectable, inject } from '@angular/core';
import { RouAmount, RouAmountLike, formatLocaleInZone, rouAmountCode, rouAmountValue, rouMoneyText } from 'rou-shared-lib';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { EnvelopeHttpService } from '../../shared/services/envelope-http.service';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { QueryParams } from '../../shared/models/api-envelopes.models';
import {
  AdminCancelBody,
  AdminChargesBody,
  BookingActionState,
  BookingFilter,
  BookingListResponse,
  BookingListView,
  BookingTimelineEntry,
  CancellationCharges,
  PriceLine,
  TrainBooking,
} from './bookings.models';
import {
  ADMIN_CANCEL_ENABLED,
  CANCEL_PENDING_STATUS,
  CURRENCY_CODE,
  MONEY_LOCALE,
  BOOKING_EXPORT_FALLBACK_NAME,
  EMPTY_STATUS_COUNTS,
  FARE_TOTAL_LABEL_PATTERN,
  FILTER_ALL,
  PSGN_NO,
  PSGN_TOKEN_LENGTH,
  PSGN_YES,
  TICKET_FALLBACK_NAME,
} from './bookings.constants';

const BOOKINGS_URL = `${TRAIN_ADMIN_URL}/bookings`;

/** Filter params shared by the list and the export (blank values are dropped by the HTTP client). */
export function bookingFilterParams(filter: BookingFilter): QueryParams {
  return {
    status: filter.status === FILTER_ALL ? undefined : filter.status,
    query: filter.query.trim(),
    fromDate: filter.fromDate,
    toDate: filter.toDate,
    travelClass: filter.travelClass,
    paymentStatus: !filter.paymentStatus || filter.paymentStatus === FILTER_ALL ? undefined : filter.paymentStatus,
  };
}

/** Maps the raw list answer to a page view with complete tab counts (missing counts become 0). */
export function toBookingListView(raw: BookingListResponse | null | undefined, requestedPage: number, requestedSize: number): BookingListView {
  const items = raw?.items ?? [];
  const total = raw?.total ?? items.length;
  const pageSize = raw?.pageSize || requestedSize;
  return {
    items,
    total,
    page: raw?.page || requestedPage,
    pageSize,
    totalPages: Math.max(1, Math.ceil(total / Math.max(pageSize, 1))),
    statusCounts: { ...EMPTY_STATUS_COUNTS, ...(raw?.statusCounts ?? {}) },
  };
}

/** `YNNNNN`-style token: one flag per passenger position, padded with N to six. */
export function buildPassengerToken(selected: readonly boolean[]): string {
  const flags = Array.from({ length: PSGN_TOKEN_LENGTH }, (_, i) => (selected[i] ? PSGN_YES : PSGN_NO));
  return flags.join('');
}

/** Which actions the booking's state allows (permission checks are the caller's job). */
export function bookingActionState(b: TrainBooking): BookingActionState {
  const notRefunded = b.refundStatus !== 'REFUNDED';
  const paid = b.paymentStatus === 'Paid';
  const refundInFlight = b.refundStatus === 'PENDING' || b.refundStatus === 'PROCESSING';
  return {
    refundCancelled: b.bookingStatus === 'Cancelled' && notRefunded,
    refundPayment: (b.bookingStatus === 'Failed' || b.bookingStatus === 'Pending') && paid && notRefunded,
    syncRefund: refundInFlight,
    reconcile: b.bookingStatus === 'Pending',
    cancel: ADMIN_CANCEL_ENABLED && b.bookingStatus === 'Confirmed' && !!b.pnr && (b.passengers?.length ?? 0) > 0,
    ticket: b.bookingStatus === 'Confirmed' && !!b.pnr,
  };
}

/** Fare rows to list: everything except the total-like labels (those become the footer). */
export function fareRows(lines: readonly PriceLine[] | null | undefined): PriceLine[] {
  return (lines ?? []).filter((l) => !FARE_TOTAL_LABEL_PATTERN.test(l.label ?? ''));
}

/** Booking date, refund flag and refund date as a chronological timeline (entries without a date are skipped). */
export function bookingTimeline(b: TrainBooking): BookingTimelineEntry[] {
  const entries: BookingTimelineEntry[] = [];
  if (b.bookingDate) entries.push({ labelKey: 'adminTrainBookings.timeline.booked', at: b.bookingDate });
  if (b.refundFlaggedAt) entries.push({ labelKey: 'adminTrainBookings.timeline.refundFlagged', at: b.refundFlaggedAt });
  if (b.refundedAt) entries.push({ labelKey: 'adminTrainBookings.timeline.refunded', at: b.refundedAt });
  return entries.sort((a, c) => a.at.localeCompare(c.at));
}

/** Scalar entries of the free-form charges map, in the server's order. */
export function chargeEntries(charges: CancellationCharges | null | undefined): { key: string; value: string }[] {
  if (!charges) return [];
  return Object.entries(charges)
    .filter(([, v]) => v !== null && v !== undefined && (typeof v !== 'object' || isAmountObject(v)))
    .map(([key, v]) => ({ key, value: isAmountObject(v) ? formatTrainMoney(v) : String(v) }));
}

/** Rider_TrainService admin booking list, detail, export and on-behalf actions (`/admin/bookings`). */
@Injectable({ providedIn: 'root' })
export class TrainBookingsService {
  private readonly api = inject(EnvelopeHttpService);

  /** `uiPage` is one-based (the train service is one-based too). */
  list(uiPage: number, pageSize: number, filter: BookingFilter): Observable<BookingListView> {
    return this.api
      .get<BookingListResponse>('train', BOOKINGS_URL, { page: uiPage, pageSize, ...bookingFilterParams(filter) })
      .pipe(map((raw) => toBookingListView(raw, uiPage, pageSize)));
  }

  byId(id: string | number): Observable<TrainBooking> {
    return this.api.get<TrainBooking>('train', `${BOOKINGS_URL}/${encodeURIComponent(String(id))}`);
  }

  /** Saves the filtered bookings as CSV (server cap 50,000 rows); emits the file name. */
  exportCsv(filter: BookingFilter): Observable<string> {
    return this.api.download(`${BOOKINGS_URL}/export`, BOOKING_EXPORT_FALLBACK_NAME, bookingFilterParams(filter));
  }

  /** Saves the ticket PDF (only ticketed bookings; the server answers 422 otherwise). */
  downloadTicket(id: string | number): Observable<string> {
    return this.api.download(`${BOOKINGS_URL}/${encodeURIComponent(String(id))}/ticket.pdf`, TICKET_FALLBACK_NAME);
  }

  /** Read-only fee preview for the passengers flagged in the token. */
  cancellationCharges(id: string | number, psgnToken: string): Observable<CancellationCharges> {
    const body: AdminChargesBody = { psgnToken };
    return this.api.post<CancellationCharges, AdminChargesBody>(
      'train',
      `${BOOKINGS_URL}/${encodeURIComponent(String(id))}/cancellation-charges`,
      body,
    );
  }

  /** Cancels on the customer's behalf (a reason is mandatory). The refund stays a separate admin action. */
  cancel(id: string | number, psgnToken: string, reason: string): Observable<CancellationCharges> {
    const body: AdminCancelBody = { psgnToken, reason: reason.trim() };
    return this.api.post<CancellationCharges, AdminCancelBody>(
      'train',
      `${BOOKINGS_URL}/${encodeURIComponent(String(id))}/cancel`,
      body,
    );
  }
}

/** True when the cancel answer says IRCTC has not confirmed yet (HTTP 202; reconciliation settles it later). */
export function isCancelPending(data: CancellationCharges | null | undefined): boolean {
  return data?.['status'] === CANCEL_PENDING_STATUS;
}

/**
 * An amount for key/value rows and table cells, with its own currency (INR when it arrives as a legacy bare number); "" for none.
 * Accepts the `{ code, value }` amount the service now sends and the old number / numeric text during a rolling deploy.
 */
export function formatTrainMoney(amount: RouAmountLike, locale: string = MONEY_LOCALE): string {
  return rouMoneyText(rouAmountValue(amount), rouAmountCode(amount, CURRENCY_CODE), locale);
}

/** Whether a free-form value is a `{ code, value }` amount. */
function isAmountObject(value: unknown): value is RouAmount {
  return typeof value === 'object' && value !== null && 'value' in value && 'code' in value;
}

/** Local date-time for key/value rows ("" when missing, the raw text when unparsable). */
export function formatDateTime(value: string | null | undefined, zone?: string | null): string {
  if (!value) return '';
  return formatLocaleInZone(value, 'datetime', undefined, undefined, zone) || value;
}
