import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { Subject, of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { LOGOUT_REASONS } from '../../core/constants/auth.constants';
import { AuthService } from '../../core/services/auth.service';
import { BrandingService } from '../../core/services/branding.service';
import { WalletAccessService } from '../../core/services/wallet-access.service';
import { Login } from './login';

describe('Login logic', () => {
  let auth: { login: ReturnType<typeof vi.fn>; clearSession: ReturnType<typeof vi.fn> };
  let access: { isAllowed: () => boolean; landingPath: () => string | null };
  let router: { navigateByUrl: ReturnType<typeof vi.fn> };
  let allowed: boolean;
  let landing: string | null;

  beforeEach(() => {
    allowed = true;
    landing = '/agent';
    auth = { login: vi.fn(() => of({ kind: 'signedIn', user: {} })), clearSession: vi.fn() };
    access = { isAllowed: () => allowed, landingPath: () => landing };
    router = { navigateByUrl: vi.fn(() => Promise.resolve(true)) };
  });
  afterEach(() => TestBed.resetTestingModule());

  function create(query: Record<string, string> = {}): Login {
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: AuthService, useValue: auth },
        { provide: WalletAccessService, useValue: access },
        { provide: Router, useValue: router },
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap(query) } } },
        { provide: BrandingService, useValue: { branding: { appName: 'X' } } },
      ],
    });
    const c = TestBed.runInInjectionContext(() => new Login());
    c.ngOnInit();
    return c;
  }

  const fill = (c: Login) => c.form.patchValue({ username: ' agent ', password: 'pw' });

  it('uses an info notice for an expired session and a warning for other reasons', () => {
    expect(create({ reason: LOGOUT_REASONS.sessionExpired }).notice?.tone).toBe('info');
    TestBed.resetTestingModule();
    expect(create({ reason: LOGOUT_REASONS.accessDenied }).notice?.tone).toBe('warning');
    TestBed.resetTestingModule();
    expect(create({ reason: 'nonsense' }).notice).toBeNull();
    TestBed.resetTestingModule();
    expect(create().notice).toBeNull();
  });

  it('exposes the form controls', () => {
    const c = create();
    expect(c.usernameCtrl).toBe(c.form.controls.username);
    expect(c.passwordCtrl).toBe(c.form.controls.password);
    expect(c.totpCtrl).toBe(c.form.controls.totpCode);
  });

  it('ignores a second submit while one is running', () => {
    const pending = new Subject<unknown>();
    auth.login.mockReturnValue(pending);
    const c = create();
    fill(c);
    c.submit();
    c.submit();
    expect(auth.login).toHaveBeenCalledTimes(1);
    expect(c.loading).toBe(true);
    pending.complete();
    expect(c.loading).toBe(false);
  });

  it('trims the username and signs in to the landing page', () => {
    const c = create();
    fill(c);
    c.submit();
    expect(auth.login).toHaveBeenCalledWith({ username: 'agent', password: 'pw', totpCode: undefined });
    expect(router.navigateByUrl).toHaveBeenCalledWith('/agent');
  });

  it('refuses a user without wallet access and clears the tokens locally', () => {
    allowed = false;
    const c = create();
    fill(c);
    c.submit();
    expect(auth.clearSession).toHaveBeenCalled();
    expect(router.navigateByUrl).not.toHaveBeenCalled();
    expect(c.notice?.tone).toBe('warning');
    expect(c.form.controls.password.value).toBe('');
  });

  it('refuses a user who is allowed but has nowhere to land', () => {
    landing = null;
    const c = create();
    fill(c);
    c.submit();
    expect(auth.clearSession).toHaveBeenCalled();
  });

  it('goes to the code step and back to the credentials', () => {
    auth.login.mockReturnValue(of({ kind: 'mfaRequired', mfaType: 'TOTP', message: 'code' }));
    const c = create();
    fill(c);
    c.submit();
    expect(c.step).toBe('mfa');
    expect(c.totpCtrl.valid).toBe(false);
    c.totpCtrl.setValue('123456');
    expect(c.totpCtrl.valid).toBe(true);
    c.submit();
    expect(auth.login).toHaveBeenLastCalledWith({ username: 'agent', password: 'pw', totpCode: '123456' });
    c.errorMessage = 'old';
    c.backToCredentials();
    expect(c.step).toBe('credentials');
    expect(c.errorMessage).toBeNull();
    expect(c.totpCtrl.valid).toBe(true);
  });

  it.each([
    [{ error: { message: 'Bad credentials' } }, 'Bad credentials'],
    [{ error: { detail: 'Locked' } }, 'Locked'],
    [{ error: { message: '', detail: 'Detail wins when message is empty' } }, 'Detail wins when message is empty'],
  ])('shows the UAM message for %j', (failure, expected) => {
    auth.login.mockReturnValue(throwError(() => failure));
    const c = create();
    fill(c);
    c.submit();
    expect(c.errorMessage).toBe(expected);
    expect(c.loading).toBe(false);
  });

  it.each([[new Error('x')], [{ error: null }], [{ error: 'text' }], [{ error: { message: 5 } }], [null]])('falls back to the generic message for %j', (failure) => {
    auth.login.mockReturnValue(throwError(() => failure));
    const c = create();
    fill(c);
    c.submit();
    expect(c.errorMessage).toBeTruthy();
  });
});
