import { Component, OnInit, inject } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { AuthService } from '../../shared/services/auth-service';
import { GoogleAuthService } from '../../shared/services/google-auth-service';
import { NotificationService } from '../../shared/services/notification-service';

import { TranslateService } from '@ngx-translate/core';
import { BrandingService } from '../../shared/services/branding-service';
import { apiErrorMessage } from '../../shared/utils/api-error.helpers';
import { loginErrorKey } from './login.helpers';
import { LOGIN_DEFAULT_STORY_ILLUSTRATION } from './login.constants';

@Component({
  selector: 'app-login',
  templateUrl: './login.html',
  standalone: false,
  styleUrl: './login.scss',
})
export class Login implements OnInit {
  /** Per-deployment branding (app name, logo, tagline), loaded at runtime by BrandingService. */
  readonly branding = inject(BrandingService).branding;
  /** Picture above the story: the rail-cab scene with the default story, otherwise the deployment's own (none if unset). */
  readonly storyIllustration = this.branding.loginStory ? (this.branding.loginStory.illustration ?? '') : LOGIN_DEFAULT_STORY_ILLUSTRATION;
  private readonly translate = inject(TranslateService);
  form!: FormGroup;
  loading = false;
  showTotp = false;
  hidePassword = true;
  googleLoading = false;

  constructor(
    private fb: FormBuilder,
    private auth: AuthService,
    private googleAuth: GoogleAuthService,
    private router: Router,
    private notify: NotificationService,
  ) {}

  ngOnInit(): void {
    if (this.auth.isAuthenticated()) {
      this.router.navigate(['/today']);
      return;
    }
    this.form = this.fb.group({
      email:      ['', [Validators.required]],
      password:   ['', [Validators.required, Validators.minLength(13)]],
      totp_code:  [''],
    });
  }

  onSubmit(): void {
    if (this.form.invalid || this.loading) {
      this.form.markAllAsTouched();
      return;
    }
    if (this.showTotp && !this.form.value.totp_code) {
      this.notify.error(this.translate.instant('login.messages.totpRequired'));
      return;
    }
    this.loading = true;
    const { email, password, totp_code } = this.form.value;
    const credentials: any = { email, password };
    if (this.showTotp && totp_code) credentials.totpCode = totp_code;
    this.auth.login(credentials).subscribe({
      next: (data: any) => {
        this.loading = false;
        if (data.mfaRequired) {
          this.showTotp = true;
          this.notify.error(data.message || this.translate.instant('login.messages.mfaRequired'));
          return;
        }
        if (data.forcePasswordChange) {
          // A forced, mandatory change (vs. voluntarily opening it from the avatar menu) hides
          // the nav sidebar so the user can't navigate away before completing it -- see Layout.
          this.router.navigate(['/change-password'], { queryParams: { reason: 'forced' } });
        } else {
          this.router.navigate(['/today']);
        }
      },
      error: (err: any) => {
        this.loading = false;
        this.notify.error(this.failureMessage(err, 'login.messages.loginFailed'));
      },
    });
  }
  goToForgotPassword(): void {
    this.router.navigate(['/auth/forgot-password']);
  }

  async signInWithGoogle(): Promise<void> {
    if (this.googleLoading) return;
    this.googleLoading = true;
    try {
      const idToken = await this.googleAuth.signIn();
      this.auth.loginWithGoogle(idToken).subscribe({
        next: () => {
          this.googleLoading = false;
          this.router.navigate(['/today']);
        },
        error: (err: any) => {
          this.googleLoading = false;
          this.notify.error(this.failureMessage(err, 'login.messages.googleFailed'));
        },
      });
    } catch (err: any) {
      this.googleLoading = false;
      this.notify.error(err?.message ?? this.translate.instant('login.messages.googleFailed'));
    }
  }

  /** A refusal UAM marks with a known code (e.g. FRANCHISE_INACTIVE) in the user's language; otherwise the server's text or the fallback. */
  private failureMessage(err: unknown, fallbackKey: string): string {
    const key = loginErrorKey(err);
    return key ? this.translate.instant(key) : apiErrorMessage(err, this.translate.instant(fallbackKey));
  }

  get emailCtrl() { return this.form.get('email'); }
  get passwordCtrl() { return this.form.get('password'); }
}
