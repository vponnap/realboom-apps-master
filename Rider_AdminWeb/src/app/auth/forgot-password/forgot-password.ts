import { Component, OnDestroy } from '@angular/core';
import { FormBuilder, FormGroup, Validators, AbstractControl } from '@angular/forms';
import { Router } from '@angular/router';
import { ApiService } from '../../shared/services/api-service';
import { NotificationService } from '../../shared/services/notification-service';
import { TranslateService } from '@ngx-translate/core';

function matchPasswords(control: AbstractControl) {
  const np = control.get('new_password')?.value;
  const cp = control.get('confirm_password')?.value;
  return np === cp ? null : { mismatch: true };
}

@Component({
  selector: 'app-forgot-password',
  templateUrl: './forgot-password.html',
  standalone: false,
  styleUrl: './forgot-password.scss',
})
export class ForgotPassword implements OnDestroy {
  /** Brand name interpolated into translated strings (kept Latin-script in every language). */
  readonly appName = 'BEST RIDE';
  step: 'email' | 'reset' = 'email';
  loading = false;
  sentEmail = '';
  hideNewPassword = true;
  hideConfirmPassword = true;
  otpCooldown = 0;
  private cooldownRef?: ReturnType<typeof setInterval>;

  emailForm: FormGroup;
  resetForm: FormGroup;

  constructor(
    private fb: FormBuilder,
    private api: ApiService,
    private router: Router,
    private notify: NotificationService,
    private translate: TranslateService,
  ) {
    this.emailForm = this.fb.group({
      email: ['', [Validators.required, Validators.email]],
    });
    this.resetForm = this.fb.group(
      {
        otp:              ['', [Validators.required, Validators.minLength(4)]],
        new_password:     ['', [Validators.required, Validators.minLength(13)]],
        confirm_password: ['', Validators.required],
      },
      { validators: matchPasswords },
    );
  }

  sendOtp(): void {
    if (this.emailForm.invalid || this.loading) {
      this.emailForm.markAllAsTouched();
      return;
    }
    this.loading = true;
    const { email } = this.emailForm.value;
    this.api.post('/auth/forgot-password', { email }).subscribe({
      next: () => {
        this.loading = false;
        this.sentEmail = email;
        this.step = 'reset';
        this.notify.success(this.translate.instant('auth.forgotPassword.messages.otpSent'));
        this.startCooldown();
      },
      error: (err: any) => {
        this.loading = false;
        this.notify.error(err.error?.detail ?? err.error?.message ?? this.translate.instant('auth.forgotPassword.messages.otpFailed'));
      },
    });
  }

  resetPassword(): void {
    if (this.resetForm.invalid || this.loading) {
      this.resetForm.markAllAsTouched();
      return;
    }
    this.loading = true;
    const { otp, new_password } = this.resetForm.value;
    this.api.post('/auth/reset-password', { email: this.sentEmail, otp, newPassword: new_password }).subscribe({
      next: () => {
        this.loading = false;
        this.notify.success(this.translate.instant('auth.forgotPassword.messages.resetSuccess'));
        this.router.navigate(['/auth/login']);
      },
      error: (err: any) => {
        this.loading = false;
        this.notify.error(err.error?.detail ?? err.error?.message ?? this.translate.instant('auth.forgotPassword.messages.resetFailed'));
      },
    });
  }

  resendOtp(): void {
    if (this.otpCooldown > 0) return;
    this.step = 'email';
    this.resetForm.reset();
  }

  private startCooldown(): void {
    this.otpCooldown = 60;
    clearInterval(this.cooldownRef);
    this.cooldownRef = setInterval(() => {
      this.otpCooldown--;
      if (this.otpCooldown <= 0) clearInterval(this.cooldownRef);
    }, 1000);
  }

  ngOnDestroy(): void {
    clearInterval(this.cooldownRef);
  }

  get emailCtrl() { return this.emailForm.get('email'); }
  get otpCtrl() { return this.resetForm.get('otp'); }
  get newPasswordCtrl() { return this.resetForm.get('new_password'); }
  get confirmPasswordCtrl() { return this.resetForm.get('confirm_password'); }

  get passwordChecks(): Array<{ label: string; valid: boolean }> {
    const value = this.newPasswordCtrl?.value ?? '';
    return [
      { label: 'auth.forgotPassword.resetStep.checks.length', valid: value.length >= 13 },
      { label: 'auth.forgotPassword.resetStep.checks.case', valid: /[A-Z]/.test(value) && /[a-z]/.test(value) },
      { label: 'auth.forgotPassword.resetStep.checks.symbol', valid: /[\d\W_]/.test(value) },
    ];
  }

  get passwordStrength(): 'weak' | 'medium' | 'strong' {
    const passed = this.passwordChecks.filter(c => c.valid).length;
    if (passed >= 3) return 'strong';
    if (passed >= 2) return 'medium';
    return 'weak';
  }
}
