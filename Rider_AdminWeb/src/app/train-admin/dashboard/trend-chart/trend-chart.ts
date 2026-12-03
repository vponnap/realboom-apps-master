import { Component, Input, OnChanges } from '@angular/core';
import { CHART_HEIGHT, CHART_WIDTH } from '../dashboard.constants';
import { ChartPoint } from '../dashboard.models';
import { ChartGeometry, buildChartGeometry } from '../dashboard.utils';

/**
 * Compact dependency-free chart: an area/line chart (`variant="line"`) or vertical bars (`variant="bars"`).
 * `ariaLabel` must already be localised; each point carries a native tooltip (`<title>`) with its label and value.
 */
@Component({
  selector: 'app-train-trend-chart',
  standalone: false,
  template: `
    <figure class="chart" [class.chart--bars]="variant === 'bars'">
      <svg class="chart__svg" role="img" [attr.aria-label]="ariaLabel" [attr.viewBox]="'0 0 ' + width + ' ' + height"
        preserveAspectRatio="none">
        <ng-container *ngIf="variant === 'line'; else barsTpl">
          <polygon class="chart__area" [attr.points]="geometry.area"></polygon>
          <polyline class="chart__line" [attr.points]="geometry.line" fill="none"></polyline>
          <circle *ngFor="let d of geometry.dots; let i = index" class="chart__dot" [attr.cx]="d.x" [attr.cy]="d.y" r="3">
            <title>{{ points[i].label }}: {{ points[i].value }}</title>
          </circle>
        </ng-container>
        <ng-template #barsTpl>
          <rect *ngFor="let b of geometry.bars; let i = index" class="chart__bar" [attr.x]="b.x" [attr.y]="b.y"
            [attr.width]="b.width" [attr.height]="b.height" rx="2">
            <title>{{ points[i].label }}: {{ points[i].value }}</title>
          </rect>
        </ng-template>
      </svg>
      <figcaption class="chart__labels">
        <span *ngFor="let p of points">{{ p.label }}</span>
      </figcaption>
    </figure>
  `,
  styles: [
    `
      :host { display: block; font-family: 'Outfit', 'Poppins', sans-serif; --chart-brand: var(--theme-hero-start, #0B6E4F); }
      .chart { margin: 0; }
      .chart__svg { width: 100%; height: 150px; display: block; overflow: visible; }
      .chart__line { stroke: var(--chart-brand); stroke-width: 2; vector-effect: non-scaling-stroke; }
      .chart__area { fill: color-mix(in srgb, var(--chart-brand) 14%, transparent); }
      .chart__dot { fill: var(--workspace-panel, #fff); stroke: var(--chart-brand); stroke-width: 2; vector-effect: non-scaling-stroke; }
      .chart__bar { fill: color-mix(in srgb, var(--chart-brand) 75%, transparent); }
      .chart__bar:hover { fill: var(--chart-brand); }
      .chart__labels { display: flex; justify-content: space-between; gap: 2px; font-size: .7rem; font-weight: 600; color: var(--edu-muted, #5a6a7e); margin-top: 6px; }
      .chart__labels span { flex: 1; text-align: center; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
      /* the time axis stays left-to-right even in Arabic */
      .chart { direction: ltr; }
    `,
  ],
})
export class TrendChart implements OnChanges {
  @Input() points: readonly ChartPoint[] = [];
  @Input() variant: 'line' | 'bars' = 'line';
  @Input() ariaLabel = '';

  readonly width = CHART_WIDTH;
  readonly height = CHART_HEIGHT;
  geometry: ChartGeometry = buildChartGeometry([]);

  ngOnChanges(): void {
    this.geometry = buildChartGeometry(this.points.map((p) => p.value));
  }
}
