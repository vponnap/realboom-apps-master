import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { FormsModule } from '@angular/forms';
import { Router, RouterModule } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ToastService } from '../../../shared/services/toast-service';
import { Proposal } from '../franchise-matrimony.models';
import { FranchiseMatrimonyService } from '../franchise-matrimony.service';
import { AgentProposals } from './agent-proposals';

const proposal = (id: string): Proposal => ({
  id, franchiseId: 'fr-1', franchiseBId: null, sideA: { profileId: 'pa', fullName: 'Anil', city: 'Warangal', agent: null }, sideB: { profileId: 'pb', fullName: null, city: null, agent: null },
  stage: 'A_LIKED', meetingAt: null, meetingVenue: null, weddingDate: null, declineReason: null,
  confirmedAAt: null, confirmedBAt: null, commissionStatus: null, commissionError: null, createdAt: '2026-11-01T00:00:00Z', updatedAt: '2026-11-02T00:00:00Z',
});
const page = <T>(content: T[], totalElements = content.length) => ({ content, totalElements, totalPages: 1, number: 0, size: 20, first: true, last: true, numberOfElements: content.length, empty: !content.length });

describe('AgentProposals', () => {
  const service = { customers: vi.fn(), proposals: vi.fn(), createProposal: vi.fn() };
  const toast = { success: vi.fn(), error: vi.fn() };
  let navigate: ReturnType<typeof vi.fn>;

  function create(): AgentProposals {
    TestBed.configureTestingModule({
      declarations: [AgentProposals],
      imports: [FormsModule, TranslateModule.forRoot(), RouterModule.forRoot([]), RouSharedLibModule.forRoot({ gatewayUrl: '', adminApiUrl: '', currentUserId: () => null })],
      providers: [
        { provide: FranchiseMatrimonyService, useValue: service },
        { provide: ToastService, useValue: toast },
        { provide: RouPrivilegeAccessService, useValue: { can: () => true, changes$: of() } },
      ],
    });
    navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true) as never;
    const fixture = TestBed.createComponent(AgentProposals);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  beforeEach(() => {
    vi.clearAllMocks();
    TestBed.resetTestingModule();
    service.customers.mockReturnValue(of(page([
      { referredUserId: 'u1', profileId: 'pa', fullName: 'Anil', email: null },
      { referredUserId: 'u2', profileId: null, fullName: 'No profile yet', email: null },
      { referredUserId: 'u3', profileId: 'pb', fullName: null, email: 'sita@example.com' },
    ])));
    service.proposals.mockReturnValue(of(page([proposal('pr1')], 45)));
  });

  it('lists the proposals and offers only customers that have a profile', () => {
    const component = create();

    expect(component.proposals).toHaveLength(1);
    expect(component.totalElements).toBe(45);
    expect(component.customers.map((c) => c.profileId)).toEqual(['pa', 'pb']);
    expect(service.proposals).toHaveBeenCalledWith(0, 20, '');
  });

  it('filters by stage from the first page and pages without going before it', () => {
    const component = create();

    component.stage = 'MET';
    component.load();
    expect(service.proposals).toHaveBeenLastCalledWith(0, 20, 'MET');
    expect(component.hasPrevious).toBe(false);
    expect(component.hasNext).toBe(true);
    component.load(1);
    expect(service.proposals).toHaveBeenLastCalledWith(1, 20, 'MET');
    component.load(-5);
    expect(component.page).toBe(0);
  });

  it('shows names with the city, falls back to ids, and labels stages', () => {
    const component = create();

    expect(component.sideLabel({ profileId: 'pa', fullName: 'Anil', city: 'Warangal', agent: null })).toBe('Anil (Warangal)');
    expect(component.sideLabel({ profileId: 'pa', fullName: 'Anil', city: null, agent: null })).toBe('Anil');
    expect(component.sideLabel({ profileId: 'pb', fullName: null, city: null, agent: null })).toBe('pb');
    expect(component.customerLabel({ referredUserId: 'u3', fullName: null, email: 'sita@example.com' } as never)).toBe('sita@example.com');
    expect(component.stageLabel('MET')).toBe('matrimonyOps.agent.franchise.stages.MET');
    expect(component.stageLabel('NEW')).toBe('NEW');
  });

  it('reports a failure to load the proposals', () => {
    service.proposals.mockReturnValue(throwError(() => new Error('down')));

    const component = create();

    expect(component.loading).toBe(false);
    expect(toast.error).toHaveBeenCalledWith('matrimonyOps.agent.franchise.proposals.errors.loadFailed');
  });

  it('starts nothing until two different customers are chosen', () => {
    const component = create();

    component.create();
    component.profileAId = 'pa';
    component.profileBId = 'pa';
    component.create();

    expect(service.createProposal).not.toHaveBeenCalled();
    expect(toast.error).toHaveBeenNthCalledWith(1, 'matrimonyOps.agent.franchise.proposals.errors.chooseBoth');
    expect(toast.error).toHaveBeenNthCalledWith(2, 'matrimonyOps.agent.franchise.proposals.errors.sameCustomer');
  });

  it('starts the proposal and opens it', () => {
    service.createProposal.mockReturnValue(of({ proposal: proposal('pr9'), events: [], allowedNext: [] }));
    const component = create();
    component.profileAId = 'pa';
    component.profileBId = 'pb';

    component.create();

    expect(service.createProposal).toHaveBeenCalledWith({ profileAId: 'pa', profileBId: 'pb' });
    expect(toast.success).toHaveBeenCalledWith('matrimonyOps.agent.franchise.proposals.toast.created');
    expect(navigate).toHaveBeenCalledWith(['/agent/proposals', 'pr9']);
  });

  it('shows the reason the server gave, such as missing consent, or a general message', () => {
    const component = create();
    component.profileAId = 'pa';
    component.profileBId = 'pb';
    service.createProposal.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ error: { message: 'Both customers must have given consent' }, status: 409 })));
    component.create();
    service.createProposal.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 500 })));
    component.create();

    expect(toast.error).toHaveBeenNthCalledWith(1, 'Both customers must have given consent');
    expect(toast.error).toHaveBeenNthCalledWith(2, 'matrimonyOps.agent.franchise.proposals.errors.createFailed');
    expect(component.creating).toBe(false);
    expect(navigate).not.toHaveBeenCalled();
  });
});
