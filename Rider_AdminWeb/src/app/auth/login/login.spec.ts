import { TestBed } from '@angular/core/testing';
import { FormBuilder } from '@angular/forms';
import { Router } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { AuthService } from '../../shared/services/auth-service';
import { NotificationService } from '../../shared/services/notification-service';
import { Login } from './login';

describe('Login', () => {
  const auth = { isAuthenticated: vi.fn(), login: vi.fn() };
  const router = { navigate: vi.fn() };
  const notify = { error: vi.fn() };

  beforeEach(() => {
    auth.isAuthenticated.mockReset().mockReturnValue(false);
    auth.login.mockReset();
    router.navigate.mockReset();
    notify.error.mockReset();
    TestBed.configureTestingModule({ imports: [TranslateModule.forRoot()] });
  });

  function create(): Login {
    return TestBed.runInInjectionContext(
      () => new Login(new FormBuilder(), auth as unknown as AuthService, router as unknown as Router, notify as unknown as NotificationService),
    );
  }

  const fill = (c: Login, over: Record<string, string> = {}) =>
    c.form.patchValue({ email: 'a@b.com', password: 'a-very-long-pass1', ...over });

  it('redirects an authenticated user to the dashboard without building the form', () => {
    auth.isAuthenticated.mockReturnValue(true);
    const c = create();
    c.ngOnInit();
    expect(router.navigate).toHaveBeenCalledWith(['/dashboard']);
    expect(c.form).toBeUndefined();
  });

  it('builds a form that requires a valid email and a 13 character password', () => {
    const c = create();
    c.ngOnInit();
    expect(c.form.valid).toBe(false);
    fill(c, { password: 'short' });
    expect(c.passwordCtrl?.errors?.['minlength']).toBeTruthy();
    fill(c, { email: 'nope' });
    expect(c.emailCtrl?.errors?.['email']).toBeTruthy();
    fill(c);
    expect(c.form.valid).toBe(true);
  });

  it('does not submit an invalid form and marks it touched', () => {
    const c = create();
    c.ngOnInit();
    c.onSubmit();
    expect(auth.login).not.toHaveBeenCalled();
    expect(c.emailCtrl?.touched).toBe(true);
  });

  it('does not submit twice while loading', () => {
    const c = create();
    c.ngOnInit();
    fill(c);
    c.loading = true;
    c.onSubmit();
    expect(auth.login).not.toHaveBeenCalled();
  });

  it('signs in and goes to the dashboard', () => {
    auth.login.mockReturnValue(of({ forcePasswordChange: false }));
    const c = create();
    c.ngOnInit();
    fill(c, { totp_code: '123456' });
    c.onSubmit();
    expect(auth.login).toHaveBeenCalledWith({ email: 'a@b.com', password: 'a-very-long-pass1' });
    expect(c.loading).toBe(false);
    expect(router.navigate).toHaveBeenCalledWith(['/dashboard']);
  });

  it('sends the totp code only when the totp field is shown and filled', () => {
    auth.login.mockReturnValue(of({}));
    const c = create();
    c.ngOnInit();
    c.showTotp = true;
    fill(c, { totp_code: '123456' });
    c.onSubmit();
    expect(auth.login).toHaveBeenCalledWith({ email: 'a@b.com', password: 'a-very-long-pass1', totpCode: '123456' });
  });

  it('goes to the change-password screen when a change is forced', () => {
    auth.login.mockReturnValue(of({ forcePasswordChange: true }));
    const c = create();
    c.ngOnInit();
    fill(c);
    c.onSubmit();
    expect(router.navigate).toHaveBeenCalledWith(['/auth/change-password']);
  });

  it.each([
    [{ error: { detail: 'locked' } }, 'locked'],
    [{ error: { message: 'bad creds' } }, 'bad creds'],
    [{}, 'auth.login.messages.loginFailed'],
  ])('shows the failure %j as "%s"', (err, expected) => {
    auth.login.mockReturnValue(throwError(() => err));
    const c = create();
    c.ngOnInit();
    fill(c);
    c.onSubmit();
    expect(c.loading).toBe(false);
    expect(notify.error).toHaveBeenCalledWith(expected);
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('navigates to forgot password', () => {
    create().goToForgotPassword();
    expect(router.navigate).toHaveBeenCalledWith(['/auth/forgot-password']);
  });
});
