import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { AGENT_REQUESTS_PATH } from '../../core/constants/engagement.constants';
import { AgentRequest } from '../../core/models/engagement.models';
import { ApiService } from '../../core/services/api.service';

/** The member's requests that their agent approaches another profile (agent-led mode). */
@Injectable({ providedIn: 'root' })
export class AgentRequestsService {
  private readonly api = inject(ApiService);

  list(): Observable<AgentRequest[]> {
    return this.api.get<AgentRequest[]>(AGENT_REQUESTS_PATH);
  }

  /** The request about another profile, or null when there is none (the API answers 204). */
  with(profileId: string): Observable<AgentRequest | null> {
    return this.api.get<AgentRequest | null>(`${AGENT_REQUESTS_PATH}/with/${encodeURIComponent(profileId)}`).pipe(map((body) => body ?? null));
  }
}
