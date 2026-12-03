import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { EnvelopeHttpService } from '../../shared/services/envelope-http.service';
import { PageView } from '../../shared/models/api-envelopes.models';
import { TdrBooking, TdrFiling } from './tdr.models';

/**
 * Cancelled bookings awaiting refund (privilege TRAIN_ADMIN_TDR_READ, not paged, newest first, max 200) and the
 * TDR requests filed with IRCTC (privilege TRAIN_ADMIN_TDR_FILINGS_READ, paged).
 */
@Injectable({ providedIn: 'root' })
export class TrainTdrService {
  private readonly api = inject(EnvelopeHttpService);

  filings(page: number, pageSize: number, status?: string): Observable<PageView<TdrFiling>> {
    return this.api.getPage<TdrFiling>('train', `${TRAIN_ADMIN_URL}/tdr/filings`, page, pageSize, status ? { status } : undefined);
  }

  pending(): Observable<TdrBooking[]> {
    return this.api.get<TdrBooking[]>('train', `${TRAIN_ADMIN_URL}/tdr`).pipe(map((rows) => rows ?? []));
  }
}
