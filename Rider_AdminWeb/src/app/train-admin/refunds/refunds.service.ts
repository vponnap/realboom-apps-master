import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { EnvelopeHttpService } from '../../shared/services/envelope-http.service';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { TrainBooking } from '../bookings/bookings.models';
import { CancellationRefundResult, RefundActionResult, RefundFilter, RefundsSyncResult } from './refunds.models';

const REFUNDS_URL = `${TRAIN_ADMIN_URL}/refunds`;

/** Case-insensitive match of `query` against PNR, booking id, user name and phone (the list is client-searched). */
export function matchesRefundQuery(row: TrainBooking, query: string): boolean {
  const q = query.trim().toLowerCase();
  if (!q) return true;
  return [row.pnr, row.id, row.userName, row.userPhone].some((v) => (v ?? '').toLowerCase().includes(q));
}

/** Refund list, stuck list and manual refund / sync actions of Rider_TrainService (`/admin/refunds`). */
@Injectable({ providedIn: 'root' })
export class TrainRefundsService {
  private readonly api = inject(EnvelopeHttpService);

  list(filter: RefundFilter): Observable<TrainBooking[]> {
    return this.api
      .get<TrainBooking[] | null>('train', REFUNDS_URL, {
        refundStatus: filter.refundStatus,
        flagged: filter.flagged ? true : undefined,
      })
      .pipe(map((rows) => rows ?? []));
  }

  /** Paid bookings that never got a ticket. */
  stuck(): Observable<TrainBooking[]> {
    return this.api.get<TrainBooking[] | null>('train', `${REFUNDS_URL}/stuck`).pipe(map((rows) => rows ?? []));
  }

  /** Settles every refund that is still PROCESSING. */
  syncAll(): Observable<RefundsSyncResult> {
    return this.api.post<RefundsSyncResult>('train', `${REFUNDS_URL}/sync`);
  }

  /** Re-checks one booking with IRCTC; the controller answers the refreshed booking. */
  syncOne(id: string | number): Observable<TrainBooking> {
    return this.api.post<TrainBooking>('train', `${REFUNDS_URL}/${encodeURIComponent(String(id))}/sync`);
  }

  /** Refunds the whole payment of a booking that never got a ticket (idempotent). */
  refundPayment(id: string | number): Observable<RefundActionResult> {
    return this.api.post<RefundActionResult>('train', `${REFUNDS_URL}/${encodeURIComponent(String(id))}`);
  }

  /** Refunds what IRCTC's cancellation says is owed, minus anything already refunded (idempotent). */
  refundCancellation(id: string | number): Observable<CancellationRefundResult> {
    return this.api.post<CancellationRefundResult>('train', `${REFUNDS_URL}/${encodeURIComponent(String(id))}/cancellation-refund`);
  }
}
