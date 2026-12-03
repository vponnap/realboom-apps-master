import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, RouterModule } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ToastService } from '../../../shared/services/toast-service';
import { ProposalDetail, ProposalStage } from '../franchise-matrimony.models';
import { FranchiseMatrimonyService } from '../franchise-matrimony.service';
import { AgentProposalDetail } from './agent-proposal-detail';

const detail = (stage: ProposalStage, allowedNext: ProposalStage[]): ProposalDetail => ({
  proposal: {
    id: 'pr1', franchiseId: 'fr-1', franchiseBId: null, sideA: { profileId: 'pa', fullName: 'Anil', city: null, agent: null }, sideB: { profileId: 'pb', fullName: 'Sita', city: null, agent: null },
    stage, meetingAt: null, meetingVenue: null, weddingDate: null, declineReason: null,
    confirmedAAt: null, confirmedBAt: null, commissionStatus: null, commissionError: null, createdAt: '2026-11-01T00:00:00Z', updatedAt: '2026-11-01T00:00:00Z',
  },
  events: [{ fromStage: null, toStage: 'SHARED', actorUserId: 'agent', answeredBy: null, channel: null, reason: null, note: null, at: '2026-11-01T00:00:00Z' }],
  allowedNext,
});

describe('AgentProposalDetail', () => {
  const service = { proposal: vi.fn(), recordStep: vi.fn(), confirmMarriage: vi.fn() };
  const toast = { success: vi.fn(), error: vi.fn() };

  function create(id: string | null = 'pr1'): AgentProposalDetail {
    TestBed.configureTestingModule({
      declarations: [AgentProposalDetail],
      imports: [ReactiveFormsModule, TranslateModule.forRoot(), RouterModule.forRoot([]), RouSharedLibModule.forRoot({ gatewayUrl: '', adminApiUrl: '', currentUserId: () => null })],
      providers: [
        { provide: FranchiseMatrimonyService, useValue: service },
        { provide: ToastService, useValue: toast },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => id } } } },
        { provide: RouPrivilegeAccessService, useValue: { can: () => true, changes$: of() } },
      ],
    });
    const fixture = TestBed.createComponent(AgentProposalDetail);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  beforeEach(() => {
    vi.clearAllMocks();
    TestBed.resetTestingModule();
    service.proposal.mockReturnValue(of(detail('SHARED', ['A_LIKED', 'A_DECLINED', 'WITHDRAWN'])));
  });

  it('loads the proposal named in the address', () => {
    const component = create();

    expect(service.proposal).toHaveBeenCalledWith('pr1');
    expect(component.detail?.proposal.stage).toBe('SHARED');
    expect(component.ended).toBe(false);
  });

  it('loads nothing without an id in the address', () => {
    create(null);

    expect(service.proposal).not.toHaveBeenCalled();
  });

  it('reports a failure to load', () => {
    service.proposal.mockReturnValue(throwError(() => new Error('down')));

    const component = create();

    expect(component.loading).toBe(false);
    expect(toast.error).toHaveBeenCalledWith('matrimonyOps.agent.franchise.detail.errors.loadFailed');
  });

  it('asks only for what the chosen stage needs', () => {
    const component = create();

    expect(component.needs.answeredBy).toBe(false);
    component.form.controls.stage.setValue('A_DECLINED');
    expect(component.needs).toMatchObject({ answeredBy: true, reason: true });
    component.form.controls.stage.setValue('MEETING_SET');
    expect(component.needs).toMatchObject({ meeting: true, reason: false });
  });

  it('records nothing until the form is complete', () => {
    const component = create();

    component.submit();
    component.form.patchValue({ stage: 'A_LIKED' });
    component.submit();

    expect(service.recordStep).not.toHaveBeenCalled();
    expect(toast.error).toHaveBeenNthCalledWith(1, 'matrimonyOps.agent.franchise.detail.errors.chooseStage');
    expect(toast.error).toHaveBeenNthCalledWith(2, 'matrimonyOps.agent.franchise.detail.errors.answeredBy');
  });

  it('records the step, shows the new state and clears the form', () => {
    service.recordStep.mockReturnValue(of(detail('A_LIKED', ['SHOWN_TO_B', 'WITHDRAWN'])));
    const component = create();
    component.form.patchValue({ stage: 'A_LIKED', answeredBy: 'PARENT', channel: 'PHONE', note: ' fine ' });

    component.submit();

    expect(service.recordStep).toHaveBeenCalledWith('pr1', expect.objectContaining({ stage: 'A_LIKED', answeredBy: 'PARENT', channel: 'PHONE', note: 'fine' }));
    expect(component.detail?.proposal.stage).toBe('A_LIKED');
    expect(component.form.controls.stage.value).toBe('');
    expect(toast.success).toHaveBeenCalledWith('matrimonyOps.agent.franchise.detail.toast.recorded');
    expect(component.saving).toBe(false);
  });

  it('shows the reason the server gave, or a general message, and keeps the form', () => {
    const component = create();
    component.form.patchValue({ stage: 'SHARED' as never });
    component.form.patchValue({ stage: 'WITHDRAWN', reason: 'moved abroad' });
    service.recordStep.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ error: { message: 'A proposal at SHARED cannot move to X' }, status: 400 })));
    component.submit();
    service.recordStep.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 500 })));
    component.submit();

    expect(toast.error).toHaveBeenNthCalledWith(1, 'A proposal at SHARED cannot move to X');
    expect(toast.error).toHaveBeenNthCalledWith(2, 'matrimonyOps.agent.franchise.detail.errors.stepFailed');
    expect(component.form.controls.stage.value).toBe('WITHDRAWN');
    expect(component.saving).toBe(false);
  });

  describe('confirming the marriage', () => {
    const fixed = () => {
      const d = detail('MARRIAGE_FIXED', ['WITHDRAWN']);
      return d;
    };

    it('waits for the two families once the marriage is fixed, and offers only the sides still to confirm', () => {
      service.proposal.mockReturnValue(of(fixed()));

      const component = create();

      expect(component.awaitingConfirmation).toBe(true);
      expect(component.ended).toBe(false);
      expect(component.sidesToConfirm).toEqual(['A', 'B']);
    });

    it('stops offering a side that has already confirmed', () => {
      const d = fixed();
      d.proposal.confirmedAAt = '2026-11-03T10:00:00Z';
      service.proposal.mockReturnValue(of(d));

      expect(create().sidesToConfirm).toEqual(['B']);
    });

    it('offers no sides before there is a proposal', () => {
      service.proposal.mockReturnValue(throwError(() => new Error('down')));

      expect(create().sidesToConfirm).toEqual([]);
    });

    it('records nothing until the confirmation form is complete', () => {
      service.proposal.mockReturnValue(of(fixed()));
      const component = create();

      component.confirmMarriage();
      component.confirmForm.patchValue({ side: 'A' });
      component.confirmMarriage();

      expect(service.confirmMarriage).not.toHaveBeenCalled();
      expect(toast.error).toHaveBeenNthCalledWith(1, 'matrimonyOps.agent.franchise.detail.confirm.errors.chooseSide');
      expect(toast.error).toHaveBeenNthCalledWith(2, 'matrimonyOps.agent.franchise.detail.confirm.errors.answeredBy');
    });

    it('sends one family\'s confirmation and says so', () => {
      service.proposal.mockReturnValue(of(fixed()));
      const after = fixed();
      after.proposal.confirmedAAt = '2026-11-03T10:00:00Z';
      service.confirmMarriage.mockReturnValue(of(after));
      const component = create();
      component.confirmForm.patchValue({ side: 'A', answeredBy: 'FAMILY', mode: 'OTP' });

      component.confirmMarriage();

      expect(service.confirmMarriage).toHaveBeenCalledWith('pr1', { side: 'A', answeredBy: 'FAMILY', channel: null, mode: 'OTP', evidenceDocumentId: null });
      expect(toast.success).toHaveBeenCalledWith('matrimonyOps.agent.franchise.detail.confirm.toast.one');
      expect(component.sidesToConfirm).toEqual(['B']);
      expect(component.confirming).toBe(false);
    });

    it('says the marriage is confirmed when the second family confirms', () => {
      service.proposal.mockReturnValue(of(fixed()));
      const after = detail('CONFIRMED', []);
      after.proposal.commissionStatus = 'PENDING';
      service.confirmMarriage.mockReturnValue(of(after));
      const component = create();
      component.confirmForm.patchValue({ side: 'B', answeredBy: 'PARENT', mode: 'OTP' });

      component.confirmMarriage();

      expect(toast.success).toHaveBeenCalledWith('matrimonyOps.agent.franchise.detail.confirm.toast.both');
      expect(component.ended).toBe(true);
      expect(component.commissionLabel('PENDING')).toBe('matrimonyOps.agent.franchise.detail.commission.PENDING');
      expect(component.commissionLabel('NEW')).toBe('NEW');
      expect(component.commissionLabel(null)).toBe('');
    });

    it('shows the reason the server gave, or a general message', () => {
      service.proposal.mockReturnValue(of(fixed()));
      const component = create();
      component.confirmForm.patchValue({ side: 'A', answeredBy: 'FAMILY', mode: 'OTP' });
      service.confirmMarriage.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ error: { message: 'Side A has already confirmed' }, status: 400 })));
      component.confirmMarriage();
      service.confirmMarriage.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 500 })));
      component.confirmMarriage();

      expect(toast.error).toHaveBeenNthCalledWith(1, 'Side A has already confirmed');
      expect(toast.error).toHaveBeenNthCalledWith(2, 'matrimonyOps.agent.franchise.detail.confirm.errors.failed');
      expect(component.confirming).toBe(false);
    });
  });

  it('offers nothing more for an ended proposal', () => {
    service.proposal.mockReturnValue(of(detail('CONFIRMED', [])));

    const component = create();

    expect(component.ended).toBe(true);
    expect(component.stageLabel('CONFIRMED')).toBe('matrimonyOps.agent.franchise.stages.CONFIRMED');
    expect(component.stageLabel('X')).toBe('X');
    expect(component.stageLabel(null)).toBe('');
  });
});
