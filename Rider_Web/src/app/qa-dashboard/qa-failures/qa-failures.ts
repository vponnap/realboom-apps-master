import { Component } from '@angular/core';

import { emptyFilters, normalizeFailures, shortMessage } from '../qa-dashboard.helpers';
import { QaFailingCase, QaFailures, QaFilters } from '../qa-dashboard.models';
import { QaScreenBase } from '../qa-screen-base';

/**
 * QA automation > Failure analysis: what failed, grouped by cause and by module, the test cases that fail most and the
 * ones that both pass and fail (flaky), so the first thing to fix is clear.
 */
@Component({
  selector: 'app-qa-failures',
  standalone: false,
  templateUrl: './qa-failures.html',
  styleUrls: ['../qa-dashboard.shared.scss', './qa-failures.scss'],
})
export class QaFailuresPage extends QaScreenBase {
  filters: QaFilters = emptyFilters();
  failures: QaFailures = normalizeFailures(null);
  loaded = false;

  protected onWorkspaceChange(): void {
    this.filters = emptyFilters();
    this.facets = null;
    this.loadFacets();
    this.reload();
  }

  reload(): void {
    if (!this.access.can(this.privileges.failureRead)) return;
    this.load(
      this.svc.failures(this.workspace, this.filters),
      (failures) => {
        this.failures = failures;
        this.loaded = true;
      },
      () => {
        this.failures = normalizeFailures(null);
        this.loaded = false;
      },
    );
  }

  onFiltersChange(filters: QaFilters): void {
    this.filters = filters;
    this.reload();
  }

  /** Share of the largest category, so the bars are drawn against the same scale. */
  barPercent(count: number, max: number): number {
    return max > 0 ? Math.round((count / max) * 100) : 0;
  }

  get maxCategory(): number {
    return Math.max(0, ...this.failures.byCategory.map((c) => c.count));
  }

  get maxModuleFailed(): number {
    return Math.max(0, ...this.failures.byModule.map((m) => m.failed));
  }

  get isEmpty(): boolean {
    return this.loaded && this.failures.totalFailed === 0 && this.failures.flaky.length === 0;
  }

  message(row: QaFailingCase): string {
    return shortMessage(row.failureMessage);
  }
}
