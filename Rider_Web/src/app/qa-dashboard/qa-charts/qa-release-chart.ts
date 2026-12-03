import { Component, Input, OnChanges } from '@angular/core';

import { QA_BAR_VIEW, QA_STATUSES, QA_STATUS_COLORS, QA_STATUS_KEYS } from '../qa-dashboard.constants';
import { buildBars } from '../qa-dashboard.helpers';
import { QaBar, QaReleasePoint, QaStatus } from '../qa-dashboard.models';

/**
 * Pass / fail / skip per release as stacked bars (the newest twelve). A legend names the three statuses, a hover
 * line gives the numbers, and the same data is available as a table for screen readers and anyone who prefers it.
 */
@Component({
  selector: 'app-qa-release-chart',
  standalone: false,
  templateUrl: './qa-release-chart.html',
  styleUrls: ['../qa-dashboard.shared.scss', './qa-charts.scss'],
})
export class QaReleaseChart implements OnChanges {
  @Input() releases: QaReleasePoint[] = [];

  readonly view = QA_BAR_VIEW;
  readonly statuses = QA_STATUSES;
  readonly colors = QA_STATUS_COLORS;
  readonly statusKeys = QA_STATUS_KEYS;

  bars: QaBar[] = [];
  hovered: QaBar | null = null;
  showTable = false;

  ngOnChanges(): void {
    this.bars = buildBars(this.releases);
    this.hovered = null;
  }

  countOf(bar: QaBar, status: QaStatus): number {
    return bar.segments.find((s) => s.status === status)?.value ?? 0;
  }

  trackByRelease(_: number, bar: QaBar): string {
    return bar.release;
  }
}
