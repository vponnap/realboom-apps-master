import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { ApiService } from '../../shared/services/api-service';
import { AgentRatingSummary, Complaint, ComplaintActionRequest } from './agent-quality.models';

const BASE = '/agent/franchise';

/** The calls behind the complaints and ratings screens. */
@Injectable({ providedIn: 'root' })
export class AgentQualityService {
  private readonly api = inject(ApiService);

  complaints(): Observable<Complaint[]> {
    return this.api.get<Complaint[]>(`${BASE}/complaints`);
  }

  act(id: string, request: ComplaintActionRequest): Observable<Complaint> {
    return this.api.put<Complaint>(`${BASE}/complaints/${encodeURIComponent(id)}`, request);
  }

  ratings(agentUserId: string): Observable<AgentRatingSummary> {
    return this.api.get<AgentRatingSummary>(`${BASE}/agents/${encodeURIComponent(agentUserId)}/ratings`);
  }
}
