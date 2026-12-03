import { Component, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';

import { ToastService } from '../../shared/services/toast-service';
import { FUNNEL_DEFAULT_DAYS, FUNNEL_LOAD_FAILED_KEY, FUNNEL_PERIODS, FUNNEL_STEP_KEYS } from './funnel.constants';
import { FunnelReport, FunnelStep } from './funnel.models';
import { FunnelService } from './funnel.service';

/**
 * How broker-led proposals progress, for the franchises the user may reach (or the whole organization for HQ): the funnel from request
 * to a confirmed marriage, results per franchise, and the complaints still open. The funnel judges each proposal by where it stands now.
 */
@Component({
  selector: 'app-funnel',
  standalone: false,
  templateUrl: './funnel.html',
})
export class Funnel implements OnInit {
  private readonly service = inject(FunnelService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);

  readonly periods = FUNNEL_PERIODS;
  days = FUNNEL_DEFAULT_DAYS;
  report: FunnelReport | null = null;
  loading = false;

  ngOnInit(): void {
    this.load();
  }

  setDays(days: number): void {
    this.days = days;
    this.load();
  }

  stepKey(step: FunnelStep): string {
    return FUNNEL_STEP_KEYS[step.code] ?? step.code;
  }

  /** Share of proposals that ended in a confirmed marriage. */
  get conversion(): number {
    return this.report && this.report.total > 0 ? Math.round((this.report.confirmed * 1000) / this.report.total) / 10 : 0;
  }

  private load(): void {
    this.loading = true;
    this.service.funnel(this.days).subscribe({
      next: (report) => {
        this.loading = false;
        this.report = report;
      },
      error: () => {
        this.loading = false;
        this.toast.error(this.translate.instant(FUNNEL_LOAD_FAILED_KEY));
      },
    });
  }
}
