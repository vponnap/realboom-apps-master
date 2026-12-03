import { Component, OnInit } from '@angular/core';
import { FormBuilder, FormGroup, Validators, AbstractControl } from '@angular/forms';
import { Router } from '@angular/router';
import { ApiService } from '../../shared/services/api-service';
import { AdminAuthEndpoints } from '../../shared/api-endpoints';
import { NotificationService } from '../../shared/services/notification-service';
import { AuthService } from '../../shared/services/auth-service';
import { TranslateService } from '@ngx-translate/core';

function matchPasswords(control: AbstractControl) {
  const np = control.get('new_password')?.value;
  const cp = control.get('confirm_password')?.value;
  return np === cp ? null : { mismatch: true };
}

@Component({
  selector: 'app-change-password',
  templateUrl: './change-password.html',
  standalone: false,
  styleUrl: './change-password.scss',
})
export class ChangePassword implements OnInit {
  /** Brand name interpolated into translated strings (kept Latin-script in every language). */
  readonly appName = 'BEST RIDE';
  form!: FormGroup;
  loading = false;
  hideCurrentPassword = true;
  hideNewPassword = true;
  hideConfirmPassword = true;

  constructor(
    private fb: FormBuilder,
    private api: ApiService,
    private auth: AuthService,
    private router: Router,
    private notify: NotificationService,
    private translate: TranslateService,
  ) {}

  ngOnInit(): void {
    this.form = this.fb.group(
      {
        current_password: ['', Validators.required],
        new_password:     ['', [Validators.required, Validators.minLength(13)]],
        confirm_password: ['', Validators.required],
      },
      { validators: matchPasswords },
    );
  }

  onSubmit(): void {
    if (this.form.invalid || this.loading) {
      this.form.markAllAsTouched();
      return;
    }
    this.loading = true;

    const { current_password, new_password } = this.form.value;
    this.api.post(AdminAuthEndpoints.changePassword(), { requestObject: { oldPassword: current_password, newPassword: new_password } }).subscribe({
      next: () => {
        this.loading = false;
        this.notify.success(this.translate.instant('auth.changePassword.messages.success'));
        this.router.navigate(['/dashboard']);
      },
      error: (err: any) => {
        this.loading = false;
        this.notify.error(err.error?.detail ?? this.translate.instant('auth.changePassword.messages.failure'));
      },
    });
  }

  get currentPasswordCtrl() { return this.form.get('current_password'); }
  get newPasswordCtrl() { return this.form.get('new_password'); }
  get confirmPasswordCtrl() { return this.form.get('confirm_password'); }

  get passwordChecks(): Array<{ label: string; valid: boolean }> {
    const value = this.newPasswordCtrl?.value ?? '';
    return [
      { label: 'auth.changePassword.checks.length', valid: value.length >= 13 },
      { label: 'auth.changePassword.checks.case', valid: /[A-Z]/.test(value) && /[a-z]/.test(value) },
      { label: 'auth.changePassword.checks.symbol', valid: /[\d\W_]/.test(value) },
    ];
  }

  get passwordStrength(): 'weak' | 'medium' | 'strong' {
    const passed = this.passwordChecks.filter(check => check.valid).length;
    if (passed >= 3) return 'strong';
    if (passed >= 2) return 'medium';
    return 'weak';
  }
}
