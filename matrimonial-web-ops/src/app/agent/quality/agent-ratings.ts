import { Component, inject } from '@angular/core';
import { FormBuilder } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';

import { ToastService } from '../../shared/services/toast-service';
import { AGENT_QUALITY_KEYS, RATING_SCORES } from './agent-quality.constants';
import { AgentRatingSummary } from './agent-quality.models';
import { AgentQualityService } from './agent-quality.service';

/** How customers rate one agent: the average, how the scores are spread, and the latest comments (without who wrote them). */
@Component({
  selector: 'app-agent-ratings',
  standalone: false,
  templateUrl: './agent-ratings.html',
})
export class AgentRatings {
  private readonly service = inject(AgentQualityService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly fb = inject(FormBuilder);

  readonly scores = RATING_SCORES;
  summary: AgentRatingSummary | null = null;
  loading = false;
  readonly form = this.fb.nonNullable.group({ agentUserId: '' });

  load(): void {
    const agentUserId = this.form.getRawValue().agentUserId.trim();
    if (!agentUserId) {
      this.toast.error(this.translate.instant(AGENT_QUALITY_KEYS.enterAgent));
      return;
    }
    this.loading = true;
    this.summary = null;
    this.service.ratings(agentUserId).subscribe({
      next: (summary) => {
        this.loading = false;
        this.summary = summary;
      },
      error: () => {
        this.loading = false;
        this.toast.error(this.translate.instant(AGENT_QUALITY_KEYS.loadFailed));
      },
    });
  }

  /** How many ratings gave this score. */
  count(score: string): number {
    return this.summary?.distribution[score] ?? 0;
  }
}
