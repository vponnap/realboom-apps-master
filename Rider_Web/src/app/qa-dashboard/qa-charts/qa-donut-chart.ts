import { Component, Input, OnChanges } from '@angular/core';

import { QA_DONUT_VIEW, QA_STATUSES, QA_STATUS_COLORS, QA_STATUS_KEYS } from '../qa-dashboard.constants';
import { buildDonut, formatPct } from '../qa-dashboard.helpers';
import { QaDonutSlice, QaStatus, QaTestCaseTotals } from '../qa-dashboard.models';

/** The overall pass / fail / skip split as a ring with the pass share in the middle, a legend with the counts and a table view. */
@Component({
  selector: 'app-qa-donut-chart',
  standalone: false,
  templateUrl: './qa-donut-chart.html',
  styleUrls: ['../qa-dashboard.shared.scss', './qa-charts.scss'],
})
export class QaDonutChart implements OnChanges {
  @Input() totals: Pick<QaTestCaseTotals, 'passed' | 'failed' | 'skipped'> = { passed: 0, failed: 0, skipped: 0 };

  readonly view = QA_DONUT_VIEW;
  readonly statuses = QA_STATUSES;
  readonly colors = QA_STATUS_COLORS;
  readonly statusKeys = QA_STATUS_KEYS;

  slices: QaDonutSlice[] = [];
  successText = '0';
  showTable = false;

  ngOnChanges(): void {
    this.slices = buildDonut(this.totals);
    const total = this.totals.passed + this.totals.failed + this.totals.skipped;
    this.successText = formatPct(total > 0 ? (this.totals.passed / total) * 100 : 0);
  }

  countOf(status: QaStatus): number {
    return status === 'PASSED' ? this.totals.passed : status === 'FAILED' ? this.totals.failed : this.totals.skipped;
  }
}
