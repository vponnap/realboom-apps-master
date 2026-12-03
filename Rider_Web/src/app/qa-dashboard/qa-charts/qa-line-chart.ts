import { Component, Input, OnChanges } from '@angular/core';

import { QA_LINE_VIEW } from '../qa-dashboard.constants';
import { buildLinePoints, polyline } from '../qa-dashboard.helpers';
import { QaChartPoint } from '../qa-dashboard.models';
import { QaLineSeries, QaPlacedLine } from './qa-charts.models';

/**
 * One or more lines over time (oldest first). All lines share one scale. A legend names each line, hovering a point
 * gives its value, and the data is also available as a table.
 */
@Component({
  selector: 'app-qa-line-chart',
  standalone: false,
  templateUrl: './qa-line-chart.html',
  styleUrls: ['../qa-dashboard.shared.scss', './qa-charts.scss'],
})
export class QaLineChart implements OnChanges {
  @Input() series: QaLineSeries[] = [];
  /** Translation key of the chart's accessible name. */
  @Input() labelKey = '';

  readonly view = QA_LINE_VIEW;

  lines: QaPlacedLine[] = [];
  hovered: { line: QaPlacedLine; point: QaChartPoint } | null = null;
  showTable = false;
  /** The x-axis labels, from the longest series. */
  labels: string[] = [];

  ngOnChanges(): void {
    const max = Math.max(...this.series.flatMap((s) => s.values.map((v) => v.value)), 1);
    this.lines = this.series.map((series) => {
      const points = buildLinePoints(series.values, max);
      return { series, points, polyline: polyline(points) };
    });
    const longest = this.series.reduce((a, b) => (b.values.length > a.length ? b.values : a), [] as QaLineSeries['values']);
    this.labels = longest.map((v) => v.label);
    this.hovered = null;
  }

  get isEmpty(): boolean {
    return this.lines.every((l) => l.points.length === 0);
  }

  valueAt(line: QaPlacedLine, index: number): number | null {
    return line.series.values[index]?.value ?? null;
  }

  trackByKey(_: number, line: QaPlacedLine): string {
    return line.series.key;
  }
}
