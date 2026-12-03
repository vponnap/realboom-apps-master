import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FormGroupDirective } from '@angular/forms';
import { By } from '@angular/platform-browser';
import { ActivatedRoute, Router } from '@angular/router';
import { of, Subject, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { LoginOutcome } from '../../core/models/auth.models';
import { AuthService } from '../../core/services/auth.service';
import { SelfRegistrationConfigService } from '../../core/services/self-registration-config.service';
import { createComponent, host, refresh, textOf } from '../../testing/component-test.utils';
import { Login } from './login';

// The first render of a screen compiles Material and the shared library; allow for a slow machine.
vi.setConfig({ testTimeout: 30_000 });

const SIGNED_IN_USER = { id: 'u', role: 'CUSTOMER', mustChangePassword: false };

describe('Login', () => {
  const auth = { sendOtp: vi.fn(), verifyOtp: vi.fn(), loginWithPassword: vi.fn(), resetPassword: vi.fn() };
  const router = { navigateByUrl: vi.fn() };
  const registration = { features: vi.fn() };
  let query: Record<string, string>;
  let fixture: ComponentFixture<Login>;
  let login: Login;

  async function open(): Promise<void> {
    fixture = createComponent(Login, {
      providers: [
        { provide: AuthService, useValue: auth },
        { provide: SelfRegistrationConfigService, useValue: registration },
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: { get: (k: string) => query[k] ?? null } } } },
      ],
    });
    // The real router is replaced after creation so navigation can be observed.
    vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockImplementation(router.navigateByUrl as never);
    login = fixture.componentInstance;
    refresh(fixture);
  }

  /** Opens the screen with the (normally hidden) mobile-number sign-in switched on and its tab selected. */
  async function openWithPhone(): Promise<void> {
    await open();
    login.phoneLoginEnabled = true;
    login.setChannel('phone');
    refresh(fixture);
  }

  beforeEach(() => {
    vi.useFakeTimers();
    query = {};
    auth.sendOtp.mockReset();
    auth.verifyOtp.mockReset();
    auth.loginWithPassword.mockReset();
    auth.resetPassword.mockReset();
    router.navigateByUrl.mockReset();
    registration.features.mockReset();
    registration.features.mockReturnValue(of({ registrationEnabled: false, passwordAtSignup: true, plansVisible: true, selfPurchase: false }));
    TestBed.resetTestingModule();
  });
  afterEach(() => vi.useRealTimers());

  const submit = () => {
    fixture.debugElement.query(By.directive(FormGroupDirective)).injector.get(FormGroupDirective).onSubmit(new Event('submit'));
    refresh(fixture);
  };
  const errorText = () => textOf(host(fixture).querySelector('[data-testid="login-error"]'));

  it('starts on the email tab with only email and password offered while mobile-number sign-in is hidden', async () => {
    await open();
    const tabs = Array.from(host(fixture).querySelectorAll('.channel-btn')).map(textOf);
    expect(tabs).toHaveLength(2);
    expect(tabs.join(' ')).not.toMatch(/mobile|phone/i);
    expect(host(fixture).querySelector('rou-phone-number-input')).toBeNull();
    expect(login.channel).toBe('email');
    expect(login.step).toBe('destination');
    expect(host(fixture).querySelector('h2')?.textContent).toContain('Sign in');
  });

  it('offers Create account only when the deployment lets visitors register', async () => {
    await open();
    expect(login.registrationOffered).toBe(false);
    expect(host(fixture).querySelector('[data-testid="create-account"]')).toBeNull();

    TestBed.resetTestingModule();
    registration.features.mockReturnValue(of({ registrationEnabled: true, passwordAtSignup: true, plansVisible: true, selfPurchase: false }));
    await open();
    expect(login.registrationOffered).toBe(true);
    expect(host(fixture).querySelector('[data-testid="create-account-link"]')?.getAttribute('href')).toBe('/register');
  });

  it('hides Create account while the member is resetting a password or entering a code', async () => {
    registration.features.mockReturnValue(of({ registrationEnabled: true, passwordAtSignup: true, plansVisible: true, selfPurchase: false }));
    await open();
    login.startReset();
    refresh(fixture);
    expect(host(fixture).querySelector('[data-testid="create-account"]')).toBeNull();
  });

  it('ignores an attempt to switch to the hidden mobile-number tab', async () => {
    await open();
    login.setChannel('phone');
    expect(login.channel).toBe('email');
  });

  it('offers the mobile-number tab and field again when the sign-in is switched on', async () => {
    await openWithPhone();
    expect(Array.from(host(fixture).querySelectorAll('.channel-btn'))).toHaveLength(3);
    expect(host(fixture).querySelector('rou-phone-number-input')).not.toBeNull();
    expect(login.channel).toBe('phone');
  });

  it('explains why the member was signed out', async () => {
    query = { reason: 'idle' };
    await open();
    expect(textOf(host(fixture).querySelector('[data-testid="login-notice"]'))).toContain('inactivity');
  });

  it('shows no notice for an unknown or missing reason', async () => {
    query = { reason: 'whatever' };
    await open();
    expect(login.notice).toBeNull();
    expect(host(fixture).querySelector('[data-testid="login-notice"]')).toBeNull();
  });

  it('does not send a code for an invalid phone number and marks the field touched', async () => {
    await openWithPhone();
    login.form.controls.phone.setValue('123');
    login.sendCode();
    expect(auth.sendOtp).not.toHaveBeenCalled();
    expect(login.destinationCtrl.touched).toBe(true);
  });

  it('sends a code to a valid phone number, moves to the code step and counts down the resend', async () => {
    auth.sendOtp.mockReturnValue(of({ resendAfterSeconds: 3 }));
    await openWithPhone();
    login.form.controls.phone.setValue('+919876543210');
    login.sendCode();
    expect(auth.sendOtp).toHaveBeenCalledWith('phone', '+919876543210');
    expect(login.step).toBe('otp');
    expect(login.resendIn).toBe(3);
    refresh(fixture);
    vi.advanceTimersByTime(1000);
    expect(login.resendIn).toBe(2);
    vi.advanceTimersByTime(2000);
    expect(login.resendIn).toBe(0);
    refresh(fixture);
    expect(host(fixture).querySelector('#login-otp')).not.toBeNull();
  });

  it('uses the default resend delay when the server gives none', async () => {
    auth.sendOtp.mockReturnValue(of({}));
    await openWithPhone();
    login.form.controls.phone.setValue('+919876543210');
    login.sendCode();
    expect(login.resendIn).toBe(30);
  });

  it('shows the server\'s own message when sending the code fails', async () => {
    auth.sendOtp.mockReturnValue(throwError(() => ({ error: { message: 'Too many attempts' } })));
    await openWithPhone();
    login.form.controls.phone.setValue('+919876543210');
    login.sendCode();
    refresh(fixture);
    expect(errorText()).toContain('Too many attempts');
    expect(login.loading).toBe(false);
  });

  it('falls back to the detail text, then to a translated generic message', async () => {
    await openWithPhone();
    login.form.controls.phone.setValue('+919876543210');
    auth.sendOtp.mockReturnValueOnce(throwError(() => ({ error: { detail: 'Detail only' } })));
    login.sendCode();
    expect(login.errorMessage).toBe('Detail only');
    auth.sendOtp.mockReturnValueOnce(throwError(() => new Error('boom')));
    login.sendCode();
    expect(login.errorMessage).not.toBe('boom');
    expect(login.errorMessage).toBeTruthy();
    auth.sendOtp.mockReturnValueOnce(throwError(() => ({ error: 'plain string' })));
    login.sendCode();
    expect(login.errorMessage).not.toBe('plain string');
  });

  it('ignores a second send while one is in flight', async () => {
    const pending = new Subject<unknown>();
    auth.sendOtp.mockReturnValue(pending);
    await openWithPhone();
    login.form.controls.phone.setValue('+919876543210');
    login.sendCode();
    login.sendCode();
    expect(auth.sendOtp).toHaveBeenCalledTimes(1);
    expect(login.loading).toBe(true);
    pending.complete();
  });

  it('switches to email: validates the address and sends the code to it', async () => {
    auth.sendOtp.mockReturnValue(of({}));
    await open();
    login.setChannel('email');
    refresh(fixture);
    expect(host(fixture).querySelector('#login-email')).not.toBeNull();
    login.form.controls.email.setValue('nope');
    login.sendCode();
    expect(auth.sendOtp).not.toHaveBeenCalled();
    login.form.controls.email.setValue('asha@example.com');
    login.sendCode();
    expect(auth.sendOtp).toHaveBeenCalledWith('email', 'asha@example.com');
  });

  async function toOtpStep(): Promise<void> {
    auth.sendOtp.mockReturnValue(of({ resendAfterSeconds: 30 }));
    await openWithPhone();
    login.form.controls.phone.setValue('+919876543210');
    login.sendCode();
  }

  it('refuses a malformed code and signs in with a good one', async () => {
    await toOtpStep();
    auth.verifyOtp.mockReturnValue(of({ kind: 'signedIn', user: SIGNED_IN_USER } satisfies LoginOutcome));
    login.otpCtrl.setValue('12');
    login.verify();
    expect(auth.verifyOtp).not.toHaveBeenCalled();
    expect(login.otpCtrl.touched).toBe(true);
    login.otpCtrl.setValue('123456');
    login.verify();
    expect(auth.verifyOtp).toHaveBeenCalledWith('phone', '+919876543210', '123456', undefined);
    expect(router.navigateByUrl).toHaveBeenCalledWith('/home');
  });

  it('asks for the authenticator code when the account has MFA, then sends both codes', async () => {
    await toOtpStep();
    auth.verifyOtp.mockReturnValueOnce(of({ kind: 'mfaRequired' } satisfies LoginOutcome));
    login.otpCtrl.setValue('123456');
    login.verify();
    expect(login.step).toBe('mfa');
    refresh(fixture);
    expect(host(fixture).querySelector('#login-totp')).not.toBeNull();

    login.verify();
    expect(login.totpCtrl.touched).toBe(true);
    expect(auth.verifyOtp).toHaveBeenCalledTimes(1);

    auth.verifyOtp.mockReturnValueOnce(of({ kind: 'signedIn', user: SIGNED_IN_USER } satisfies LoginOutcome));
    login.totpCtrl.setValue('654321');
    login.verify();
    expect(auth.verifyOtp).toHaveBeenLastCalledWith('phone', '+919876543210', '123456', '654321');
    expect(router.navigateByUrl).toHaveBeenCalledWith('/home');
  });

  it('shows the failure when the code is wrong', async () => {
    await toOtpStep();
    auth.verifyOtp.mockReturnValue(throwError(() => ({ error: { message: 'Invalid or expired code' } })));
    login.otpCtrl.setValue('000000');
    login.verify();
    refresh(fixture);
    expect(errorText()).toContain('Invalid or expired code');
    expect(router.navigateByUrl).not.toHaveBeenCalled();
  });

  it('goes back to the destination step, clearing the code and the countdown', async () => {
    await toOtpStep();
    login.otpCtrl.setValue('123456');
    login.backToDestination();
    expect(login.step).toBe('destination');
    expect(login.otpCtrl.value).toBe('');
    expect(login.resendIn).toBe(0);
  });

  it('resend is disabled during the countdown', async () => {
    await toOtpStep();
    refresh(fixture);
    const resend = host(fixture).querySelector('.resend-button') as HTMLButtonElement;
    expect(resend.disabled).toBe(true);
    expect(textOf(resend)).toContain('30');
    vi.advanceTimersByTime(30_000);
    refresh(fixture);
    expect(resend.disabled).toBe(false);
  });

  describe('password sign-in', () => {
    async function openPassword(): Promise<void> {
      await open();
      login.setChannel('password');
      refresh(fixture);
    }

    it('shows the email and password fields and validates them before calling', async () => {
      await openPassword();
      expect(login.passwordMode).toBe(true);
      expect(host(fixture).querySelector('#login-password')).not.toBeNull();
      login.verify();
      expect(auth.loginWithPassword).not.toHaveBeenCalled();
      expect(login.form.controls.email.touched).toBe(true);
      login.form.controls.email.setValue('a@b.com');
      login.verify();
      expect(login.passwordCtrl.touched).toBe(true);
      expect(auth.loginWithPassword).not.toHaveBeenCalled();
    });

    it('signs in and goes home', async () => {
      auth.loginWithPassword.mockReturnValue(of({ kind: 'signedIn', user: SIGNED_IN_USER } satisfies LoginOutcome));
      await openPassword();
      login.form.controls.email.setValue('a@b.com');
      login.passwordCtrl.setValue('secret');
      const verify = vi.spyOn(login, 'verify');
      submit();
      expect(verify).toHaveBeenCalled();
      expect(auth.loginWithPassword).toHaveBeenCalledWith('a@b.com', 'secret', undefined);
      expect(router.navigateByUrl).toHaveBeenCalledWith('/home');
    });

    it('asks for the authenticator code, then resubmits with it', async () => {
      auth.loginWithPassword.mockReturnValueOnce(of({ kind: 'mfaRequired' } satisfies LoginOutcome));
      await openPassword();
      login.form.controls.email.setValue('a@b.com');
      login.passwordCtrl.setValue('secret');
      login.verify();
      expect(login.step).toBe('mfa');
      login.verify();
      expect(login.totpCtrl.touched).toBe(true);
      auth.loginWithPassword.mockReturnValueOnce(of({ kind: 'signedIn', user: SIGNED_IN_USER } satisfies LoginOutcome));
      login.totpCtrl.setValue('123456');
      login.verify();
      expect(auth.loginWithPassword).toHaveBeenLastCalledWith('a@b.com', 'secret', '123456');
    });

    it('shows a rejected password and clears it when going back', async () => {
      auth.loginWithPassword.mockReturnValue(throwError(() => ({ error: { message: 'Bad credentials' } })));
      await openPassword();
      login.form.controls.email.setValue('a@b.com');
      login.passwordCtrl.setValue('wrong');
      login.verify();
      expect(login.errorMessage).toBe('Bad credentials');
      login.backToDestination();
      expect(login.passwordCtrl.value).toBe('');
      expect(login.errorMessage).toBeNull();
    });

    it('does nothing while loading', async () => {
      const pending = new Subject<LoginOutcome>();
      auth.loginWithPassword.mockReturnValue(pending);
      await openPassword();
      login.form.controls.email.setValue('a@b.com');
      login.passwordCtrl.setValue('secret');
      login.verify();
      login.verify();
      expect(auth.loginWithPassword).toHaveBeenCalledTimes(1);
      pending.complete();
    });
  });

  describe('forgot password', () => {
    async function openReset(): Promise<void> {
      await open();
      login.setChannel('password');
      refresh(fixture);
      host(fixture).querySelector<HTMLButtonElement>('[data-testid="forgot-password"]')!.click();
      refresh(fixture);
    }

    async function toCodeStep(): Promise<void> {
      auth.sendOtp.mockReturnValue(of({ resendAfterSeconds: 30 }));
      await openReset();
      login.form.controls.email.setValue('asha@example.com');
      login.sendResetCode();
      refresh(fixture);
    }

    it('offers the link on the password tab and opens the email step', async () => {
      await openReset();
      expect(login.step).toBe('resetEmail');
      expect(host(fixture).querySelector('#reset-email')).not.toBeNull();
      expect(host(fixture).querySelector('h2')?.textContent).toContain('Reset your password');
    });

    it('does not offer the link on the other tabs', async () => {
      await open();
      expect(host(fixture).querySelector('[data-testid="forgot-password"]')).toBeNull();
    });

    it('refuses an invalid email and does not send a code', async () => {
      await openReset();
      login.sendResetCode();
      expect(auth.sendOtp).not.toHaveBeenCalled();
      expect(login.form.controls.email.touched).toBe(true);
    });

    it('emails a code to the address and moves to the code step with the countdown', async () => {
      await toCodeStep();
      expect(auth.sendOtp).toHaveBeenCalledWith('email', 'asha@example.com');
      expect(login.step).toBe('resetCode');
      expect(login.resendIn).toBe(30);
      expect(host(fixture).querySelector('#reset-new-password')).not.toBeNull();
      expect(host(fixture).querySelector('#reset-confirm-password')).not.toBeNull();
    });

    it('shows the server message when the code cannot be sent', async () => {
      auth.sendOtp.mockReturnValue(throwError(() => ({ error: { message: 'No registered account found for this email.' } })));
      await openReset();
      login.form.controls.email.setValue('nobody@example.com');
      login.sendResetCode();
      refresh(fixture);
      expect(login.step).toBe('resetEmail');
      expect(errorText()).toContain('No registered account found for this email.');
    });

    it('checks the code, the length of the new password and that both passwords match before calling', async () => {
      await toCodeStep();
      login.submitReset();
      expect(auth.resetPassword).not.toHaveBeenCalled();
      login.otpCtrl.setValue('123456');
      login.newPasswordCtrl.setValue('short');
      login.confirmPasswordCtrl.setValue('short');
      login.submitReset();
      expect(auth.resetPassword).not.toHaveBeenCalled();
      login.newPasswordCtrl.setValue('LongEnough#1');
      login.confirmPasswordCtrl.setValue('Different#2');
      expect(login.passwordsDiffer).toBe(true);
      login.submitReset();
      expect(auth.resetPassword).not.toHaveBeenCalled();
    });

    it('sets the new password and shows a confirmation, then the sign-in button returns to the password tab with the email kept', async () => {
      auth.resetPassword.mockReturnValue(of(undefined));
      await toCodeStep();
      login.otpCtrl.setValue('123456');
      login.newPasswordCtrl.setValue('LongEnough#1');
      login.confirmPasswordCtrl.setValue('LongEnough#1');
      submit();
      expect(auth.resetPassword).toHaveBeenCalledWith('asha@example.com', '123456', 'LongEnough#1');
      expect(login.step).toBe('resetDone');
      expect(login.titleKey).toBe('customerApp.login.forgot.successTitle');
      expect(login.descriptionKey).toBe('customerApp.login.forgot.success');
      expect(login.newPasswordCtrl.value).toBe('');
      expect(host(fixture).querySelector('[data-testid="reset-done"]')).not.toBeNull();
      expect(host(fixture).querySelector('form')).toBeNull();

      host(fixture).querySelector<HTMLButtonElement>('[data-testid="reset-done-sign-in"]')!.click();
      refresh(fixture);
      expect(login.step).toBe('destination');
      expect(login.passwordMode).toBe(true);
      expect(login.form.controls.email.value).toBe('asha@example.com');
      expect(host(fixture).querySelector('[data-testid="reset-done"]')).toBeNull();
    });

    it('shows UAM\'s reason when the code is wrong or expired and stays on the step', async () => {
      auth.resetPassword.mockReturnValue(throwError(() => ({ error: { message: 'Invalid or expired OTP.' } })));
      await toCodeStep();
      login.otpCtrl.setValue('123456');
      login.newPasswordCtrl.setValue('LongEnough#1');
      login.confirmPasswordCtrl.setValue('LongEnough#1');
      login.submitReset();
      refresh(fixture);
      expect(login.step).toBe('resetCode');
      expect(errorText()).toContain('Invalid or expired OTP.');
    });

    it('resends the code from the code step while the account email stays the same', async () => {
      await toCodeStep();
      vi.advanceTimersByTime(30_000);
      refresh(fixture);
      host(fixture).querySelector<HTMLButtonElement>('.resend-button')!.click();
      expect(auth.sendOtp).toHaveBeenCalledTimes(2);
      expect(auth.sendOtp).toHaveBeenLastCalledWith('email', 'asha@example.com');
    });

    it('goes back to sign in without changing anything', async () => {
      await toCodeStep();
      host(fixture).querySelector<HTMLButtonElement>('[data-testid="back-to-sign-in"]')!.click();
      refresh(fixture);
      expect(login.step).toBe('destination');
      expect(auth.resetPassword).not.toHaveBeenCalled();
    });

    it('ignores the link while a request is running', async () => {
      await open();
      login.setChannel('password');
      login.loading = true;
      login.startReset();
      expect(login.step).toBe('destination');
    });
  });

  describe('show and hide password', () => {
    it('toggles the typed password on the password tab', async () => {
      await open();
      login.setChannel('password');
      refresh(fixture);
      const field = () => host(fixture).querySelector<HTMLInputElement>('#login-password')!;
      expect(field().type).toBe('password');
      host(fixture).querySelector<HTMLButtonElement>('[data-testid="toggle-password"]')!.click();
      refresh(fixture);
      expect(field().type).toBe('text');
      host(fixture).querySelector<HTMLButtonElement>('[data-testid="toggle-password"]')!.click();
      refresh(fixture);
      expect(field().type).toBe('password');
    });

    it('toggles both new-password boxes of the forgot-password step', async () => {
      auth.sendOtp.mockReturnValue(of({ resendAfterSeconds: 30 }));
      await open();
      login.setChannel('password');
      login.form.controls.email.setValue('asha@example.com');
      login.startReset();
      login.sendResetCode();
      refresh(fixture);
      host(fixture).querySelector<HTMLButtonElement>('[data-testid="toggle-new-password"]')!.click();
      host(fixture).querySelector<HTMLButtonElement>('[data-testid="toggle-confirm-password"]')!.click();
      refresh(fixture);
      expect(host(fixture).querySelector<HTMLInputElement>('#reset-new-password')!.type).toBe('text');
      expect(host(fixture).querySelector<HTMLInputElement>('#reset-confirm-password')!.type).toBe('text');
    });
  });

  it('sends a member who signed in with a temporary password to the change-password screen', async () => {
    auth.loginWithPassword.mockReturnValue(of({ kind: 'signedIn', user: { ...SIGNED_IN_USER, mustChangePassword: true } } satisfies LoginOutcome));
    await open();
    login.setChannel('password');
    login.form.controls.email.setValue('a@b.com');
    login.passwordCtrl.setValue('Temp#1234abcd');
    login.verify();
    expect(router.navigateByUrl).toHaveBeenCalledWith('/change-password');
  });

  it('links to the terms and the privacy policy', async () => {
    await open();
    const hrefs = Array.from(host(fixture).querySelectorAll('.consent a')).map((a) => a.getAttribute('routerLink'));
    expect(hrefs).toEqual(['/legal/terms', '/legal/privacy']);
  });
});
