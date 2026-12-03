import { Component, Input } from '@angular/core';

/** Centered spinner with a label (default adminShared.states.loading). `label` must be localised when set. */
@Component({
  selector: 'app-loading-state',
  standalone: false,
  template: `
    <div class="state state--loading" role="status" aria-live="polite">
      <span class="spinner-border spinner-border-sm" aria-hidden="true"></span>
      <span>{{ label || ('walletAdminShared.states.loading' | translate) }}</span>
    </div>
  `,
  styleUrl: './view-states.scss',
})
export class LoadingState {
  @Input() label = '';
}
