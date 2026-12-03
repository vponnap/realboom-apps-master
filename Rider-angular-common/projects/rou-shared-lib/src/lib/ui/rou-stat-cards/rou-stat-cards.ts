import { Component, Input } from '@angular/core';

export type RouStatTone = 'blue' | 'purple' | 'orange' | 'green';

export interface RouStatCardItem {
  /** Already-translated label, e.g. "Total". */
  label: string;
  value: number | string;
  /** Bootstrap Icons class, e.g. "bi-people-fill". */
  icon: string;
  tone: RouStatTone;
}

/** Row of headline number cards shown above a list. */
@Component({
  selector: 'rou-stat-cards',
  templateUrl: './rou-stat-cards.html',
  styleUrl: './rou-stat-cards.scss',
  standalone: false,
})
export class RouStatCards {
  @Input() stats: RouStatCardItem[] = [];
}
