import { Component, Input } from '@angular/core';
import { StatusTone } from '../ui.constants';

/**
 * Small coloured pill for a status. `label` must already be the localised text (translate a status key map
 * in the screen, falling back to the raw code); the tone comes from `statusTone(map, code)`.
 */
@Component({
  selector: 'app-status-badge',
  standalone: false,
  templateUrl: './status-badge.html',
  styleUrl: './status-badge.scss',
})
export class StatusBadge {
  @Input() tone: StatusTone = 'neutral';
  @Input() label = '';
  /** Optional bootstrap-icons class, e.g. `bi-check-circle`. */
  @Input() icon = '';
}
