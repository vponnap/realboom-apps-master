import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { AuthService } from './auth-service';
import { HOST_ACCESS_TOKEN_KEY, HOST_USER_KEY } from './host-session.constants';

function jwt(payload: object): string {
  const encode = (value: object) => btoa(JSON.stringify(value)).replace(/=+$/, '');
  return `${encode({ alg: 'none' })}.${encode(payload)}.sig`;
}

describe('AuthService (host session)', () => {
  const navigate = vi.fn();

  beforeEach(() => {
    localStorage.clear();
    navigate.mockReset();
    TestBed.configureTestingModule({ providers: [{ provide: Router, useValue: { navigate } }] });
  });

  afterEach(() => localStorage.clear());

  it('is signed out without the host keys', () => {
    expect(TestBed.inject(AuthService).isAuthenticated()).toBe(false);
  });

  it('reads the host token and user, deriving the portal OPS role from UAM roles in the JWT', () => {
    localStorage.setItem(HOST_ACCESS_TOKEN_KEY, jwt({ sub: 'u1', roles: ['ADMIN'] }));
    localStorage.setItem(HOST_USER_KEY, JSON.stringify({ id: 'u1', email: 'a@b.c', role: 'ADMIN' }));
    const auth = TestBed.inject(AuthService);
    expect(auth.isAuthenticated()).toBe(true);
    expect(auth.currentUser?.userId).toBe('u1');
    expect(auth.hasRole('OPS')).toBe(true);
    expect(auth.getToken()).toBe(localStorage.getItem(HOST_ACCESS_TOKEN_KEY));
  });

  it('falls back to the stored user role when the token has no roles claim', () => {
    localStorage.setItem(HOST_ACCESS_TOKEN_KEY, jwt({ sub: 'u2' }));
    localStorage.setItem(HOST_USER_KEY, JSON.stringify({ id: 'u2', role: 'AGENT' }));
    const auth = TestBed.inject(AuthService);
    expect(auth.hasRole('AGENT')).toBe(true);
    expect(auth.hasRole('OPS')).toBe(false);
  });

  it('sees a sign-out made in the host', () => {
    localStorage.setItem(HOST_ACCESS_TOKEN_KEY, jwt({ roles: ['OPS'] }));
    localStorage.setItem(HOST_USER_KEY, JSON.stringify({ id: 'u3' }));
    const auth = TestBed.inject(AuthService);
    expect(auth.isAuthenticated()).toBe(true);
    localStorage.removeItem(HOST_ACCESS_TOKEN_KEY);
    expect(auth.isAuthenticated()).toBe(false);
  });

  it('expireSession clears the session and navigates to the host login', () => {
    localStorage.setItem(HOST_ACCESS_TOKEN_KEY, jwt({ roles: ['OPS'] }));
    localStorage.setItem(HOST_USER_KEY, JSON.stringify({ id: 'u4' }));
    const auth = TestBed.inject(AuthService);
    auth.expireSession();
    expect(localStorage.getItem(HOST_ACCESS_TOKEN_KEY)).toBeNull();
    expect(navigate).toHaveBeenCalledWith(['/auth/login']);
  });
});
