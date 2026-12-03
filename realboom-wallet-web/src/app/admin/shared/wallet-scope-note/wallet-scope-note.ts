import { Component, EventEmitter, Output, inject } from '@angular/core';
import { WalletScopeService } from '../wallet-scope.service';

/**
 * Says whether the screen shows every organization together or only the session's own, and lets the platform organization
 * switch. Nothing is drawn for anyone who cannot have the combined view. The screen reloads on {@code changed}.
 */
@Component({
  selector: 'app-wallet-scope-note',
  standalone: false,
  template: `
    <div class="wk-note" *ngIf="scope.state$ | async as state" [hidden]="!state.canSwitch" data-testid="scope-note">
      <i class="bi bi-buildings" aria-hidden="true"></i>
      {{ (state.allOrganizations ? 'walletHome.scope.showingAll' : 'walletHome.scope.showingOwn') | translate }}
      <button type="button" class="btn-secondary" (click)="toggle()">
        {{ (state.allOrganizations ? 'walletHome.scope.switchToOwn' : 'walletHome.scope.switchToAll') | translate }}
      </button>
    </div>
  `,
})
export class WalletScopeNote {
  readonly scope = inject(WalletScopeService);

  /** Emitted after the person switched the view, so the screen can read its data again. */
  @Output() readonly changed = new EventEmitter<void>();

  toggle(): void {
    this.scope.toggle();
    this.changed.emit();
  }
}
