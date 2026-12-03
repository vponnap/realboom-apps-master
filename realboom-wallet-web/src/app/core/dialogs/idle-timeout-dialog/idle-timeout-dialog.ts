import { Component, inject } from '@angular/core';
import { DIALOG_DATA, DialogRef } from '@angular/cdk/dialog';
import { Observable } from 'rxjs';
import { IDLE_TIMEOUT_I18N, IdleTimeoutDialogMode } from '../../constants/idle-timeout.constants';

export interface IdleTimeoutDialogData {
  mode: IdleTimeoutDialogMode;
  /** Seconds left before the session ends; only used in 'warning' mode. */
  secondsLeft$?: Observable<number>;
}

/** What the user chose in the warning dialog. */
export type IdleTimeoutDialogResult = 'stay' | 'logout';

/**
 * Shown by IdleTimeoutService: a "still there?" warning with a live countdown (stay signed in or log out), and,
 * once the session has ended, a single-button "session timed out" notice. Opened through the CDK dialog (no Angular
 * Material in this app's own code); the component draws its own card surface.
 */
@Component({
  selector: 'app-idle-timeout-dialog',
  standalone: false,
  templateUrl: './idle-timeout-dialog.html',
  styleUrl: './idle-timeout-dialog.scss',
})
export class IdleTimeoutDialog {
  private readonly dialogRef = inject<DialogRef<IdleTimeoutDialogResult, IdleTimeoutDialog>>(DialogRef);
  readonly data = inject<IdleTimeoutDialogData>(DIALOG_DATA);
  readonly i18n = IDLE_TIMEOUT_I18N;

  get isWarning(): boolean {
    return this.data.mode === 'warning';
  }

  stay(): void {
    this.dialogRef.close('stay');
  }

  logout(): void {
    this.dialogRef.close('logout');
  }

  /** Closes the "session timed out" notice. */
  dismiss(): void {
    this.dialogRef.close();
  }
}
