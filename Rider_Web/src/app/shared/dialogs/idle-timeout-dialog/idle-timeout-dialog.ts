import { Component, Inject } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { Observable } from 'rxjs';
import { IDLE_TIMEOUT_I18N, IdleTimeoutDialogMode } from '../../services/idle-timeout.constants';

export interface IdleTimeoutDialogData {
  mode: IdleTimeoutDialogMode;
  /** Seconds left before the session ends; only used in 'warning' mode. */
  secondsLeft$?: Observable<number>;
}

/** What the user chose in the warning dialog. */
export type IdleTimeoutDialogResult = 'stay' | 'logout';

/**
 * Shown by IdleTimeoutService: a "still there?" warning with a live countdown (stay signed in or
 * log out), and, once the session has ended, a single-button "session timed out" notice.
 */
@Component({
  selector: 'app-idle-timeout-dialog',
  standalone: false,
  templateUrl: './idle-timeout-dialog.html',
  styleUrls: ['./idle-timeout-dialog.scss'],
})
export class IdleTimeoutDialog {
  readonly i18n = IDLE_TIMEOUT_I18N;

  constructor(
    private dialogRef: MatDialogRef<IdleTimeoutDialog, IdleTimeoutDialogResult>,
    @Inject(MAT_DIALOG_DATA) public data: IdleTimeoutDialogData,
  ) {}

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
