import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouAppDialogService, RouNotificationService } from 'rou-shared-lib';
import { Observable } from 'rxjs';
import { AGENT_REQUEST_STATUS_TONES } from '../../core/constants/engagement.constants';
import { AgentRequest } from '../../core/models/engagement.models';
import { EngagementPolicyService } from '../../core/services/engagement-policy.service';
import { agentStatusKey, engagementErrorKey, withdrawErrorKey } from '../../core/utils/engagement.utils';
import { AgentRequestsService } from './agent-requests.service';
import { finalize } from 'rxjs/operators';
import {
  INTEREST_DIRECTIONS,
  INTEREST_STATUS_FILTERS,
  INTEREST_STATUS_TONES,
  INTERESTS_PAGE_SIZE,
  counterpartOf,
  interestStatusKey,
} from './interests.constants';
import { Interest, InterestCounterpart, InterestDirection, InterestStatus } from './interests.models';
import { InterestsService } from './interests.service';

/** The member's interests: those received (accept or decline) and those sent (withdraw while pending). */
@Component({
  selector: 'app-interests',
  templateUrl: './interests.html',
  styleUrl: './interests.scss',
  standalone: false,
})
export class Interests implements OnInit {
  private readonly service = inject(InterestsService);
  private readonly translate = inject(TranslateService);
  private readonly dialog = inject(RouAppDialogService);
  private readonly toast = inject(RouNotificationService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly agentRequests = inject(AgentRequestsService);
  readonly engagement = inject(EngagementPolicyService);

  readonly directions = INTEREST_DIRECTIONS;
  readonly statusFilters = INTEREST_STATUS_FILTERS;
  readonly tones = INTEREST_STATUS_TONES;
  readonly statusKey = interestStatusKey;
  readonly agentStatusKey = agentStatusKey;
  readonly agentTones = AGENT_REQUEST_STATUS_TONES;

  direction: InterestDirection = 'received';
  /** True while the "My agent requests" tab is open (agent-led mode). */
  agentView = false;
  agentItems: AgentRequest[] = [];
  status: InterestStatus | '' = '';
  items: Interest[] = [];
  page = 0;
  hasMore = false;
  total = 0;
  loading = true;
  failed = false;
  /** Id of the interest being acted on, so only its buttons are disabled. */
  actingId: string | null = null;

  ngOnInit(): void {
    this.engagement.ensureLoaded();
    this.load();
  }

  /** Opens the "My agent requests" tab. */
  showAgentRequests(): void {
    if (this.agentView) return;
    this.agentView = true;
    this.load();
  }

  setDirection(direction: InterestDirection): void {
    if (this.direction === direction && !this.agentView) return;
    this.agentView = false;
    this.direction = direction;
    this.page = 0;
    this.load();
  }

  setStatus(status: InterestStatus | ''): void {
    this.status = status;
    this.page = 0;
    this.load();
  }

  goTo(page: number): void {
    this.page = Math.max(0, page);
    this.load();
  }

  load(): void {
    this.loading = true;
    this.failed = false;
    if (this.agentView) {
      this.agentRequests
        .list()
        .pipe(finalize(() => { this.loading = false; this.cdr.markForCheck(); }))
        .subscribe({
          next: (result) => (this.agentItems = result),
          error: () => (this.failed = true),
        });
      return;
    }
    this.service
      .list(this.direction, this.status, this.page, INTERESTS_PAGE_SIZE)
      .pipe(finalize(() => { this.loading = false; this.cdr.markForCheck(); }))
      .subscribe({
        next: (result) => {
          this.items = result.content;
          this.hasMore = !result.last;
          this.total = result.totalElements;
        },
        error: () => (this.failed = true),
      });
  }

  other(interest: Interest): InterestCounterpart {
    return counterpartOf(interest, this.direction);
  }

  accept(interest: Interest): void {
    this.act(interest.id, this.service.accept(interest.id), 'customerApp.interests.toasts.accepted');
  }

  decline(interest: Interest): void {
    this.act(interest.id, this.service.decline(interest.id), 'customerApp.interests.toasts.declined');
  }

  withdraw(interest: Interest): void {
    this.confirmWithdraw(interest.id, interest.receiverFullName, interest.id);
  }

  /** Withdraws a request from the "My agent requests" tab; only offered while the agent has not started. */
  withdrawRequest(request: AgentRequest): void {
    this.confirmWithdraw(request.id, request.fullName, request.id);
  }

  /** Whether a request can still be withdrawn: only before the agent starts on it. */
  canWithdraw(request: AgentRequest): boolean {
    return request.status === 'REQUESTED';
  }

  private confirmWithdraw(id: string, name: string, actingId: string): void {
    const agentLed = this.engagement.agentLed();
    this.dialog
      .confirm({
        title: this.translate.instant(agentLed ? 'customerApp.agent.withdrawTitle' : 'customerApp.interests.withdrawTitle'),
        message: this.translate.instant(agentLed ? 'customerApp.agent.withdrawMessage' : 'customerApp.interests.withdrawMessage', { name }),
        icon: 'bi-x-circle',
        variant: 'danger',
        confirmText: this.translate.instant('customerApp.interests.actions.withdraw'),
        cancelText: this.translate.instant('customerApp.shared.appDialog.defaultCancel'),
      })
      .subscribe((confirmed) => {
        if (confirmed) this.act(actingId, this.service.withdraw(id), agentLed ? 'customerApp.agent.withdrawn' : 'customerApp.interests.toasts.withdrawn', true);
      });
  }

  private act(id: string, call: Observable<unknown>, doneKey: string, withdrawing = false): void {
    this.actingId = id;
    call.pipe(finalize(() => { this.actingId = null; this.cdr.markForCheck(); })).subscribe({
      next: () => {
        this.toast.success(this.translate.instant(doneKey));
        this.load();
      },
      error: (error: unknown) => this.toast.error(this.translate.instant((withdrawing ? withdrawErrorKey(error) : null) ?? engagementErrorKey(error) ?? 'customerApp.interests.errors.action')),
    });
  }
}
