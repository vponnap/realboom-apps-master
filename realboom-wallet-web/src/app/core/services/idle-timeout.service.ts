import { DestroyRef, Injectable, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Dialog, DialogRef } from '@angular/cdk/dialog';
import { DEFAULT_INTERRUPTSOURCES, Idle } from '@ng-idle/core';
import { BehaviorSubject } from 'rxjs';
import { IDLE_TIMEOUT_CONFIG, IDLE_TIMEOUT_PANEL_CLASS } from '../constants/idle-timeout.constants';
import {
  IdleTimeoutDialog,
  IdleTimeoutDialogData,
  IdleTimeoutDialogResult,
} from '../dialogs/idle-timeout-dialog/idle-timeout-dialog';
import { AuthService } from './auth.service';

/**
 * Signs the user out after a period of inactivity (ported from Rider_Web). While a user is signed in it watches
 * for activity; after {@link IDLE_TIMEOUT_CONFIG.idleSeconds} of none it opens a warning with a countdown, and if
 * the user does not choose "stay signed in" within {@link IDLE_TIMEOUT_CONFIG.warningSeconds} the session is ended
 * and a "timed out" notice is shown. Once the warning is open, activity no longer resets it: the user must choose.
 */
@Injectable({ providedIn: 'root' })
export class IdleTimeoutService {
  private readonly idle = inject(Idle);
  private readonly auth = inject(AuthService);
  private readonly dialog = inject(Dialog);
  private readonly destroyRef = inject(DestroyRef);

  private readonly secondsLeft$ = new BehaviorSubject<number>(IDLE_TIMEOUT_CONFIG.warningSeconds);
  private warningRef: DialogRef<IdleTimeoutDialogResult, IdleTimeoutDialog> | null = null;
  private started = false;

  /** Idempotent: wires the idle watcher to the signed-in state. Call once at app start. */
  start(): void {
    if (this.started) {
      return;
    }
    this.started = true;

    this.idle.setIdle(IDLE_TIMEOUT_CONFIG.idleSeconds);
    this.idle.setTimeout(IDLE_TIMEOUT_CONFIG.warningSeconds);

    this.idle.onIdleStart.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.openWarning());
    this.idle.onTimeoutWarning
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((seconds: number) => this.secondsLeft$.next(seconds));
    this.idle.onTimeout.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.expire());

    this.auth.user$.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => {
      if (this.auth.isAuthenticated()) {
        // A background token refresh re-emits the user; that is not user activity, so it must not restart a
        // watcher that is already counting down.
        if (!this.idle.isRunning()) {
          this.watch();
        }
      } else {
        this.stopWatching();
      }
    });
  }

  private watch(): void {
    this.idle.setInterrupts(DEFAULT_INTERRUPTSOURCES);
    this.idle.watch();
  }

  private stopWatching(): void {
    this.idle.stop();
    this.closeWarning();
  }

  private openWarning(): void {
    if (!this.auth.isAuthenticated()) {
      this.stopWatching();
      return;
    }
    // Activity must not dismiss the warning (see class doc): only an explicit choice does.
    this.idle.clearInterrupts();
    this.secondsLeft$.next(IDLE_TIMEOUT_CONFIG.warningSeconds);
    this.closeWarning();

    const data: IdleTimeoutDialogData = { mode: 'warning', secondsLeft$: this.secondsLeft$.asObservable() };
    const ref = this.dialog.open<IdleTimeoutDialogResult, IdleTimeoutDialogData, IdleTimeoutDialog>(
      IdleTimeoutDialog,
      { disableClose: true, autoFocus: 'dialog', panelClass: IDLE_TIMEOUT_PANEL_CLASS, data },
    );
    this.warningRef = ref;
    ref.closed.subscribe((choice) => {
      if (this.warningRef !== ref) {
        return; // closed by the service itself (timeout or sign-out), not by the user
      }
      this.warningRef = null;
      if (choice === 'logout') {
        this.idle.stop();
        this.auth.logout();
      } else {
        this.watch();
      }
    });
  }

  private expire(): void {
    this.closeWarning();
    this.idle.stop();
    if (!this.auth.isAuthenticated()) {
      return;
    }
    this.auth.logout();
    this.dialog.open<IdleTimeoutDialogResult, IdleTimeoutDialogData, IdleTimeoutDialog>(IdleTimeoutDialog, {
      disableClose: true,
      autoFocus: 'dialog',
      panelClass: IDLE_TIMEOUT_PANEL_CLASS,
      data: { mode: 'expired' },
    });
  }

  private closeWarning(): void {
    const ref = this.warningRef;
    this.warningRef = null;
    ref?.close();
  }
}
