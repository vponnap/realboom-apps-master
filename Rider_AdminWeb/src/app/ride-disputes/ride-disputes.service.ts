import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { PageView } from '../shared/models/api-envelopes.models';
import { ApiService } from '../shared/services/api-service';
import { RIDE_DISPUTES_PATH } from './ride-disputes.constants';
import { toDisputePageView } from './ride-disputes.helpers';
import { DisputedRide, DisputedRidePage, ResolveDisputeRequest } from './ride-disputes.models';

/**
 * The ops dispute queue of early-drop rides, served by AdminAPI (envelope `{status, data}`) as a facade over
 * RideService. The list needs RIDE_DISPUTE_LIST, resolving needs RIDE_DISPUTE_UPDATE (checked at the gateway).
 */
@Injectable({ providedIn: 'root' })
export class RideDisputesService {
  private readonly api = inject(ApiService);

  /** One page of the queue for a dispute status; `uiPage` is one-based, AdminAPI's page is zero-based. */
  list(status: string, uiPage: number, pageSize: number): Observable<PageView<DisputedRide>> {
    const page = Math.max(1, Math.floor(uiPage) || 1);
    return this.api
      .get<DisputedRidePage | null>(RIDE_DISPUTES_PATH, { status, page: page - 1, size: pageSize })
      .pipe(map((raw) => toDisputePageView(raw, page, pageSize)));
  }

  /** Settles one ride's dispute and returns the ride as RideService now holds it. */
  resolve(rideId: string, body: ResolveDisputeRequest): Observable<DisputedRide> {
    return this.api.patch<DisputedRide>(`${RIDE_DISPUTES_PATH}/${encodeURIComponent(rideId)}`, body);
  }
}

