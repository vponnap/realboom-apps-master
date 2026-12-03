import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { ApiService } from '../../core/services/api.service';
import { ComplaintInput, MyComplaint, RateAgentInput } from './my-agent.models';

/** The member's own agent: rating them, and filing and following complaints. */
@Injectable({ providedIn: 'root' })
export class MyAgentService {
  private readonly api = inject(ApiService);

  rate(input: RateAgentInput): Observable<{ ratingId: string }> {
    return this.api.post<{ ratingId: string }>('/agent-ratings', input);
  }

  complain(input: ComplaintInput): Observable<MyComplaint> {
    return this.api.post<MyComplaint>('/complaints', input);
  }

  complaints(): Observable<MyComplaint[]> {
    return this.api.get<MyComplaint[]>('/complaints/mine');
  }
}
