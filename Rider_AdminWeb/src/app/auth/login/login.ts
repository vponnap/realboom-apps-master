import { Component, OnInit, inject } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { AuthService } from '../../shared/services/auth-service';
import { NotificationService } from '../../shared/services/notification-service';
import { TranslateService } from '@ngx-translate/core';

@Component({
  selector: 'app-login',
  templateUrl: './login.html',
  standalone: false,
  styleUrl: './login.scss',
})
export class Login implements OnInit {
  /** Brand name interpolated into translated strings (kept Latin-script in every language). */
  readonly appName = 'BEST RIDE';
  private readonly translate = inject(TranslateService);
  form!: FormGroup;
  loading = false;
  showTotp = false;
  hidePassword = true;

  constructor(
    private fb: FormBuilder,
    private auth: AuthService,
    private router: Router,
    private notify: NotificationService,
  ) {}

  ngOnInit(): void {
    if (this.auth.isAuthenticated()) {
      this.router.navigate(['/dashboard']);
      return;
    }
    this.form = this.fb.group({
      email:      ['', [Validators.required, Validators.email]],
      password:   ['', [Validators.required, Validators.minLength(13)]],
      totp_code:  [''],
    });
  }

  onSubmit(): void {
    if (this.form.invalid || this.loading) {
      this.form.markAllAsTouched();
      return;
    }
    this.loading = true;
    const { email, password, totp_code } = this.form.value;
    const credentials: any = { email, password };
    if (this.showTotp && totp_code) credentials.totpCode = totp_code;
    this.auth.login(credentials).subscribe({
      next: (data: any) => {
        this.loading = false;
        if (data.forcePasswordChange) {
          this.router.navigate(['/auth/change-password']);
        } else {
          this.router.navigate(['/dashboard']);
        }
      },
      error: (err: any) => {
        this.loading = false;
        const msg = err.error?.detail ?? err.error?.message ?? this.translate.instant('auth.login.messages.loginFailed');
        this.notify.error(msg);
      },
    });
  }
  goToForgotPassword(): void {
    this.router.navigate(['/auth/forgot-password']);
  }

  get emailCtrl() { return this.form.get('email'); }
  get passwordCtrl() { return this.form.get('password'); }
}
