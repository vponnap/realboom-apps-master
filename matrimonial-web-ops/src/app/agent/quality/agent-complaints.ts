import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject } from '@angular/core';
import { FormBuilder } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';

import { ApiErrorEnvelope } from '../../shared/models/models';
import { ToastService } from '../../shared/services/toast-service';
import { AGENT_QUALITY_KEYS, AGENT_QUALITY_PRIVILEGES, COMPLAINT_CATEGORY_KEYS, COMPLAINT_STATUS_KEYS } from './agent-quality.constants';
import { Complaint } from './agent-quality.models';
import { AgentQualityService } from './agent-quality.service';

/**
 * The complaints about agents that still need action: of the caller's franchises, or of the whole organization for HQ. Staff resolve a
 * complaint (a resolution is required) or pass an open one on to HQ; HQ is also reached automatically when a franchise does not act in time.
 */
@Component({
  selector: 'app-agent-complaints',
  standalone: false,
  templateUrl: './agent-complaints.html',
})
export class AgentComplaints implements OnInit {
  private readonly service = inject(AgentQualityService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly fb = inject(FormBuilder);

  readonly privileges = AGENT_QUALITY_PRIVILEGES;

  complaints: Complaint[] = [];
  selected: Complaint | null = null;
  loading = false;
  saving = false;
  readonly form = this.fb.nonNullable.group({ resolution: '' });

  ngOnInit(): void {
    this.load();
  }

  categoryKey(complaint: Complaint): string {
    return COMPLAINT_CATEGORY_KEYS[complaint.category] ?? complaint.category;
  }

  statusKey(complaint: Complaint): string {
    return COMPLAINT_STATUS_KEYS[complaint.status] ?? complaint.status;
  }

  select(complaint: Complaint): void {
    this.selected = complaint;
    this.form.reset({ resolution: '' });
  }

  resolve(): void {
    const resolution = this.form.getRawValue().resolution.trim();
    if (!resolution) {
      this.toast.error(this.translate.instant(AGENT_QUALITY_KEYS.needResolution));
      return;
    }
    this.run('RESOLVE', resolution, AGENT_QUALITY_KEYS.resolved);
  }

  escalate(): void {
    this.run('ESCALATE', null, AGENT_QUALITY_KEYS.escalated);
  }

  load(): void {
    this.loading = true;
    this.service.complaints().subscribe({
      next: (complaints) => {
        this.loading = false;
        this.complaints = complaints;
        this.selected = this.selected ? complaints.find((c) => c.id === this.selected?.id) ?? null : null;
      },
      error: () => {
        this.loading = false;
        this.toast.error(this.translate.instant(AGENT_QUALITY_KEYS.loadFailed));
      },
    });
  }

  private run(action: 'RESOLVE' | 'ESCALATE', resolution: string | null, toastKey: string): void {
    const complaint = this.selected;
    if (!complaint || this.saving) {
      return;
    }
    this.saving = true;
    this.service.act(complaint.id, { action, resolution }).subscribe({
      next: () => {
        this.saving = false;
        this.toast.success(this.translate.instant(toastKey));
        this.selected = null;
        this.load();
      },
      error: (err: HttpErrorResponse) => {
        this.saving = false;
        const envelope = err.error as ApiErrorEnvelope | undefined;
        this.toast.error(envelope?.message || this.translate.instant(AGENT_QUALITY_KEYS.failed));
      },
    });
  }
}
