import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { ApiService } from '../../shared/services/api-service';
import { CustomerAgentAssignment, ReassignRequest, ReassignedCustomers } from './agent-reassign.models';

const BASE = '/agent/franchise';

/** Moves customers between agents, for example when an agent leaves. */
@Injectable({ providedIn: 'root' })
export class AgentReassignService {
  private readonly api = inject(ApiService);

  reassignCustomer(customerUserId: string, request: ReassignRequest): Observable<CustomerAgentAssignment> {
    return this.api.put<CustomerAgentAssignment>(`${BASE}/customers/${encodeURIComponent(customerUserId)}/agent`, request);
  }

  reassignAgentCustomers(fromAgentUserId: string, request: ReassignRequest): Observable<ReassignedCustomers> {
    return this.api.post<ReassignedCustomers>(`${BASE}/agents/${encodeURIComponent(fromAgentUserId)}/reassign-customers`, request);
  }
}
