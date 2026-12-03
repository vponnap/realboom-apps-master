import { ChangeDetectorRef, Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { Subscription, timer } from 'rxjs';
import { finalize, map, switchMap, take } from 'rxjs/operators';
import { LOGIN_PATH, MIN_PASSWORD_LENGTH, OTP_CODE_LENGTH, OTP_CODE_PATTERN } from '../../core/constants/auth.constants';
import { AuthService } from '../../core/services/auth.service';
import { BrandingService } from '../../core/services/branding.service';
import { SelfRegistrationConfigService } from '../../core/services/self-registration-config.service';
import {
  ANSWER_KEYS,
  OUTCOME_PARAM,
  PHONE_EXAMPLE,
  REGISTER_ERROR_FALLBACK_KEY,
  REGISTER_ERROR_KEYS,
  REGISTER_I18N,
  REGISTER_PATHS,
  REGISTER_RESEND_SECONDS,
  RegisterOutcome,
  SUBMISSION_APPROVED,
  SUBMISSION_FAILED,
  SUBMISSION_REJECTED,
} from './register.constants';
import { describeIssue, errorCodeOf, errorTextOf, parseRejection } from './register.helpers';
import { RegisterService } from './register.service';

/** The two things this screen asks for, one after the other: the code that proves the email, then the code and the new password. */
export type VerifyPhase = 'email' | 'password';

/**
 * "Create account", step 2 of 2. First the code emailed to the member proves the address and the sign-up is submitted. When the
 * account is ready the platform emails a second code, and the member uses it here to choose their own password and is signed in.
 * No password is ever shown, sent or stored by this app beyond that one request.
 */
@Component({
  selector: 'app-register-verify',
  templateUrl: './register-verify.html',
  styleUrls: ['../login/login.scss', './register.scss'],
  standalone: false,
})
export class RegisterVerify implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly register = inject(RegisterService);
  private readonly auth = inject(AuthService);
  private readonly config = inject(SelfRegistrationConfigService);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly destroyRef = inject(DestroyRef);
  private countdown?: Subscription;

  readonly branding = inject(BrandingService).branding;
  readonly i18n = REGISTER_I18N;
  readonly codeLength = OTP_CODE_LENGTH;
  readonly minPasswordLength = MIN_PASSWORD_LENGTH;

  readonly emailForm = this.fb.nonNullable.group({
    code: ['', [Validators.required, Validators.pattern(OTP_CODE_PATTERN)]],
  });

  readonly passwordForm = this.fb.nonNullable.group({
    code: ['', [Validators.required, Validators.pattern(OTP_CODE_PATTERN)]],
    newPassword: ['', [Validators.required, Validators.minLength(MIN_PASSWORD_LENGTH)]],
    confirm: ['', [Validators.required]],
  });

  phase: VerifyPhase = 'email';
  email = '';
  loading = false;
  resendIn = 0;
  errorMessage: string | null = null;
  /** What the server found wrong with the details, one readable line each; the member fixes them on step 1. */
  issues: string[] = [];
  readonly visible = { newPassword: false, confirm: false };

  constructor() {
    this.destroyRef.onDestroy(() => this.countdown?.unsubscribe());
  }

  ngOnInit(): void {
    const progress = this.register.current;
    if (!progress) {
      void this.router.navigateByUrl(REGISTER_PATHS.form);
      return;
    }
    this.email = progress.email;
    this.startCountdown(REGISTER_RESEND_SECONDS);
  }

  get passwordsDiffer(): boolean {
    return this.passwordForm.controls.confirm.value !== this.passwordForm.controls.newPassword.value;
  }

  toggleVisible(field: keyof typeof this.visible): void {
    this.visible[field] = !this.visible[field];
  }

  /** Back to the form to change the email (the sign-up already opened is kept and updated). */
  changeEmail(): void {
    void this.router.navigateByUrl(REGISTER_PATHS.form);
  }

  /** Asks for another code: the sign-up code while proving the email, the password code afterwards. */
  resend(): void {
    if (this.loading || this.resendIn > 0) return;
    this.loading = true;
    this.errorMessage = null;
    const request$ = this.phase === 'email' ? this.register.sendEmailCode(this.email) : this.auth.sendOtp('email', this.email).pipe(map(() => null));
    request$
      .pipe(
        finalize(() => this.finishCall()),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: (seconds) => this.startCountdown(seconds ?? REGISTER_RESEND_SECONDS),
        error: (error: unknown) => (this.errorMessage = this.messageFor(error)),
      });
  }

  /** Step A: the code proves the email; the answers go to the server with the proof and the sign-up is submitted. */
  verifyEmail(): void {
    const progress = this.register.current;
    if (this.loading || !progress) return;
    if (this.emailForm.invalid) {
      this.emailForm.markAllAsTouched();
      return;
    }
    this.loading = true;
    this.errorMessage = null;
    this.issues = [];
    this.register
      .verifyEmailCode(this.email, this.emailForm.controls.code.value)
      .pipe(
        switchMap((token) => this.register.saveAnswers(progress.submissionId, { ...progress.answers, [ANSWER_KEYS.verificationToken]: token })),
        switchMap(() => this.register.submit(progress.submissionId)),
        switchMap((submission) => this.config.features().pipe(map((features) => ({ submission, features })))),
        finalize(() => this.finishCall()),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: ({ submission, features }) => {
          if (submission.status === SUBMISSION_APPROVED) {
            if (features.passwordAtSignup) {
              this.phase = 'password';
              this.errorMessage = null;
              this.startCountdown(REGISTER_RESEND_SECONDS);
            } else {
              this.finish('signIn');
            }
          } else if (submission.status === SUBMISSION_REJECTED) {
            this.showRejection(submission.rejectionReason);
          } else if (submission.status === SUBMISSION_FAILED) {
            this.errorMessage = submission.rejectionReason || this.translate.instant(REGISTER_ERROR_FALLBACK_KEY);
          } else {
            this.finish('review');
          }
        },
        error: (error: unknown) => (this.errorMessage = this.messageFor(error)),
      });
  }

  /** Step B: the emailed code and the new password; the member is then signed in with it. */
  savePassword(): void {
    if (this.loading) return;
    const { code, newPassword, confirm } = this.passwordForm.controls;
    if (this.passwordForm.invalid || this.passwordsDiffer) {
      [code, newPassword, confirm].forEach((control) => control.markAsTouched());
      return;
    }
    this.loading = true;
    this.errorMessage = null;
    this.auth
      .resetPassword(this.email, code.value, newPassword.value)
      .pipe(
        switchMap(() => this.auth.loginWithPassword(this.email, newPassword.value)),
        finalize(() => this.finishCall()),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: (outcome) => {
          if (outcome.kind === 'signedIn') this.finish('ready');
          else void this.router.navigateByUrl(LOGIN_PATH);
        },
        error: (error: unknown) => (this.errorMessage = this.messageFor(error)),
      });
  }

  /** Puts the server's reasons into words; with none to read, the plain fallback is shown. */
  private showRejection(reason: string | null | undefined): void {
    this.issues = parseRejection(reason).map((issue) => {
      if (!issue.field) return issue.rule; // a reason without a field is API data: shown as sent
      const { key, params } = describeIssue(issue, PHONE_EXAMPLE);
      return this.translate.instant(key, params);
    });
    if (this.issues.length === 0) this.errorMessage = this.translate.instant(REGISTER_ERROR_FALLBACK_KEY);
  }

  private finish(outcome: RegisterOutcome): void {
    this.register.reset();
    void this.router.navigate([REGISTER_PATHS.done], { queryParams: { [OUTCOME_PARAM]: outcome } });
  }

  private finishCall(): void {
    this.loading = false;
    this.cdr.markForCheck();
  }

  private startCountdown(seconds: number): void {
    this.countdown?.unsubscribe();
    this.resendIn = seconds;
    this.countdown = timer(1000, 1000)
      .pipe(take(seconds), map((tick) => seconds - tick - 1))
      .subscribe((left) => {
        this.resendIn = left;
        this.cdr.markForCheck();
      });
  }

  private messageFor(error: unknown): string {
    const code = errorCodeOf(error);
    if (code && REGISTER_ERROR_KEYS[code]) return this.translate.instant(REGISTER_ERROR_KEYS[code]);
    return errorTextOf(error) ?? this.translate.instant(REGISTER_ERROR_FALLBACK_KEY);
  }
}
