import { ChangeDetectorRef, Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, Validators } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { ROU_PHONE_DEFAULT_COUNTRY, ROU_PHONE_FALLBACK_COUNTRY, rouPhoneValidator, rouReadSetting } from 'rou-shared-lib';
import { Subscription, timer } from 'rxjs';
import { finalize, map, take } from 'rxjs/operators';
import {
  CHANGE_PASSWORD_PATH,
  HOME_PATH,
  LOGIN_FAILED_MESSAGE_KEY,
  LOGOUT_REASON_MESSAGE_KEYS,
  LOGOUT_REASON_PARAM,
  LogoutReason,
  MIN_PASSWORD_LENGTH,
  OTP_CODE_LENGTH,
  OTP_CODE_PATTERN,
  LoginMode,
  SignInChannel,
} from '../../core/constants/auth.constants';
import { LoginOutcome } from '../../core/models/auth.models';
import { AuthService } from '../../core/services/auth.service';
import { BrandingService } from '../../core/services/branding.service';
import { SelfRegistrationConfigService } from '../../core/services/self-registration-config.service';
import { DEFAULT_RESEND_SECONDS, LOGIN_I18N, LoginNotice, LoginStep, PHONE_LOGIN_ENABLED } from './login.constants';

/**
 * Member sign-in: a one-time code sent to an email address (or a phone number when {@link PHONE_LOGIN_ENABLED} is on), or the email
 * and password, then an authenticator code when the account has MFA. Mobile-number sign-in is switched off for now: its tab and
 * field are hidden, the code stays so it can be switched back on in one place.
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
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly translate = inject(TranslateService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly destroyRef = inject(DestroyRef);
  private readonly registrationConfig = inject(SelfRegistrationConfigService);

  readonly branding = inject(BrandingService).branding;
  readonly i18n = LOGIN_I18N;
  /** Country a phone number without a country code is read in (the app default). */
  private readonly defaultPhoneCountrySetting = inject(ROU_PHONE_DEFAULT_COUNTRY, { optional: true });
  /** The app's default phone country now (ISO alpha-2): a fixed value or one that follows the organization. */
  private get defaultPhoneCountry(): string {
    return rouReadSetting(this.defaultPhoneCountrySetting, ROU_PHONE_FALLBACK_COUNTRY);
  }
  /** Whether the mobile-number tab and field are offered (see {@link PHONE_LOGIN_ENABLED}). */
  phoneLoginEnabled = PHONE_LOGIN_ENABLED;
  readonly codeLength = OTP_CODE_LENGTH;
  readonly minPasswordLength = MIN_PASSWORD_LENGTH;
  /** Which password boxes currently show what was typed (the eye button). */
  readonly visible = { password: false, newPassword: false, confirmPassword: false };

  readonly form = this.fb.nonNullable.group({
    channel: this.fb.nonNullable.control<LoginMode>(PHONE_LOGIN_ENABLED ? 'phone' : 'email'),
    phone: ['', PHONE_LOGIN_ENABLED ? [Validators.required, rouPhoneValidator(this.defaultPhoneCountry)] : []],
    email: PHONE_LOGIN_ENABLED ? [''] : ['', [Validators.required, Validators.email]],
    password: [''],
    otp: [''],
    totpCode: [''],
    newPassword: [''],
    confirmPassword: [''],
  });

  /** True when the deployment lets visitors create an account (read from the server; false until it answers). */
  registrationOffered = false;

  step: LoginStep = 'destination';
  loading = false;
  /** Seconds until another code may be asked for; 0 when it may be asked for now. */
  resendIn = 0;
  notice: LoginNotice | null = null;
  /** Why the last attempt failed: UAM's own message (API data, shown as is) or a translated fallback. */
  errorMessage: string | null = null;

  private countdown?: Subscription;

  ngOnInit(): void {
    const reason = this.route.snapshot.queryParamMap.get(LOGOUT_REASON_PARAM);
    const key = reason ? LOGOUT_REASON_MESSAGE_KEYS[reason as LogoutReason] : undefined;
    if (key) {
      this.notice = { key, tone: 'info' };
    }
    this.destroyRef.onDestroy(() => this.countdown?.unsubscribe());
    this.registrationConfig
      .features()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((features) => {
        this.registrationOffered = features.registrationEnabled;
        this.cdr.markForCheck();
      });
    this.form.controls.channel.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((channel) => this.applyChannel(channel));
  }

  get channel(): LoginMode {
    return this.form.controls.channel.value;
  }

  /** True on the email-and-password tab. */
  get passwordMode(): boolean {
    return this.channel === 'password';
  }

  /** The one-time-code channel: only meaningful when not signing in with a password. */
  private get codeChannel(): SignInChannel {
    return this.channel === 'phone' && this.phoneLoginEnabled ? 'phone' : 'email';
  }

  get passwordCtrl() {
    return this.form.controls.password;
  }

  /** The control holding the phone number or the email address, whichever channel is chosen. */
  get destinationCtrl() {
    return this.codeChannel === 'phone' && !this.passwordMode ? this.form.controls.phone : this.form.controls.email;
  }

  get otpCtrl() {
    return this.form.controls.otp;
  }

  get totpCtrl() {
    return this.form.controls.totpCode;
  }

  get newPasswordCtrl() {
    return this.form.controls.newPassword;
  }

  get confirmPasswordCtrl() {
    return this.form.controls.confirmPassword;
  }

  /** Shows or hides what was typed in one password box. */
  toggleVisible(field: 'password' | 'newPassword' | 'confirmPassword'): void {
    this.visible[field] = !this.visible[field];
  }

  /** True on either step of the forgot-password flow. */
  get resetting(): boolean {
    return this.step === 'resetEmail' || this.step === 'resetCode';
  }

  /** True when the two new-password fields differ (checked once both were typed). */
  get passwordsDiffer(): boolean {
    return this.confirmPasswordCtrl.value !== this.newPasswordCtrl.value;
  }

  /** Translation key of the heading for the current step. */
  get titleKey(): string {
    if (this.step === 'resetDone') return this.i18n.resetDoneTitle;
    if (this.resetting) return this.i18n.forgotTitle;
    return this.step === 'mfa' ? this.i18n.mfaTitle : this.step === 'otp' ? this.i18n.otpTitle : this.i18n.title;
  }

  /** Translation key of the text under the heading for the current step. */
  get descriptionKey(): string {
    if (this.step === 'resetDone') return this.i18n.resetSuccess;
    if (this.step === 'resetEmail') return this.i18n.forgotEmailDescription;
    if (this.step === 'resetCode') return this.i18n.forgotCodeDescription;
    if (this.step === 'mfa') return this.i18n.mfaDescription;
    if (this.step === 'otp') return this.i18n.otpDescription;
    return this.passwordMode ? this.i18n.passwordSubtitle : this.i18n.subtitle;
  }

  /** Translation key of the submit button for the current step; `busy` picks the wording shown while the call runs. */
  submitKey(busy: boolean): string {
    if (this.step === 'resetEmail') return busy ? this.i18n.sending : this.i18n.sendCode;
    if (this.step === 'resetCode') return busy ? this.i18n.resettingPassword : this.i18n.resetPassword;
    if (this.step === 'destination') return this.passwordMode ? (busy ? this.i18n.signingIn : this.i18n.signIn) : (busy ? this.i18n.sending : this.i18n.sendCode);
    return busy ? this.i18n.verifying : this.i18n.verify;
  }

  setChannel(channel: LoginMode): void {
    if (channel === 'phone' && !this.phoneLoginEnabled) return;
    this.form.controls.channel.setValue(channel);
  }

  /** What pressing Enter or the main button does on the current step. */
  onSubmit(): void {
    if (this.step === 'resetEmail') {
      this.sendResetCode();
    } else if (this.step === 'resetCode') {
      this.submitReset();
    } else if (this.step === 'destination' && !this.passwordMode) {
      this.sendCode();
    } else {
      this.verify();
    }
  }

  /** "Forgot password?": asks for the account's email, then emails a code that also authorizes the new password. */
  startReset(): void {
    if (this.loading) return;
    this.errorMessage = null;
    this.notice = null;
    this.setStep('resetEmail');
  }

  /** Emails the reset code (first step, or again from the code step). */
  sendResetCode(): void {
    if (this.loading) return;
    const email = this.form.controls.email;
    if (email.invalid) {
      email.markAsTouched();
      return;
    }
    this.loading = true;
    this.errorMessage = null;
    this.auth
      .sendOtp('email', email.value.trim())
      .pipe(finalize(() => (this.loading = false)))
      .subscribe({
        next: (sent) => {
          this.setStep('resetCode');
          this.startCountdown(sent.resendAfterSeconds ?? DEFAULT_RESEND_SECONDS);
        },
        error: (err: unknown) => (this.errorMessage = this.failureMessage(err)),
      });
  }

  /** Sets the new password with the emailed code, then shows a confirmation with a button to sign in with it. */
  submitReset(): void {
    if (this.loading) return;
    const controls = [this.otpCtrl, this.newPasswordCtrl, this.confirmPasswordCtrl];
    if (controls.some((control) => control.invalid) || this.passwordsDiffer) {
      controls.forEach((control) => control.markAsTouched());
      return;
    }
    this.loading = true;
    this.errorMessage = null;
    this.auth
      .resetPassword(this.form.controls.email.value.trim(), this.otpCtrl.value, this.newPasswordCtrl.value)
      .pipe(finalize(() => (this.loading = false)))
      .subscribe({
        next: () => {
          this.countdown?.unsubscribe();
          this.resendIn = 0;
          this.notice = null;
          this.setStep('resetDone');
        },
        error: (err: unknown) => (this.errorMessage = this.failureMessage(err)),
      });
  }

  /** Leaves the forgot-password flow (or its confirmation) for the sign-in form; the email stays filled in. */
  cancelReset(): void {
    this.countdown?.unsubscribe();
    this.resendIn = 0;
    this.errorMessage = null;
    this.passwordCtrl.setValue('');
    this.setStep('destination');
  }

  /** Sends the code (first step, or again from the code step). */
  sendCode(): void {
    if (this.loading) return;
    if (this.destinationCtrl.invalid) {
      this.destinationCtrl.markAsTouched();
      return;
    }
    this.loading = true;
    this.errorMessage = null;
    this.notice = null;
    this.auth
      .sendOtp(this.codeChannel, this.destinationCtrl.value.trim())
      .pipe(finalize(() => (this.loading = false)))
      .subscribe({
        next: (sent) => {
          this.setStep('otp');
          this.startCountdown(sent.resendAfterSeconds ?? DEFAULT_RESEND_SECONDS);
        },
        error: (err: unknown) => (this.errorMessage = this.failureMessage(err)),
      });
  }

  /** Verifies the code (and the authenticator code on the MFA step). */
  verify(): void {
    if (this.loading) return;
    if (this.passwordMode) {
      this.signInWithPassword();
      return;
    }
    const code = this.step === 'mfa' ? this.totpCtrl : this.otpCtrl;
    if (code.invalid) {
      code.markAsTouched();
      return;
    }
    this.loading = true;
    this.errorMessage = null;
    this.auth
      .verifyOtp(this.codeChannel, this.destinationCtrl.value.trim(), this.otpCtrl.value, this.step === 'mfa' ? this.totpCtrl.value : undefined)
      .pipe(finalize(() => (this.loading = false)))
      .subscribe({
        next: (outcome) => this.handle(outcome),
        error: (err: unknown) => (this.errorMessage = this.failureMessage(err)),
      });
  }

  /** Email and password sign-in (then the authenticator code on the MFA step, with the same email and password). */
  private signInWithPassword(): void {
    const email = this.form.controls.email;
    const password = this.passwordCtrl;
    const code = this.totpCtrl;
    if (this.step === 'mfa' ? code.invalid : email.invalid || password.invalid) {
      (this.step === 'mfa' ? code : email.invalid ? email : password).markAsTouched();
      return;
    }
    this.loading = true;
    this.errorMessage = null;
    this.auth
      .loginWithPassword(email.value.trim(), password.value, this.step === 'mfa' ? code.value : undefined)
      .pipe(finalize(() => (this.loading = false)))
      .subscribe({
        next: (outcome) => this.handle(outcome),
        error: (err: unknown) => (this.errorMessage = this.failureMessage(err)),
      });
  }

  /** Back to choosing where to send the code. */
  backToDestination(): void {
    this.countdown?.unsubscribe();
    this.resendIn = 0;
    this.errorMessage = null;
    this.passwordCtrl.setValue('');
    this.setStep('destination');
  }

  private handle(outcome: LoginOutcome): void {
    if (outcome.kind === 'mfaRequired') {
      this.setStep('mfa');
      return;
    }
    // A temporary password must be replaced before anything else: the change-password screen comes first.
    void this.router.navigateByUrl(outcome.user.mustChangePassword ? CHANGE_PASSWORD_PATH : HOME_PATH);
  }

  private applyChannel(channel: LoginMode): void {
    const phone = this.form.controls.phone;
    const email = this.form.controls.email;
    const password = this.passwordCtrl;
    phone.setValidators(channel === 'phone' ? [Validators.required, rouPhoneValidator(this.defaultPhoneCountry)] : []);
    email.setValidators(channel === 'email' || channel === 'password' ? [Validators.required, Validators.email] : []);
    password.setValidators(channel === 'password' ? [Validators.required] : []);
    password.setValue('');
    phone.updateValueAndValidity();
    email.updateValueAndValidity();
    password.updateValueAndValidity();
    this.errorMessage = null;
  }

  private setStep(step: LoginStep): void {
    this.step = step;
    const otp = this.otpCtrl;
    const totp = this.totpCtrl;
    const newPassword = this.newPasswordCtrl;
    const confirm = this.confirmPasswordCtrl;
    if (step !== 'mfa') totp.setValue('');
    if (step === 'destination' || step === 'resetEmail') otp.setValue('');
    if (step !== 'resetCode') {
      newPassword.setValue('');
      confirm.setValue('');
    }
    newPassword.setValidators(step === 'resetCode' ? [Validators.required, Validators.minLength(MIN_PASSWORD_LENGTH)] : []);
    confirm.setValidators(step === 'resetCode' ? [Validators.required] : []);
    newPassword.updateValueAndValidity();
    confirm.updateValueAndValidity();
    newPassword.markAsUntouched();
    confirm.markAsUntouched();
    otp.setValidators(step === 'otp' || step === 'resetCode' ? [Validators.required, Validators.pattern(OTP_CODE_PATTERN)] : []);
    totp.setValidators(step === 'mfa' ? [Validators.required, Validators.pattern(OTP_CODE_PATTERN)] : []);
    otp.updateValueAndValidity();
    totp.updateValueAndValidity();
    otp.markAsUntouched();
    totp.markAsUntouched();
  }

  private startCountdown(seconds: number): void {
    this.countdown?.unsubscribe();
    this.resendIn = seconds;
    this.countdown = timer(1000, 1000)
      .pipe(
        take(seconds),
        map((tick) => seconds - tick - 1),
      )
      .subscribe((left) => {
        this.resendIn = left;
        this.cdr.markForCheck();
      });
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
