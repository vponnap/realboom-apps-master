import { TestBed } from '@angular/core/testing';
import { FormBuilder } from '@angular/forms';
import { Router } from '@angular/router';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { ApiService } from '../../shared/services/api-service';
import { AuthService } from '../../shared/services/auth-service';
import { NotificationService } from '../../shared/services/notification-service';
import { ChangePassword } from './change-password';

describe('ChangePassword', () => {
  const api = { post: vi.fn() };
  const router = { navigate: vi.fn() };
  const notify = { success: vi.fn(), error: vi.fn() };

  beforeEach(() => {
    api.post.mockReset();
    router.navigate.mockReset();
    notify.success.mockReset();
    notify.error.mockReset();
    TestBed.configureTestingModule({ imports: [TranslateModule.forRoot()] });
  });

  function create(): ChangePassword {
    const c = new ChangePassword(
      new FormBuilder(),
      api as unknown as ApiService,
      {} as AuthService,
      router as unknown as Router,
      notify as unknown as NotificationService,
      TestBed.inject(TranslateService),
    );
    c.ngOnInit();
    return c;
  }

  const fill = (c: ChangePassword, np = 'Abcdefghijkl1!', cp = np) =>
    c.form.patchValue({ current_password: 'old', new_password: np, confirm_password: cp });

  it('flags mismatching passwords at form level', () => {
    const c = create();
    fill(c, 'Abcdefghijkl1!', 'different');
    expect(c.form.errors).toEqual({ mismatch: true });
    fill(c);
    expect(c.form.errors).toBeNull();
    expect(c.currentPasswordCtrl?.value).toBe('old');
    expect(c.confirmPasswordCtrl?.value).toBe('Abcdefghijkl1!');
  });

  it('rates password strength from the three checks', () => {
    const c = create();
    c.form.patchValue({ new_password: 'abc' });
    expect(c.passwordStrength).toBe('weak');
    expect(c.passwordChecks.map((x) => x.valid)).toEqual([false, false, false]);
    c.form.patchValue({ new_password: 'abcdefghijklm' });
    expect(c.passwordChecks.map((x) => x.valid)).toEqual([true, false, false]);
    expect(c.passwordStrength).toBe('weak');
    c.form.patchValue({ new_password: 'Abcdefghijklm' });
    expect(c.passwordStrength).toBe('medium');
    c.form.patchValue({ new_password: 'Abcdefghijkl1' });
    expect(c.passwordStrength).toBe('strong');
  });

  it('does not submit an invalid form', () => {
    const c = create();
    c.onSubmit();
    expect(api.post).not.toHaveBeenCalled();
    expect(c.currentPasswordCtrl?.touched).toBe(true);
  });

  it('does not submit while loading', () => {
    const c = create();
    fill(c);
    c.loading = true;
    c.onSubmit();
    expect(api.post).not.toHaveBeenCalled();
  });

  it('changes the password and returns to the dashboard', () => {
    api.post.mockReturnValue(of({}));
    const c = create();
    fill(c);
    c.onSubmit();
    expect(api.post).toHaveBeenCalledWith('/v1/uam/identity/account/change-password', { requestObject: { oldPassword: 'old', newPassword: 'Abcdefghijkl1!' } });
    expect(notify.success).toHaveBeenCalledWith('auth.changePassword.messages.success');
    expect(router.navigate).toHaveBeenCalledWith(['/dashboard']);
    expect(c.loading).toBe(false);
  });

  it.each([
    [{ error: { detail: 'wrong old' } }, 'wrong old'],
    [{}, 'auth.changePassword.messages.failure'],
  ])('reports failure %j', (err, expected) => {
    api.post.mockReturnValue(throwError(() => err));
    const c = create();
    fill(c);
    c.onSubmit();
    expect(notify.error).toHaveBeenCalledWith(expected);
    expect(c.loading).toBe(false);
    expect(router.navigate).not.toHaveBeenCalled();
  });
});
