import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, UrlTree } from '@angular/router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { CHANGE_PASSWORD_PATH, HOME_PATH } from '../constants/auth.constants';
import { AuthService } from '../services/auth.service';
import { ALLOW_TEMPORARY_PASSWORD, authGuard } from './auth.guard';
import { sessionGuard } from './session.guard';
import { guestGuard } from './guest.guard';

describe('route guards', () => {
  const loginTree = { tree: 'login' } as unknown as UrlTree;
  const homeTree = { tree: 'home' } as unknown as UrlTree;
  let signedIn: boolean;
  const changeTree = { tree: 'change-password' } as unknown as UrlTree;
  let mustChange: boolean;
  const router = { parseUrl: vi.fn((url: string) => (url === CHANGE_PASSWORD_PATH ? changeTree : homeTree)) };
  const auth = {
    isAuthenticated: () => signedIn,
    loginUrl: vi.fn(() => loginTree),
    get currentUser() {
      return signedIn ? { id: 'u', role: 'CUSTOMER', mustChangePassword: mustChange } : null;
    },
  };

  beforeEach(() => {
    signedIn = false;
    mustChange = false;
    router.parseUrl.mockClear();
    TestBed.configureTestingModule({
      providers: [
        { provide: AuthService, useValue: auth },
        { provide: Router, useValue: router },
      ],
    });
  });

  const run = (guard: typeof authGuard, data: Record<string, unknown> = {}) =>
    TestBed.runInInjectionContext(() => guard({ data } as unknown as ActivatedRouteSnapshot, {} as RouterStateSnapshot));

  it('authGuard lets a signed-in member through', () => {
    signedIn = true;
    expect(run(authGuard)).toBe(true);
  });

  it('authGuard sends a visitor to the login page', () => {
    expect(run(authGuard)).toBe(loginTree);
  });

  it('guestGuard lets a visitor see the login page', () => {
    expect(run(guestGuard)).toBe(true);
  });

  it('guestGuard sends a signed-in member home', () => {
    signedIn = true;
    expect(run(guestGuard)).toBe(homeTree);
    expect(router.parseUrl).toHaveBeenCalledWith(HOME_PATH);
  });

  it('authGuard holds a member with a temporary password at the change-password screen', () => {
    signedIn = true;
    mustChange = true;
    expect(run(authGuard)).toBe(changeTree);
    expect(router.parseUrl).toHaveBeenCalledWith(CHANGE_PASSWORD_PATH);
  });

  it('authGuard lets a member with a temporary password open the change-password screen itself', () => {
    signedIn = true;
    mustChange = true;
    expect(run(authGuard, { [ALLOW_TEMPORARY_PASSWORD]: true })).toBe(true);
  });

  it('sessionGuard lets a signed-in member in, with or without a temporary password', () => {
    signedIn = true;
    expect(run(sessionGuard)).toBe(true);
    mustChange = true;
    expect(run(sessionGuard)).toBe(true);
  });

  it('sessionGuard sends a visitor to the login page', () => {
    expect(run(sessionGuard)).toBe(loginTree);
  });
});
