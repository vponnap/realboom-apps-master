import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject } from '@angular/core';
import { FormBuilder } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';

import { ApiErrorEnvelope } from '../../shared/models/models';
import { ToastService } from '../../shared/services/toast-service';
import { AGENT_REASSIGN_KEYS, AGENT_REASSIGN_PRIVILEGES } from './agent-reassign.constants';
import { AgentReassignService } from './agent-reassign.service';

/**
 * For a franchise person: move one customer, or all of a leaving agent's customers, to another agent. Leaving the new agent empty
 * puts the customers in the franchise pool until someone takes them over.
 */
@Component({
  selector: 'app-agent-reassign',
  standalone: false,
  templateUrl: './agent-reassign.html',
})
export class AgentReassign {
  private readonly service = inject(AgentReassignService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly fb = inject(FormBuilder);

  readonly privileges = AGENT_REASSIGN_PRIVILEGES;
  saving = false;

  readonly oneForm = this.fb.nonNullable.group({ customerUserId: '', agentUserId: '', reason: '' });
  readonly bulkForm = this.fb.nonNullable.group({ fromAgentUserId: '', agentUserId: '', reason: '' });

  moveOne(): void {
    const value = this.oneForm.getRawValue();
    if (!value.customerUserId.trim()) {
      this.toast.error(this.translate.instant(AGENT_REASSIGN_KEYS.enterCustomer));
      return;
    }
    this.run(this.service.reassignCustomer(value.customerUserId.trim(), this.request(value)), () =>
      this.toast.success(this.translate.instant(AGENT_REASSIGN_KEYS.moved)));
  }

  moveAll(): void {
    const value = this.bulkForm.getRawValue();
    if (!value.fromAgentUserId.trim()) {
      this.toast.error(this.translate.instant(AGENT_REASSIGN_KEYS.enterAgent));
      return;
    }
    this.run(this.service.reassignAgentCustomers(value.fromAgentUserId.trim(), this.request(value)), (result) =>
      this.toast.success(this.translate.instant(AGENT_REASSIGN_KEYS.bulkMoved, { count: result.reassigned })));
  }

  private request(value: { agentUserId: string; reason: string }) {
    return { agentUserId: value.agentUserId.trim() || null, reason: value.reason.trim() || null };
  }

  private run<T>(call: Observable<T>, done: (result: T) => void): void {
    if (this.saving) {
      return;
    }
    this.saving = true;
    call.subscribe({
      next: (result) => {
        this.saving = false;
        done(result);
      },
      error: (err: HttpErrorResponse) => {
        this.saving = false;
        const envelope = err.error as ApiErrorEnvelope | undefined;
        this.toast.error(envelope?.message || this.translate.instant(AGENT_REASSIGN_KEYS.failed));
      },
    });
  }
}
