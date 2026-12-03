import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { EnvelopeHttpService } from '../../shared/services/envelope-http.service';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import {
  ReconciliationOutcome,
  ReconciliationPendingItem,
  ReconciliationQueuePage,
  ReconciliationQueuePageResponse,
  ReconciliationStatus,
  ReconciliationToggle,
  UnverifiedPayment,
} from './reconciliation.models';
import { MS_PER_SECOND, QUEUE_MAX_PAGE_SIZE } from './reconciliation.constants';

const RECON_URL = `${TRAIN_ADMIN_URL}/reconciliation`;

/** Seconds for a "every N s" label (rounded up so a sub-second interval never shows 0). */
export function intervalSeconds(ms: number): number {
  return Math.max(1, Math.ceil((Number.isFinite(ms) ? ms : 0) / MS_PER_SECOND));
}

/** Normalises the queue's Spring page (zero-based `number`) to a one-based UI page. */
export function toQueuePage(raw: ReconciliationQueuePageResponse | null | undefined, requestedSize: number): ReconciliationQueuePage {
  const items = raw?.content ?? [];
  return {
    items,
    total: raw?.totalElements ?? items.length,
    page: (raw?.number ?? 0) + 1,
    pageSize: raw?.size ?? requestedSize,
  };
}

/** Rider_TrainService `/admin/reconciliation` calls. */
@Injectable({ providedIn: 'root' })
export class TrainReconciliationService {
  private readonly api = inject(EnvelopeHttpService);

  status(): Observable<ReconciliationStatus> {
    return this.api.get<ReconciliationStatus>('train', `${RECON_URL}/status`);
  }

  /** Resumes the job (clears the per-instance pause flag). */
  start(): Observable<ReconciliationToggle> {
    return this.api.post<ReconciliationToggle>('train', `${RECON_URL}/start`);
  }

  /** Pauses the job on this instance. */
  stop(): Observable<ReconciliationToggle> {
    return this.api.post<ReconciliationToggle>('train', `${RECON_URL}/stop`);
  }

  pending(): Observable<ReconciliationPendingItem[]> {
    return this.api.get<ReconciliationPendingItem[] | null>('train', `${RECON_URL}/pending`).pipe(map((rows) => rows ?? []));
  }

  /** The queue is zero-based on the wire (`page`, `size`); pass the one-based UI page. */
  queue(irctcStatus: string, uiPage: number, size: number): Observable<ReconciliationQueuePage> {
    const pageSize = Math.min(Math.max(Math.floor(size) || 1, 1), QUEUE_MAX_PAGE_SIZE);
    const page = Math.max(Math.floor(uiPage) || 1, 1) - 1;
    return this.api
      .get<ReconciliationQueuePageResponse>('train', `${RECON_URL}/queue`, { status: irctcStatus, page, size: pageSize })
      .pipe(map((raw) => toQueuePage(raw, pageSize)));
  }

  unverified(): Observable<UnverifiedPayment[]> {
    return this.api.get<UnverifiedPayment[] | null>('train', `${RECON_URL}/unverified-payments`).pipe(map((rows) => rows ?? []));
  }

  /** Asks IRCTC about one booking right now (also works on MANUAL_REVIEW). */
  retry(bookingId: string | number): Observable<ReconciliationOutcome> {
    return this.api.post<ReconciliationOutcome>('train', `${RECON_URL}/${encodeURIComponent(String(bookingId))}/retry`);
  }
}
