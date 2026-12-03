import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { ApiService } from '../../shared/services/api-service';
import { FunnelReport } from './funnel.models';

/** The funnel report of a franchise person (their franchises) or HQ (the whole organization). */
@Injectable({ providedIn: 'root' })
export class FunnelService {
  private readonly api = inject(ApiService);

  funnel(days: number): Observable<FunnelReport> {
    return this.api.get<FunnelReport>('/agent/franchise/reports/funnel', { days });
  }
}
