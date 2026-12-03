import { Component, OnInit, inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { finalize } from 'rxjs/operators';
import {
  LOGIN_FAILED_MESSAGE_KEY,
  LOGOUT_REASON_MESSAGE_KEYS,
  LOGOUT_REASON_PARAM,
  LOGOUT_REASONS,
  LogoutReason,
} from '../../core/constants/auth.constants';
import { LoginOutcome } from '../../core/models/auth.models';
import { AuthService } from '../../core/services/auth.service';
import { BrandingService } from '../../core/services/branding.service';
import { WalletAccessService } from '../../core/services/wallet-access.service';
import { LOGIN_I18N, LoginNotice, LoginStep, TOTP_CODE_LENGTH, TOTP_CODE_PATTERN } from './login.constants';

/**
 * Sign-in for agents and wallet administrators: username/password, then an authenticator code when the account has
 * MFA. A user UAM accepts but who may not use this portal (or who must first change their password in the main
 * portal) has the issued tokens discarded locally, without UAM logout, so their other sessions stay signed in.
 */
@Component({
  selector: 'app-login',
  templateUrl: './login.html',
  styleUrl: './login.scss',
  standalone: false,
})
export class Login implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);
  private readonly access = inject(WalletAccessService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly translate = inject(TranslateService);

  readonly branding = inject(BrandingService).branding;
  readonly i18n = LOGIN_I18N;
  readonly totpLength = TOTP_CODE_LENGTH;

  readonly form = this.fb.nonNullable.group({
    username: ['', Validators.required],
    password: ['', Validators.required],
    totpCode: [''],
  });

  step: LoginStep = 'credentials';
  loading = false;
  hidePassword = true;
  /** A translated notice (sign-out reason, access refused, password change needed). */
  notice: LoginNotice | null = null;
  /** Why the last attempt failed: UAM's own message (API data, shown as is) or a translated fallback. */
  errorMessage: string | null = null;

  ngOnInit(): void {
    const reason = this.route.snapshot.queryParamMap.get(LOGOUT_REASON_PARAM);
    const key = reason ? LOGOUT_REASON_MESSAGE_KEYS[reason as LogoutReason] : undefined;
    if (key) {
      this.notice = { key, tone: reason === LOGOUT_REASONS.sessionExpired ? 'info' : 'warning' };
    }
  }

  get usernameCtrl() {
    return this.form.controls.username;
  }

  get passwordCtrl() {
    return this.form.controls.password;
  }

  get totpCtrl() {
    return this.form.controls.totpCode;
  }

  submit(): void {
    if (this.loading) return;
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const { username, password, totpCode } = this.form.getRawValue();
    this.loading = true;
    this.errorMessage = null;
    this.notice = null;
    this.auth
      .login({ username: username.trim(), password, totpCode: this.step === 'mfa' ? totpCode : undefined })
      .pipe(finalize(() => (this.loading = false)))
      .subscribe({
        next: (outcome) => this.handle(outcome),
        error: (err: unknown) => (this.errorMessage = this.failureMessage(err)),
      });
  }

  /** Leaves the code step and returns to username/password. */
  backToCredentials(): void {
    this.setStep('credentials');
    this.errorMessage = null;
  }

  private handle(outcome: LoginOutcome): void {
    switch (outcome.kind) {
      case 'mfaRequired':
        this.setStep('mfa');
        return;
      case 'passwordChangeRequired':
        this.resetToCredentials();
        this.notice = { key: LOGOUT_REASON_MESSAGE_KEYS[LOGOUT_REASONS.passwordChange], tone: 'warning' };
        return;
      case 'signedIn': {
        const landing = this.access.isAllowed() ? this.access.landingPath() : null;
        if (!landing) {
          // Not an agent or wallet administrator: drop the tokens here only (UAM logout would also sign them out
          // of the customer app).
          this.auth.clearSession();
          this.resetToCredentials();
          this.notice = { key: LOGOUT_REASON_MESSAGE_KEYS[LOGOUT_REASONS.accessDenied], tone: 'warning' };
          return;
        }
        void this.router.navigateByUrl(landing);
        return;
      }
    }
  }

  private setStep(step: LoginStep): void {
    this.step = step;
    const totp = this.totpCtrl;
    totp.setValue('');
    totp.setValidators(step === 'mfa' ? [Validators.required, Validators.pattern(TOTP_CODE_PATTERN)] : []);
    totp.updateValueAndValidity();
    totp.markAsUntouched();
  }

  private resetToCredentials(): void {
    this.setStep('credentials');
    this.passwordCtrl.setValue('');
    this.passwordCtrl.markAsUntouched();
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
