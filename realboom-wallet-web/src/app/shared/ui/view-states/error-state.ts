import { Component, EventEmitter, Input, Output } from '@angular/core';

/**
 * Failed-load block with a Retry button (emits `retry`). `message` should come from
 * ApiErrorService.messageFor(err); empty shows the generic adminShared.states.errorBody.
 */
@Component({
  selector: 'app-error-state',
  standalone: false,
  template: `
    <div class="state state--error" role="alert">
      <i class="bi bi-exclamation-triangle" aria-hidden="true"></i>
      <strong>{{ title || ('walletAdminShared.states.error' | translate) }}</strong>
      <span class="state__body">{{ message || ('walletAdminShared.states.errorBody' | translate) }}</span>
      <button type="button" class="btn btn-sm btn-outline-secondary" (click)="retry.emit()">
        {{ 'walletAdminShared.buttons.retry' | translate }}
      </button>
    </div>
  `,
  styleUrl: './view-states.scss',
})
export class ErrorState {
  @Input() title = '';
  @Input() message = '';
  @Output() retry = new EventEmitter<void>();
}
