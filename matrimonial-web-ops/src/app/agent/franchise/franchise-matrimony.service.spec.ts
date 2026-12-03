import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiService } from '../../shared/services/api-service';
import { FranchiseMatrimonyService } from './franchise-matrimony.service';

describe('FranchiseMatrimonyService', () => {
  const api = { get: vi.fn(), post: vi.fn(), put: vi.fn() };
  let service: FranchiseMatrimonyService;

  beforeEach(() => {
    vi.clearAllMocks();
    api.get.mockReturnValue(of({}));
    api.post.mockReturnValue(of({}));
    api.put.mockReturnValue(of({}));
    TestBed.configureTestingModule({ providers: [{ provide: ApiService, useValue: api }] });
    service = TestBed.inject(FranchiseMatrimonyService);
  });

  it('reads the agent\'s customers with a page big enough to pick from', () => {
    service.customers().subscribe();

    expect(api.get).toHaveBeenCalledWith('/agent/referrals', { size: 200 });
  });

  it('reads, saves and consents biodata on the customer\'s profile, encoding the id', () => {
    service.biodata('p/1').subscribe();
    service.saveBiodata('p1', { landAcres: 1 } as never).subscribe();
    service.recordConsent('p1', { mode: 'OTP', evidenceDocumentId: null }).subscribe();

    expect(api.get).toHaveBeenCalledWith('/agent/franchise/biodata/p%2F1');
    expect(api.put).toHaveBeenCalledWith('/agent/franchise/biodata/p1', { landAcres: 1 });
    expect(api.post).toHaveBeenCalledWith('/agent/franchise/biodata/p1/consent', { mode: 'OTP', evidenceDocumentId: null });
  });

  it('lists proposals with the stage only when one is chosen', () => {
    service.proposals(2, 20, '').subscribe();
    service.proposals(0, 20, 'MET').subscribe();

    expect(api.get).toHaveBeenCalledWith('/agent/franchise/proposals', { page: 2, size: 20 });
    expect(api.get).toHaveBeenCalledWith('/agent/franchise/proposals', { page: 0, size: 20, stage: 'MET' });
  });

  it('sends one family\'s confirmation of the fixed marriage', () => {
    const request = { side: 'A', answeredBy: 'FAMILY', channel: null, mode: 'OTP', evidenceDocumentId: null } as const;

    service.confirmMarriage('pr 1', request).subscribe();

    expect(api.post).toHaveBeenCalledWith('/agent/franchise/proposals/pr%201/confirmations', request);
  });

  it('starts a proposal, reads it and records a step', () => {
    const step = { stage: 'A_LIKED', answeredBy: 'PARENT', channel: null, reason: null, note: null, meetingAt: null, meetingVenue: null, weddingDate: null } as const;

    service.createProposal({ profileAId: 'a', profileBId: 'b' }).subscribe();
    service.proposal('pr 1').subscribe();
    service.recordStep('pr1', step).subscribe();

    expect(api.post).toHaveBeenCalledWith('/agent/franchise/proposals', { profileAId: 'a', profileBId: 'b' });
    expect(api.get).toHaveBeenCalledWith('/agent/franchise/proposals/pr%201');
    expect(api.post).toHaveBeenCalledWith('/agent/franchise/proposals/pr1/steps', step);
  });
});
