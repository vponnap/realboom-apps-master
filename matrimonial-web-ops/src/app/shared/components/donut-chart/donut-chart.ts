import { Component, Input } from '@angular/core';

export interface DonutSegment {
  label: string;
  value: number;
  color: string;
}

interface ComputedSegment extends DonutSegment {
  dashArray: string;
  dashOffset: number;
}

const RADIUS = 40;
const CIRCUMFERENCE = 2 * Math.PI * RADIUS;

/**
 * A hand-rolled SVG donut chart (stroke-dasharray/offset math, no charting
 * library) — mirrors the reference RailCab admin dashboard's own approach
 * of computing chart geometry directly rather than adding a dependency.
 */
@Component({
  selector: 'app-donut-chart',
  standalone: false,
  templateUrl: './donut-chart.html',
  styleUrl: './donut-chart.scss',
})
export class DonutChart {
  @Input() segments: DonutSegment[] = [];
  /** Already-translated text under the total; the translated "Total" when empty. */
  @Input() centerLabel = '';

  readonly radius = RADIUS;

  get total(): number {
    return this.segments.reduce((sum, s) => sum + s.value, 0);
  }

  get computedSegments(): ComputedSegment[] {
    const total = this.total;
    if (total === 0) return [];
    let cumulative = 0;
    return this.segments
      .filter((s) => s.value > 0)
      .map((s) => {
        const length = (s.value / total) * CIRCUMFERENCE;
        const segment: ComputedSegment = {
          ...s,
          dashArray: `${length} ${CIRCUMFERENCE - length}`,
          dashOffset: -cumulative,
        };
        cumulative += length;
        return segment;
      });
  }
}
