import { EnvironmentInjector, runInInjectionContext } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, CanActivateFn, GuardResult, Router, RouterStateSnapshot, UrlTree } from '@angular/router';
import { Observable, firstValueFrom, isObservable, of } from 'rxjs';
import { vi } from 'vitest';
import { LOGOUT_REASONS } from '../constants/auth.constants';
import { AuthService } from '../services/auth.service';
import { WalletAccessService } from '../services/wallet-access.service';
import { enterHostMode } from '../utils/wallet-host';
import { authGuard } from './auth.guard';
import { guestGuard } from './guest.guard';
import { landingGuard } from './landing.guard';
import { portalGuard } from './portal.guard';

const LOGIN = new UrlTree();
const LOGIN_DENIED = new UrlTree();
const LANDING = new UrlTree();
const HOSTED = new UrlTree();

describe('route guards', () => {
  let authenticated: boolean;
  let landing: string | null;
  let allowed: boolean;
  let auth: {
    isAuthenticated: () => boolean; loginUrl: ReturnType<typeof vi.fn>; ensurePrivileges: ReturnType<typeof vi.fn>;
    clearSession: ReturnType<typeof vi.fn>;
  };
  let router: { parseUrl: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    authenticated = true;
    landing = '/admin';
    allowed = true;
    auth = {
      isAuthenticated: () => authenticated,
      loginUrl: vi.fn((reason?: string) => (reason ? LOGIN_DENIED : LOGIN)),
      ensurePrivileges: vi.fn(() => of(undefined)),
      clearSession: vi.fn(),
    };
    router = { parseUrl: vi.fn((url: string) => (url === '/today' ? HOSTED : LANDING)) };
    TestBed.configureTestingModule({
      providers: [
        { provide: AuthService, useValue: auth },
        { provide: WalletAccessService, useValue: { landingPath: () => landing, isAllowed: () => allowed } },
        { provide: Router, useValue: router },
      ],
    });
  });
  afterEach(() => {
    enterHostMode('', '/login', null as unknown as string);
    TestBed.resetTestingModule();
  });

  async function run(guard: CanActivateFn): Promise<GuardResult> {
    const result = runInInjectionContext(TestBed.inject(EnvironmentInjector), () =>
      guard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot),
    );
    return firstValueFrom(isObservable(result) ? (result as Observable<GuardResult>) : of(result as GuardResult));
  }

  describe('authGuard', () => {
    it('lets a signed-in user through', async () => expect(await run(authGuard)).toBe(true));
    it('sends anyone else to the login page', async () => {
      authenticated = false;
      expect(await run(authGuard)).toBe(LOGIN);
    });
  });

  describe('guestGuard', () => {
    it('lets a signed-out user see the login page', async () => {
      authenticated = false;
      expect(await run(guestGuard)).toBe(true);
      expect(auth.ensurePrivileges).not.toHaveBeenCalled();
    });
    it('sends a signed-in user with access to their landing area', async () => {
      expect(await run(guestGuard)).toBe(LANDING);
      expect(router.parseUrl).toHaveBeenCalledWith('/admin');
    });
    it('discards the session locally when the signed-in user has no access', async () => {
      landing = null;
      expect(await run(guestGuard)).toBe(LOGIN_DENIED);
      expect(auth.clearSession).toHaveBeenCalled();
      expect(auth.loginUrl).toHaveBeenCalledWith(LOGOUT_REASONS.accessDenied);
    });
  });

  describe('landingGuard', () => {
    it('sends a signed-out user to the login page', async () => {
      authenticated = false;
      expect(await run(landingGuard)).toBe(LOGIN);
    });
    it('redirects a user with access to the landing area', async () => {
      expect(await run(landingGuard)).toBe(LANDING);
    });
    it('keeps the shared session and leaves the portal when hosted without access', async () => {
      landing = null;
      enterHostMode('/wallet', '/auth/login', '/today');
      expect(await run(landingGuard)).toBe(HOSTED);
      expect(auth.clearSession).not.toHaveBeenCalled();
    });
    it('discards the session when standalone without access', async () => {
      landing = null;
      expect(await run(landingGuard)).toBe(LOGIN_DENIED);
      expect(auth.clearSession).toHaveBeenCalled();
    });
  });

  describe('portalGuard', () => {
    it('sends a signed-out user to the login page', async () => {
      authenticated = false;
      expect(await run(portalGuard)).toBe(LOGIN);
    });
    it('admits anyone allowed somewhere in the portal', async () => {
      expect(await run(portalGuard)).toBe(true);
    });
    it('leaves the portal when hosted and not allowed', async () => {
      allowed = false;
      enterHostMode('/wallet', '/auth/login', '/today');
      expect(await run(portalGuard)).toBe(HOSTED);
      expect(auth.clearSession).not.toHaveBeenCalled();
    });
    it('discards the session when standalone and not allowed', async () => {
      allowed = false;
      expect(await run(portalGuard)).toBe(LOGIN_DENIED);
      expect(auth.clearSession).toHaveBeenCalled();
    });
  });
});
