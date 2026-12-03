import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FormGroupDirective } from '@angular/forms';
import { By } from '@angular/platform-browser';
import { Router } from '@angular/router';
import { of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthService } from '../../core/services/auth.service';
import { createComponent, host, refresh, textOf } from '../../testing/component-test.utils';
import { ChangePassword } from './change-password';

// The first render of a screen compiles Material and the shared library; allow for a slow machine.
vi.setConfig({ testTimeout: 30_000 });

describe('ChangePassword', () => {
  const auth = { changePassword: vi.fn(), logout: vi.fn(), currentUser: { id: 'u', role: 'CUSTOMER', mustChangePassword: true } as { id: string; role: string; mustChangePassword: boolean; name?: string } | null };
  const navigate = vi.fn();
  let fixture: ComponentFixture<ChangePassword>;
  let screen: ChangePassword;

  function open(mustChange: boolean, name: string | null = 'Asha Reddy'): void {
    auth.currentUser = { id: 'u', role: 'CUSTOMER', mustChangePassword: mustChange, name: name ?? undefined };
    fixture = createComponent(ChangePassword, { providers: [{ provide: AuthService, useValue: auth }] });
    vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockImplementation(navigate as never);
    screen = fixture.componentInstance;
    refresh(fixture);
  }

  beforeEach(() => {
    auth.changePassword.mockReset();
    auth.logout.mockReset();
    navigate.mockReset();
    TestBed.resetTestingModule();
  });
  afterEach(() => vi.restoreAllMocks());

  const fill = (current: string, next: string, confirm: string) => {
    screen.form.setValue({ current, newPassword: next, confirm });
  };
  const submit = () => {
    fixture.debugElement.query(By.directive(FormGroupDirective)).injector.get(FormGroupDirective).onSubmit(new Event('submit'));
    refresh(fixture);
  };
  const errorText = () => textOf(host(fixture).querySelector('[data-testid="change-password-error"]'));

  it('explains the temporary password and offers sign out, not a way back, when the change is forced', () => {
    open(true);
    expect(screen.forced).toBe(true);
    expect(textOf(host(fixture).querySelector('h2'))).toContain('Choose a new password');
    expect(textOf(host(fixture).querySelector('.login-heading p'))).toContain('temporary password');
    expect(host(fixture).querySelector('[data-testid="sign-out"]')).not.toBeNull();
    expect(host(fixture).querySelector('[data-testid="cancel"]')).toBeNull();
  });

  it('offers a way back, not sign out, when a signed-in member changes their password on their own', () => {
    open(false);
    expect(screen.forced).toBe(false);
    expect(textOf(host(fixture).querySelector('.login-heading p'))).toContain('stay signed in');
    expect(host(fixture).querySelector('[data-testid="cancel"]')).not.toBeNull();
    expect(host(fixture).querySelector('[data-testid="sign-out"]')).toBeNull();
    host(fixture).querySelector<HTMLButtonElement>('[data-testid="cancel"]')!.click();
    expect(navigate).toHaveBeenCalledWith('/home');
  });

  it('checks every box and that both new passwords match before calling', () => {
    open(true);
    submit();
    expect(auth.changePassword).not.toHaveBeenCalled();
    fill('Temp#1234abcd', 'short', 'short');
    submit();
    expect(auth.changePassword).not.toHaveBeenCalled();
    fill('Temp#1234abcd', 'Brand#New5678', 'Other#New5678');
    expect(screen.passwordsDiffer).toBe(true);
    submit();
    expect(auth.changePassword).not.toHaveBeenCalled();
    expect(screen.form.controls.confirm.touched).toBe(true);
  });

  it('changes the password, then shows a confirmation instead of jumping straight to the home page', () => {
    auth.changePassword.mockReturnValue(of(undefined));
    open(true);
    fill('Temp#1234abcd', 'Brand#New5678', 'Brand#New5678');
    submit();
    expect(auth.changePassword).toHaveBeenCalledWith('Temp#1234abcd', 'Brand#New5678');
    expect(screen.done).toBe(true);
    expect(navigate).not.toHaveBeenCalled();
    const panel = host(fixture).querySelector('[data-testid="change-password-done"]');
    expect(panel).not.toBeNull();
    expect(textOf(panel)).toContain('Password updated');
    expect(host(fixture).querySelector('form')).toBeNull();
  });

  it('goes home from the confirmation with the continue button', () => {
    auth.changePassword.mockReturnValue(of(undefined));
    open(true);
    fill('Temp#1234abcd', 'Brand#New5678', 'Brand#New5678');
    submit();
    host(fixture).querySelector<HTMLButtonElement>('[data-testid="continue"]')!.click();
    expect(navigate).toHaveBeenCalledWith('/home');
  });

  it('words the confirmation for a first sign-in and for a voluntary change differently', () => {
    auth.changePassword.mockReturnValue(of(undefined));
    open(true);
    fill('Temp#1234abcd', 'Brand#New5678', 'Brand#New5678');
    submit();
    const forced = textOf(host(fixture).querySelector('[data-testid="change-password-done"]'));
    TestBed.resetTestingModule();
    open(false);
    fill('Old#Password1234', 'Brand#New5678', 'Brand#New5678');
    submit();
    const voluntary = textOf(host(fixture).querySelector('[data-testid="change-password-done"]'));
    expect(forced).not.toBe(voluntary);
  });

  it('greets the member by first name on the confirmation and offers their profile', () => {
    auth.changePassword.mockReturnValue(of(undefined));
    open(true);
    fill('Temp#1234abcd', 'Brand#New5678', 'Brand#New5678');
    submit();
    expect(textOf(host(fixture).querySelector('[data-testid="greeting"]'))).toContain('Asha');
    host(fixture).querySelector<HTMLButtonElement>('[data-testid="view-profile"]')!.click();
    expect(navigate).toHaveBeenCalledWith('/profile');
  });

  it('shows no greeting when the session has no name', () => {
    auth.changePassword.mockReturnValue(of(undefined));
    open(true, null);
    fill('Temp#1234abcd', 'Brand#New5678', 'Brand#New5678');
    submit();
    expect(host(fixture).querySelector('[data-testid="greeting"]')).toBeNull();
  });

  it('counts down and takes the member home on its own, unless they already chose where to go', () => {
    vi.useFakeTimers();
    try {
      auth.changePassword.mockReturnValue(of(undefined));
      open(true);
      fill('Temp#1234abcd', 'Brand#New5678', 'Brand#New5678');
      submit();
      expect(screen.redirectIn).toBe(10);
      expect(host(fixture).querySelector('[data-testid="redirect-note"]')).not.toBeNull();
      vi.advanceTimersByTime(4000);
      expect(screen.redirectIn).toBe(6);
      expect(navigate).not.toHaveBeenCalled();
      vi.advanceTimersByTime(6000);
      expect(screen.redirectIn).toBe(0);
      expect(navigate).toHaveBeenCalledTimes(1);
      expect(navigate).toHaveBeenCalledWith('/home');
    } finally {
      vi.useRealTimers();
    }
  });

  it('stops the automatic move once the member picks a button', () => {
    vi.useFakeTimers();
    try {
      auth.changePassword.mockReturnValue(of(undefined));
      open(true);
      fill('Temp#1234abcd', 'Brand#New5678', 'Brand#New5678');
      submit();
      host(fixture).querySelector<HTMLButtonElement>('[data-testid="view-profile"]')!.click();
      vi.advanceTimersByTime(20000);
      expect(navigate).toHaveBeenCalledTimes(1);
      expect(navigate).toHaveBeenCalledWith('/profile');
      expect(screen.redirectIn).toBe(0);
    } finally {
      vi.useRealTimers();
    }
  });

  it('does not show the confirmation when saving fails', () => {
    auth.changePassword.mockReturnValue(throwError(() => ({ error: { message: 'Nope' } })));
    open(true);
    fill('Temp#1234abcd', 'Brand#New5678', 'Brand#New5678');
    submit();
    expect(screen.done).toBe(false);
    expect(host(fixture).querySelector('[data-testid="change-password-done"]')).toBeNull();
  });

  it('shows UAM\'s reason and stays on the screen when the current password is wrong', () => {
    auth.changePassword.mockReturnValue(throwError(() => ({ error: { message: 'Current password is incorrect' } })));
    open(true);
    fill('wrong', 'Brand#New5678', 'Brand#New5678');
    submit();
    expect(errorText()).toContain('Current password is incorrect');
    expect(navigate).not.toHaveBeenCalled();
  });

  it('falls back to a translated message when the failure has no text', () => {
    auth.changePassword.mockReturnValue(throwError(() => new Error('network')));
    open(true);
    fill('Temp#1234abcd', 'Brand#New5678', 'Brand#New5678');
    submit();
    expect(errorText()).not.toBe('');
  });

  it('ignores a second submit while one is running', () => {
    open(true);
    screen.loading = true;
    fill('Temp#1234abcd', 'Brand#New5678', 'Brand#New5678');
    screen.submit();
    expect(auth.changePassword).not.toHaveBeenCalled();
  });

  it('shows and hides what was typed with the eye button', () => {
    open(true);
    const field = () => host(fixture).querySelector<HTMLInputElement>('#cp-new')!;
    expect(field().type).toBe('password');
    host(fixture).querySelector<HTMLButtonElement>('[data-testid="toggle-new"]')!.click();
    refresh(fixture);
    expect(field().type).toBe('text');
    host(fixture).querySelector<HTMLButtonElement>('[data-testid="toggle-new"]')!.click();
    refresh(fixture);
    expect(field().type).toBe('password');
  });

  it('signs out from the forced screen', () => {
    open(true);
    host(fixture).querySelector<HTMLButtonElement>('[data-testid="sign-out"]')!.click();
    expect(auth.logout).toHaveBeenCalled();
  });
});
