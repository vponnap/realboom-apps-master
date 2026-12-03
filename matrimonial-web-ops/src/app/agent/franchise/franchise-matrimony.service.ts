import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { AgentReferral, Page } from '../../shared/models/models';
import { ApiService } from '../../shared/services/api-service';
import { CUSTOMER_PICKER_SIZE, LOOKUP_PAGE_SIZE } from './franchise-matrimony.constants';
import {
  ProposalConfirmRequest, ConsentRequest, CustomerLookup, FranchiseBiodata, FranchiseBiodataRequest, Proposal, ProposalCreateRequest, ProposalDetail, ProposalStage,
  ProposalStepRequest, ProposalSuccessStoryRequest,
} from './franchise-matrimony.models';

const BASE = '/agent/franchise';

/** The calls behind the agent's franchise screens: biodata and consent of a customer, and the proposals between two customers. */
@Injectable({ providedIn: 'root' })
export class FranchiseMatrimonyService {
  private readonly api = inject(ApiService);

  /** The customers the agent brought in (the franchise screens work on their profiles). */
  customers(): Observable<Page<AgentReferral>> {
    return this.api.get<Page<AgentReferral>>('/agent/referrals', { size: CUSTOMER_PICKER_SIZE });
  }

  /** Finds customers of the organization in any franchise by name (for the other side of a proposal). */
  lookupCustomers(query: string, page = 0, size = LOOKUP_PAGE_SIZE): Observable<Page<CustomerLookup>> {
    return this.api.get<Page<CustomerLookup>>(`${BASE}/customers/lookup`, { query, page, size });
  }

  biodata(profileId: string): Observable<FranchiseBiodata> {
    return this.api.get<FranchiseBiodata>(`${BASE}/biodata/${encodeURIComponent(profileId)}`);
  }

  saveBiodata(profileId: string, request: FranchiseBiodataRequest): Observable<FranchiseBiodata> {
    return this.api.put<FranchiseBiodata>(`${BASE}/biodata/${encodeURIComponent(profileId)}`, request);
  }

  recordConsent(profileId: string, request: ConsentRequest): Observable<FranchiseBiodata> {
    return this.api.post<FranchiseBiodata>(`${BASE}/biodata/${encodeURIComponent(profileId)}/consent`, request);
  }

  proposals(page: number, size: number, stage: ProposalStage | ''): Observable<Page<Proposal>> {
    return this.api.get<Page<Proposal>>(`${BASE}/proposals`, { page, size, ...(stage ? { stage } : {}) });
  }

  proposal(id: string): Observable<ProposalDetail> {
    return this.api.get<ProposalDetail>(`${BASE}/proposals/${encodeURIComponent(id)}`);
  }

  createProposal(request: ProposalCreateRequest): Observable<ProposalDetail> {
    return this.api.post<ProposalDetail>(`${BASE}/proposals`, request);
  }

  /** One family confirms the fixed marriage; when both have, the proposal is confirmed and the success fee is booked. */
  confirmMarriage(id: string, request: ProposalConfirmRequest): Observable<ProposalDetail> {
    return this.api.post<ProposalDetail>(`${BASE}/proposals/${encodeURIComponent(id)}/confirmations`, request);
  }

  /** Turns a confirmed marriage into a success story that waits for HQ's approval. */
  createSuccessStory(id: string, request: ProposalSuccessStoryRequest): Observable<{ storyId: string; status: string }> {
    return this.api.post<{ storyId: string; status: string }>(`${BASE}/proposals/${encodeURIComponent(id)}/success-story`, request);
  }

  recordStep(id: string, request: ProposalStepRequest): Observable<ProposalDetail> {
    return this.api.post<ProposalDetail>(`${BASE}/proposals/${encodeURIComponent(id)}/steps`, request);
  }
}
