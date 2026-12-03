import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject } from '@angular/core';
import { FormBuilder } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';

import { ApiErrorEnvelope } from '../../../shared/models/models';
import { ToastService } from '../../../shared/services/toast-service';
import {
  ANSWERED_BY_OPTIONS, ANSWER_CHANNEL_OPTIONS, COMMISSION_STATUS_LABEL_KEYS, CONSENT_MODE_OPTIONS, FRANCHISE_MATRIMONY_KEYS,
  FRANCHISE_MATRIMONY_PRIVILEGES,
} from '../franchise-matrimony.constants';
import {
  ConfirmFormValue, StepFormValue, StepNeeds, confirmError, isEnded, stageLabelKey, stepError, stepNeeds, toConfirmRequest, toStepRequest,
} from '../franchise-matrimony.helpers';
import { ProposalDetail, Side } from '../franchise-matrimony.models';
import { FranchiseMatrimonyService } from '../franchise-matrimony.service';

/**
 * One proposal: the two sides, every step recorded so far, and the form to record the next one. The form offers only the stages
 * the proposal may move to, and asks only for what that stage needs (who answered, a reason, a meeting time and place).
 */
@Component({
  selector: 'app-agent-proposal-detail',
  standalone: false,
  templateUrl: './agent-proposal-detail.html',
})
export class AgentProposalDetail implements OnInit {
  private readonly service = inject(FranchiseMatrimonyService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly route = inject(ActivatedRoute);
  private readonly fb = inject(FormBuilder);

  readonly privileges = FRANCHISE_MATRIMONY_PRIVILEGES;
  readonly answeredByOptions = ANSWERED_BY_OPTIONS;
  readonly channelOptions = ANSWER_CHANNEL_OPTIONS;
  readonly consentModes = CONSENT_MODE_OPTIONS;

  detail: ProposalDetail | null = null;
  loading = false;
  saving = false;
  confirming = false;
  creatingStory = false;
  storyCreated = false;

  readonly form = this.fb.nonNullable.group({
    stage: '' as StepFormValue['stage'],
    answeredBy: '' as StepFormValue['answeredBy'],
    channel: '' as StepFormValue['channel'],
    reason: '',
    note: '',
    meetingAt: '',
    meetingVenue: '',
    weddingDate: '',
  });

  readonly storyForm = this.fb.nonNullable.group({ title: '', story: '', proofDocumentId: '' });

  readonly confirmForm = this.fb.nonNullable.group({
    side: '' as ConfirmFormValue['side'],
    answeredBy: '' as ConfirmFormValue['answeredBy'],
    channel: '' as ConfirmFormValue['channel'],
    mode: '' as ConfirmFormValue['mode'],
    evidenceDocumentId: '',
  });

  ngOnInit(): void {
    const id = this.route.snapshot.paramMap.get('proposalId');
    if (id) {
      this.load(id);
    }
  }

  /** Turns the confirmed marriage into a success story; HQ approves it before anyone sees it. */
  createSuccessStory(): void {
    const id = this.detail?.proposal.id;
    const value = this.storyForm.getRawValue();
    if (!id || this.creatingStory) {
      return;
    }
    if (!value.title.trim() || !value.story.trim() || !value.proofDocumentId.trim()) {
      this.toast.error(this.translate.instant('matrimonyOps.agent.franchise.detail.story.required'));
      return;
    }
    this.creatingStory = true;
    this.service.createSuccessStory(id, {
      title: value.title.trim(), story: value.story.trim(), proofDocumentId: value.proofDocumentId.trim(),
    }).subscribe({
      next: () => {
        this.creatingStory = false;
        this.storyCreated = true;
        this.toast.success(this.translate.instant('matrimonyOps.agent.franchise.detail.story.created'));
      },
      error: (err: HttpErrorResponse) => {
        this.creatingStory = false;
        const envelope = err.error as ApiErrorEnvelope | undefined;
        this.toast.error(envelope?.message || this.translate.instant('matrimonyOps.agent.franchise.detail.story.failed'));
      },
    });
  }

  private load(id: string): void {
    this.loading = true;
    this.service.proposal(id).subscribe({
      next: (detail) => {
        this.detail = detail;
        this.loading = false;
      },
      error: () => {
        this.loading = false;
        this.toast.error(this.translate.instant(FRANCHISE_MATRIMONY_KEYS.detailFailed));
      },
    });
  }

  /** What the chosen stage needs, so the form shows only those fields. */
  get needs(): StepNeeds {
    return stepNeeds(this.form.controls.stage.value);
  }

  get ended(): boolean {
    return !!this.detail && isEnded(this.detail.proposal.stage);
  }

  /** The marriage is fixed and waiting for the two families to confirm it. */
  get awaitingConfirmation(): boolean {
    return this.detail?.proposal.stage === 'MARRIAGE_FIXED';
  }

  /** The sides that have not confirmed yet. */
  get sidesToConfirm(): Side[] {
    const proposal = this.detail?.proposal;
    if (!proposal) {
      return [];
    }
    return (['A', 'B'] as Side[]).filter((side) => !(side === 'A' ? proposal.confirmedAAt : proposal.confirmedBAt));
  }

  /** The commission status in the user's language, or the code itself when there is no translation. */
  commissionLabel(status: string | null): string {
    const key = status ? COMMISSION_STATUS_LABEL_KEYS[status] : null;
    return key ? this.translate.instant(key) : (status ?? '');
  }

  confirmMarriage(): void {
    const current = this.detail;
    if (!current || this.confirming) {
      return;
    }
    const value = this.confirmForm.getRawValue();
    const error = confirmError(value, {
      side: FRANCHISE_MATRIMONY_KEYS.chooseSide,
      answeredBy: FRANCHISE_MATRIMONY_KEYS.confirmAnsweredBy,
      mode: FRANCHISE_MATRIMONY_KEYS.confirmMode,
      evidence: FRANCHISE_MATRIMONY_KEYS.confirmEvidence,
    });
    if (error) {
      this.toast.error(this.translate.instant(error));
      return;
    }
    this.confirming = true;
    this.service.confirmMarriage(current.proposal.id, toConfirmRequest(value)).subscribe({
      next: (detail) => {
        this.confirming = false;
        this.detail = detail;
        this.confirmForm.reset();
        this.toast.success(this.translate.instant(detail.proposal.stage === 'CONFIRMED' ? FRANCHISE_MATRIMONY_KEYS.confirmedBoth : FRANCHISE_MATRIMONY_KEYS.confirmedOne));
      },
      error: (err: HttpErrorResponse) => {
        this.confirming = false;
        const envelope = err.error as ApiErrorEnvelope | undefined;
        this.toast.error(envelope?.message || this.translate.instant(FRANCHISE_MATRIMONY_KEYS.confirmFailed));
      },
    });
  }

  stageLabel(stage: string | null): string {
    const key = stageLabelKey(stage);
    return key ? this.translate.instant(key) : (stage ?? '');
  }

  submit(): void {
    const current = this.detail;
    if (!current || this.saving) {
      return;
    }
    const value = this.form.getRawValue();
    const error = stepError(value, {
      chooseStage: FRANCHISE_MATRIMONY_KEYS.chooseStage,
      answeredBy: FRANCHISE_MATRIMONY_KEYS.answeredByRequired,
      reason: FRANCHISE_MATRIMONY_KEYS.reasonRequired,
      meeting: FRANCHISE_MATRIMONY_KEYS.meetingRequired,
    });
    if (error) {
      this.toast.error(this.translate.instant(error));
      return;
    }
    this.saving = true;
    this.service.recordStep(current.proposal.id, toStepRequest(value)).subscribe({
      next: (detail) => {
        this.saving = false;
        this.detail = detail;
        this.form.reset();
        this.toast.success(this.translate.instant(FRANCHISE_MATRIMONY_KEYS.stepRecorded));
      },
      error: (err: HttpErrorResponse) => {
        this.saving = false;
        const envelope = err.error as ApiErrorEnvelope | undefined;
        this.toast.error(envelope?.message || this.translate.instant(FRANCHISE_MATRIMONY_KEYS.stepFailed));
      },
    });
  }
}
