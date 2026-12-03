import { Component, Input } from '@angular/core';

export interface BarItem {
  label: string;
  value: number;
  color?: string;
}

/** A hand-rolled horizontal bar chart (plain CSS width %, no library). */
@Component({
  selector: 'app-bar-chart',
  standalone: false,
  templateUrl: './bar-chart.html',
  styleUrl: './bar-chart.scss',
})
export class BarChart {
  @Input() items: BarItem[] = [];

  get maxValue(): number {
    return Math.max(1, ...this.items.map((i) => i.value));
  }

  pct(value: number): number {
    return Math.max(2, (value / this.maxValue) * 100);
  }
}
