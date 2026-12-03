import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FormGroupDirective } from '@angular/forms';
import { By } from '@angular/platform-browser';
import { Router } from '@angular/router';
import { of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { LoginOutcome } from '../../core/models/auth.models';
import { SelfRegistrationFeatures } from '../../core/models/self-registration.models';
import { AuthService } from '../../core/services/auth.service';
import { SelfRegistrationConfigService } from '../../core/services/self-registration-config.service';
import { createComponent, host, refresh, textOf } from '../../testing/component-test.utils';
import { RegisterVerify } from './register-verify';
import { RegisterService } from './register.service';

// The first render of a screen compiles Material and the shared library; allow for a slow machine.
vi.setConfig({ testTimeout: 30_000 });

const PROGRESS = { submissionId: 's1', email: 'asha@example.com', answers: { email: 'asha@example.com', fullName: 'Asha' } };
const features = (over: Partial<SelfRegistrationFeatures> = {}): SelfRegistrationFeatures => ({ registrationEnabled: true, passwordAtSignup: true, plansVisible: true, selfPurchase: false, ...over });
const SIGNED_IN: LoginOutcome = { kind: 'signedIn', user: { id: 'u', role: 'CUSTOMER', mustChangePassword: false } };

describe('RegisterVerify', () => {
  const register = { current: null as unknown, verifyEmailCode: vi.fn(), saveAnswers: vi.fn(), submit: vi.fn(), sendEmailCode: vi.fn(), reset: vi.fn() };
  const auth = { resetPassword: vi.fn(), loginWithPassword: vi.fn(), sendOtp: vi.fn() };
  const config = { features: vi.fn() };
  const navigateByUrl = vi.fn();
  const navigate = vi.fn();
  let fixture: ComponentFixture<RegisterVerify>;
  let screen: RegisterVerify;

  function open(): void {
    fixture = createComponent(RegisterVerify, {
      providers: [
        { provide: RegisterService, useValue: register },
        { provide: AuthService, useValue: auth },
        { provide: SelfRegistrationConfigService, useValue: config },
      ],
    });
    const router = TestBed.inject(Router);
    vi.spyOn(router, 'navigateByUrl').mockImplementation(navigateByUrl as never);
    vi.spyOn(router, 'navigate').mockImplementation(navigate as never);
    screen = fixture.componentInstance;
    refresh(fixture);
  }
  const submit = () => {
    fixture.debugElement.query(By.directive(FormGroupDirective)).injector.get(FormGroupDirective).onSubmit(new Event('submit'));
    refresh(fixture);
  };
  const error = (testId: string) => textOf(host(fixture).querySelector(`[data-testid="${testId}"]`));
  /** Goes through the first step with an approved submission so the password step is showing. */
  function reachPasswordStep(): void {
    register.submit.mockReturnValue(of({ id: 's1', status: 'APPROVED' }));
    screen.emailForm.setValue({ code: '123456' });
    submit();
    refresh(fixture);
  }

  beforeEach(() => {
    TestBed.resetTestingModule();
    for (const m of [...Object.values(register).filter((v) => typeof v === 'function'), ...Object.values(auth), config.features, navigateByUrl, navigate] as ReturnType<typeof vi.fn>[]) m.mockReset();
    register.current = PROGRESS;
    register.verifyEmailCode.mockReturnValue(of('T0K'));
    register.saveAnswers.mockReturnValue(of({ id: 's1', status: 'IN_PROGRESS' }));
    register.submit.mockReturnValue(of({ id: 's1', status: 'APPROVED' }));
    register.sendEmailCode.mockReturnValue(of(45));
    auth.resetPassword.mockReturnValue(of(undefined));
    auth.loginWithPassword.mockReturnValue(of(SIGNED_IN));
    auth.sendOtp.mockReturnValue(of({}));
    config.features.mockReturnValue(of(features()));
  });
  afterEach(() => vi.restoreAllMocks());

  it('sends a visitor who has not filled in the form back to it', () => {
    register.current = null;
    open();
    expect(navigateByUrl).toHaveBeenCalledWith('/register');
  });

  it('asks for the emailed code first, naming the address, with the resend wait running', () => {
    open();
    expect(screen.phase).toBe('email');
    expect(textOf(host(fixture).querySelector('.login-heading p:last-child'))).toContain('asha@example.com');
    expect(textOf(host(fixture).querySelector('[data-testid="register-step"]'))).toBe('Step 2 of 2');
    expect(screen.resendIn).toBe(30);
    expect(host(fixture).querySelector<HTMLButtonElement>('[data-testid="verify-resend"]')?.disabled).toBe(true);
  });

  it('does not call anything until the code looks right', () => {
    open();
    screen.emailForm.setValue({ code: '12' });
    submit();
    expect(register.verifyEmailCode).not.toHaveBeenCalled();
    expect(error('verify-code-error')).toContain('6-digit');
  });

  it('proves the email, stores the answers with the proof, submits, and moves to choosing a password', () => {
    open();
    reachPasswordStep();

    expect(register.verifyEmailCode).toHaveBeenCalledWith('asha@example.com', '123456');
    expect(register.saveAnswers).toHaveBeenCalledWith('s1', { email: 'asha@example.com', fullName: 'Asha', emailVerificationToken: 'T0K' });
    expect(register.submit).toHaveBeenCalledWith('s1');
    expect(screen.phase).toBe('password');
    expect(host(fixture).querySelector('[data-testid="set-password-form"]')).not.toBeNull();
    expect(host(fixture).querySelector('[data-testid="verify-email-form"]')).toBeNull();
  });

  it('goes straight to the sign-in page when the deployment does not ask for a password at sign-up', () => {
    config.features.mockReturnValue(of(features({ passwordAtSignup: false })));
    open();
    screen.emailForm.setValue({ code: '123456' });
    submit();

    expect(register.reset).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith(['/register/done'], { queryParams: { outcome: 'signIn' } });
  });

  it('tells the member their details are being reviewed when the submission waits for a person', () => {
    register.submit.mockReturnValue(of({ id: 's1', status: 'UNDER_REVIEW' }));
    open();
    screen.emailForm.setValue({ code: '123456' });
    submit();

    expect(navigate).toHaveBeenCalledWith(['/register/done'], { queryParams: { outcome: 'review' } });
  });

  it('stays on the step and says why when the account could not be created or was refused', () => {
    open();
    register.submit.mockReturnValue(of({ id: 's1', status: 'ACCOUNT_CREATION_FAILED' }));
    screen.emailForm.setValue({ code: '123456' });
    submit();
    expect(error('verify-error')).toContain('Something went wrong');

    register.submit.mockReturnValue(of({ id: 's1', status: 'ACCOUNT_CREATION_FAILED', rejectionReason: 'Not eligible' }));
    submit();
    expect(error('verify-error')).toBe('Not eligible');
    expect(navigate).not.toHaveBeenCalled();
  });

  it('puts a rejection into plain sentences, offers "Change my details" as the main action and does not ask for the code again', () => {
    open();
    register.submit.mockReturnValue(of({ id: 's1', status: 'REJECTED', rejectionReason: 'Mobile Number: must be a valid phone number; Live selfie: is required; Home City: pick one' }));
    screen.emailForm.setValue({ code: '123456' });
    submit();

    const issues = error('verify-issues');
    expect(issues).toContain('Mobile Number is not a valid mobile number');
    expect(issues).toContain('+919876543210');
    expect(issues).toContain('Live selfie is required');
    expect(issues).toContain('Home City: pick one');
    const root = host(fixture);
    expect(root.querySelector('[data-testid="verify-fix-details"]')).not.toBeNull();
    expect(root.querySelector('[data-testid="verify-submit"]')).toBeNull();
    (root.querySelector('[data-testid="verify-fix-details"]') as HTMLButtonElement).click();
    expect(navigateByUrl).toHaveBeenCalledWith('/register');
    expect(navigate).not.toHaveBeenCalled();
  });

  it('words a date of birth, age and choice problem from the server in plain sentences', () => {
    open();
    register.submit.mockReturnValue(of({ id: 's1', status: 'REJECTED', rejectionReason:
      'Date of birth: must be in the past; Date of birth: means you are younger than the minimum age of 18 years; Gender: is not a valid choice; Height (cm): must be a whole number from 50 to 272 cm' }));
    screen.emailForm.setValue({ code: '123456' });
    submit();

    const issues = error('verify-issues');
    expect(issues).toContain('Date of birth must be a date in the past');
    expect(issues).toContain('You must be at least 18 years old to register');
    expect(issues).toContain('Gender has a choice that is not valid');
    expect(issues).toContain('Height (cm) must be a whole number from 50 to 272 cm');
  });

  it('shows a rejection that names no field exactly as the service sent it', () => {
    open();
    register.submit.mockReturnValue(of({ id: 's1', status: 'REJECTED', rejectionReason: 'Not eligible' }));
    screen.emailForm.setValue({ code: '123456' });
    submit();
    expect(error('verify-issues')).toContain('Not eligible');
  });

  it('falls back to the plain message when a rejection says nothing', () => {
    open();
    register.submit.mockReturnValue(of({ id: 's1', status: 'REJECTED', rejectionReason: null }));
    screen.emailForm.setValue({ code: '123456' });
    submit();
    expect(error('verify-error')).toContain('Something went wrong');
  });

  it('shows the translated message for a wrong or expired code and the service text for anything else', () => {
    open();
    screen.emailForm.setValue({ code: '123456' });
    register.verifyEmailCode.mockReturnValueOnce(throwError(() => ({ error: { errorCode: 'OTP_INVALID' } })));
    submit();
    expect(error('verify-error')).toContain('not correct');

    register.verifyEmailCode.mockReturnValueOnce(throwError(() => ({ error: { errorCode: 'OTP_EXPIRED' } })));
    submit();
    expect(error('verify-error')).toContain('expired');

    register.verifyEmailCode.mockReturnValueOnce(throwError(() => ({ error: { message: 'Custom text' } })));
    submit();
    expect(error('verify-error')).toBe('Custom text');
  });

  it('asks for another sign-up code only after the wait, and another password code once the account exists', async () => {
    open();
    screen.resendIn = 0;
    screen.resend();
    expect(register.sendEmailCode).toHaveBeenCalledWith('asha@example.com');
    expect(screen.resendIn).toBe(45);
    screen.resend();
    expect(register.sendEmailCode).toHaveBeenCalledTimes(1);

    reachPasswordStep();
    screen.resendIn = 0;
    screen.resend();
    expect(auth.sendOtp).toHaveBeenCalledWith('email', 'asha@example.com');
  });

  it('shows why a code could not be sent again', () => {
    open();
    screen.resendIn = 0;
    register.sendEmailCode.mockReturnValueOnce(throwError(() => ({ error: { errorCode: 'OTP_RATE_LIMITED' } })));
    screen.resend();
    refresh(fixture);
    expect(error('verify-error')).toContain('Too many attempts');
  });

  it('checks the code, the length and the match of the two passwords before calling', () => {
    open();
    reachPasswordStep();
    screen.passwordForm.setValue({ code: '12', newPassword: 'short', confirm: 'other' });
    submit();
    expect(auth.resetPassword).not.toHaveBeenCalled();
    expect(error('set-code-error')).toContain('6-digit');
    expect(error('set-password-error')).toContain('at least 8');

    screen.passwordForm.setValue({ code: '123456', newPassword: 'LongEnough#1', confirm: 'Different#1' });
    submit();
    expect(auth.resetPassword).not.toHaveBeenCalled();
    expect(error('set-confirm-error')).toContain('do not match');
    expect(screen.passwordsDiffer).toBe(true);
  });

  it('sets the password with the emailed code, signs the member in with it and opens the last page', () => {
    open();
    reachPasswordStep();
    screen.passwordForm.setValue({ code: '654321', newPassword: 'LongEnough#1', confirm: 'LongEnough#1' });
    submit();

    expect(auth.resetPassword).toHaveBeenCalledWith('asha@example.com', '654321', 'LongEnough#1');
    expect(auth.loginWithPassword).toHaveBeenCalledWith('asha@example.com', 'LongEnough#1');
    expect(register.reset).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith(['/register/done'], { queryParams: { outcome: 'ready' } });
  });

  it('sends a member whose account asks for a second factor to the sign-in page', () => {
    auth.loginWithPassword.mockReturnValue(of({ kind: 'mfaRequired' } satisfies LoginOutcome));
    open();
    reachPasswordStep();
    screen.passwordForm.setValue({ code: '654321', newPassword: 'LongEnough#1', confirm: 'LongEnough#1' });
    submit();

    expect(navigateByUrl).toHaveBeenCalledWith('/login');
  });

  it('keeps the member on the step with the reason when the code or the password is refused', () => {
    open();
    reachPasswordStep();
    screen.passwordForm.setValue({ code: '654321', newPassword: 'LongEnough#1', confirm: 'LongEnough#1' });
    auth.resetPassword.mockReturnValueOnce(throwError(() => ({ error: { detail: 'Invalid or expired OTP', message: 'Invalid or expired OTP' } })));
    submit();

    expect(error('set-error')).toBe('Invalid or expired OTP');
    expect(auth.loginWithPassword).not.toHaveBeenCalled();
    expect(navigate).not.toHaveBeenCalled();
  });

  it('shows and hides what was typed in a password box, and goes back to change the details', () => {
    open();
    reachPasswordStep();
    expect(screen.visible.newPassword).toBe(false);
    screen.toggleVisible('newPassword');
    screen.toggleVisible('confirm');
    expect(screen.visible).toEqual({ newPassword: true, confirm: true });

    screen.changeEmail();
    expect(navigateByUrl).toHaveBeenCalledWith('/register');
  });
});
