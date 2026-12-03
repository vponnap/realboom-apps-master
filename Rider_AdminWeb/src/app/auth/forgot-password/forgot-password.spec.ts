import { TestBed } from '@angular/core/testing';
import { FormBuilder } from '@angular/forms';
import { Router } from '@angular/router';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { ApiService } from '../../shared/services/api-service';
import { NotificationService } from '../../shared/services/notification-service';
import { ForgotPassword } from './forgot-password';

describe('ForgotPassword', () => {
  const api = { post: vi.fn() };
  const router = { navigate: vi.fn() };
  const notify = { success: vi.fn(), error: vi.fn() };

  beforeEach(() => {
    vi.useFakeTimers();
    api.post.mockReset();
    router.navigate.mockReset();
    notify.success.mockReset();
    notify.error.mockReset();
    TestBed.configureTestingModule({ imports: [TranslateModule.forRoot()] });
  });
  afterEach(() => vi.useRealTimers());

  function create(): ForgotPassword {
    return new ForgotPassword(
      new FormBuilder(),
      api as unknown as ApiService,
      router as unknown as Router,
      notify as unknown as NotificationService,
      TestBed.inject(TranslateService),
    );
  }

  const sendOk = (c: ForgotPassword) => {
    api.post.mockReturnValueOnce(of({}));
    c.emailForm.patchValue({ email: 'a@b.com' });
    c.sendOtp();
  };

  it('does not send an otp for an invalid email or while loading', () => {
    const c = create();
    c.sendOtp();
    expect(api.post).not.toHaveBeenCalled();
    expect(c.emailCtrl?.touched).toBe(true);
    c.emailForm.patchValue({ email: 'a@b.com' });
    c.loading = true;
    c.sendOtp();
    expect(api.post).not.toHaveBeenCalled();
  });

  it('sends the otp, moves to the reset step and runs a 60 second cooldown', () => {
    const c = create();
    sendOk(c);
    expect(api.post).toHaveBeenCalledWith('/auth/forgot-password', { email: 'a@b.com' });
    expect(c.step).toBe('reset');
    expect(c.sentEmail).toBe('a@b.com');
    expect(notify.success).toHaveBeenCalledWith('auth.forgotPassword.messages.otpSent');
    expect(c.otpCooldown).toBe(60);
    vi.advanceTimersByTime(3000);
    expect(c.otpCooldown).toBe(57);
    vi.advanceTimersByTime(60_000);
    expect(c.otpCooldown).toBe(0);
  });

  it('restarts the cooldown when an otp is sent again', () => {
    const c = create();
    sendOk(c);
    vi.advanceTimersByTime(10_000);
    sendOk(c);
    expect(c.otpCooldown).toBe(60);
    vi.advanceTimersByTime(1000);
    expect(c.otpCooldown).toBe(59);
  });

  it.each([
    [{ error: { detail: 'unknown email' } }, 'unknown email'],
    [{ error: { message: 'throttled' } }, 'throttled'],
    [{}, 'auth.forgotPassword.messages.otpFailed'],
  ])('reports an otp failure %j', (err, expected) => {
    api.post.mockReturnValue(throwError(() => err));
    const c = create();
    c.emailForm.patchValue({ email: 'a@b.com' });
    c.sendOtp();
    expect(notify.error).toHaveBeenCalledWith(expected);
    expect(c.loading).toBe(false);
    expect(c.step).toBe('email');
  });

  const fillReset = (c: ForgotPassword, cp = 'Abcdefghijkl1!') =>
    c.resetForm.patchValue({ otp: '1234', new_password: 'Abcdefghijkl1!', confirm_password: cp });

  it('requires matching passwords and a valid otp', () => {
    const c = create();
    fillReset(c, 'other');
    expect(c.resetForm.errors).toEqual({ mismatch: true });
    c.resetPassword();
    expect(api.post).not.toHaveBeenCalled();
    expect(c.otpCtrl?.touched).toBe(true);
    fillReset(c);
    expect(c.resetForm.valid).toBe(true);
    expect(c.newPasswordCtrl?.value).toBe('Abcdefghijkl1!');
    expect(c.confirmPasswordCtrl?.value).toBe('Abcdefghijkl1!');
    c.loading = true;
    c.resetPassword();
    expect(api.post).not.toHaveBeenCalled();
  });

  it('resets the password and returns to login', () => {
    const c = create();
    sendOk(c);
    api.post.mockReturnValueOnce(of({}));
    fillReset(c);
    c.resetPassword();
    expect(api.post).toHaveBeenLastCalledWith('/auth/reset-password', { email: 'a@b.com', otp: '1234', newPassword: 'Abcdefghijkl1!' });
    expect(notify.success).toHaveBeenLastCalledWith('auth.forgotPassword.messages.resetSuccess');
    expect(router.navigate).toHaveBeenCalledWith(['/auth/login']);
  });

  it.each([
    [{ error: { detail: 'bad otp' } }, 'bad otp'],
    [{ error: { message: 'expired' } }, 'expired'],
    [{}, 'auth.forgotPassword.messages.resetFailed'],
  ])('reports a reset failure %j', (err, expected) => {
    api.post.mockReturnValue(throwError(() => err));
    const c = create();
    fillReset(c);
    c.resetPassword();
    expect(notify.error).toHaveBeenCalledWith(expected);
    expect(c.loading).toBe(false);
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('resend is blocked during the cooldown and goes back to the email step after it', () => {
    const c = create();
    sendOk(c);
    c.resendOtp();
    expect(c.step).toBe('reset');
    vi.advanceTimersByTime(61_000);
    fillReset(c);
    c.resendOtp();
    expect(c.step).toBe('email');
    expect(c.otpCtrl?.value).toBeNull();
  });

  it('rates password strength and clears the timer on destroy', () => {
    const c = create();
    expect(c.passwordStrength).toBe('weak');
    c.resetForm.patchValue({ new_password: 'Abcdefghijklm' });
    expect(c.passwordStrength).toBe('medium');
    c.resetForm.patchValue({ new_password: 'Abcdefghijkl1' });
    expect(c.passwordStrength).toBe('strong');
    sendOk(c);
    c.ngOnDestroy();
    vi.advanceTimersByTime(5000);
    expect(c.otpCooldown).toBe(60);
  });
});
