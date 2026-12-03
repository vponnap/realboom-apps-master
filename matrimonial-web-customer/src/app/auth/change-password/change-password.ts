import { Component, DestroyRef, inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { Subscription, timer } from 'rxjs';
import { finalize, map, take } from 'rxjs/operators';
import { HOME_PATH, LOGIN_FAILED_MESSAGE_KEY, MIN_PASSWORD_LENGTH, PROFILE_PATH } from '../../core/constants/auth.constants';
import { AuthService } from '../../core/services/auth.service';
import { BrandingService } from '../../core/services/branding.service';
import { CHANGE_PASSWORD_I18N, PasswordVisibility, REDIRECT_SECONDS } from './change-password.constants';

/**
 * Two uses of one screen. Right after a member signs in with the temporary password they were emailed they must choose their own
 * password before anything else (the route guard keeps them here until they have). Any signed-in member can also open it from the
 * profile menu to change their password without signing out; then it offers a way back instead of insisting. Once the new
 * password is saved a confirmation is shown first, so the member sees that it worked before moving on.
 */
@Component({
  selector: 'app-change-password',
  templateUrl: './change-password.html',
  styleUrls: ['../login/login.scss', './change-password.scss'],
  standalone: false,
})
export class ChangePassword {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);
  private countdown?: Subscription;

  constructor() {
    this.destroyRef.onDestroy(() => this.countdown?.unsubscribe());
  }

  readonly branding = inject(BrandingService).branding;
  readonly i18n = CHANGE_PASSWORD_I18N;
  readonly minPasswordLength = MIN_PASSWORD_LENGTH;

  readonly form = this.fb.nonNullable.group({
    current: ['', [Validators.required]],
    newPassword: ['', [Validators.required, Validators.minLength(MIN_PASSWORD_LENGTH)]],
    confirm: ['', [Validators.required]],
  });

  /** True for a first sign-in with a temporary password: there is no way back until the password is changed. */
  readonly forced = !!this.auth.currentUser?.mustChangePassword;

  readonly visible: PasswordVisibility = { current: false, newPassword: false, confirm: false };
  loading = false;
  /** True once the password was saved: the screen then shows a confirmation instead of the form. */
  done = false;
  /** Seconds until the member is taken home on their own; 0 once they chose where to go (or it ran out). */
  redirectIn = 0;
  /** The member's first name for the greeting, when the session knows a name. */
  readonly firstName = (this.auth.currentUser?.name ?? '').trim().split(/\s+/)[0] ?? '';
  /** Why the last attempt failed: UAM's own message (API data, shown as is) or a translated fallback. */
  errorMessage: string | null = null;

  /** True when the two new-password boxes differ. */
  get passwordsDiffer(): boolean {
    return this.form.controls.confirm.value !== this.form.controls.newPassword.value;
  }

  /** Shows or hides what was typed in one password box. */
  toggleVisible(field: keyof PasswordVisibility): void {
    this.visible[field] = !this.visible[field];
  }

  submit(): void {
    if (this.loading) return;
    const { current, newPassword, confirm } = this.form.controls;
    if (this.form.invalid || this.passwordsDiffer) {
      [current, newPassword, confirm].forEach((control) => control.markAsTouched());
      return;
    }
    this.loading = true;
    this.errorMessage = null;
    this.auth
      .changePassword(current.value, newPassword.value)
      .pipe(finalize(() => (this.loading = false)))
      .subscribe({
        next: () => this.showConfirmation(),
        error: (err: unknown) => (this.errorMessage = this.failureMessage(err)),
      });
  }

  /** Leaves the confirmation (or the form, when the change is not forced) for the app's home page. */
  cancel(): void {
    this.leaveTo(HOME_PATH);
  }

  /** From the confirmation to the member's own profile. */
  goToProfile(): void {
    this.leaveTo(PROFILE_PATH);
  }

  private leaveTo(path: string): void {
    this.countdown?.unsubscribe();
    this.redirectIn = 0;
    void this.router.navigateByUrl(path);
  }

  /** Shows the confirmation and starts the count to the automatic move to the home page. */
  private showConfirmation(): void {
    this.done = true;
    this.redirectIn = REDIRECT_SECONDS;
    this.countdown = timer(1000, 1000)
      .pipe(
        take(REDIRECT_SECONDS),
        map((tick) => REDIRECT_SECONDS - tick - 1),
      )
      .subscribe((left) => {
        this.redirectIn = left;
        if (left === 0) this.leaveTo(HOME_PATH);
      });
  }

  /** Leaves without changing the password: the session is closed and the sign-in page opens. */
  signOut(): void {
    this.auth.logout();
  }

  private failureMessage(err: unknown): string {
    if (err && typeof err === 'object' && 'error' in err) {
      const body = (err as { error: unknown }).error;
      if (body && typeof body === 'object') {
        const { message, detail } = body as { message?: unknown; detail?: unknown };
        if (typeof message === 'string' && message) return message;
        if (typeof detail === 'string' && detail) return detail;
      }
    }
    return this.translate.instant(LOGIN_FAILED_MESSAGE_KEY);
  }
}
