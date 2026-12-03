import { Component, Input } from '@angular/core';

/** "Nothing to show" block. `title`/`message` must be localised when set; the default title is adminShared.states.empty. */
@Component({
  selector: 'app-empty-state',
  standalone: false,
  template: `
    <div class="state state--empty">
      <i class="bi" [ngClass]="icon" aria-hidden="true"></i>
      <strong>{{ title || ('walletAdminShared.states.empty' | translate) }}</strong>
      <span *ngIf="message" class="state__body">{{ message }}</span>
      <ng-content></ng-content>
    </div>
  `,
  styleUrl: './view-states.scss',
})
export class EmptyState {
  @Input() title = '';
  @Input() message = '';
  @Input() icon = 'bi-inbox';
}
