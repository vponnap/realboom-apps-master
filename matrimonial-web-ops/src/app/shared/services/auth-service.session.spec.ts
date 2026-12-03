import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { AuthService, SESSION_ENDED_ROUTE } from './auth-service';
import { HOST_ACCESS_TOKEN_KEY, HOST_REFRESH_TOKEN_KEY, HOST_USER_KEY } from './host-session.constants';

function jwt(payload: object): string {
  const encode = (value: object) => btoa(JSON.stringify(value)).replace(/=+$/, '');
  return `${encode({ alg: 'none' })}.${encode(payload)}.sig`;
}

describe('AuthService session edge cases', () => {
  const navigate = vi.fn();

  function create(): AuthService {
    return TestBed.inject(AuthService);
  }

  beforeEach(() => {
    localStorage.clear();
    navigate.mockReset();
    TestBed.configureTestingModule({ providers: [{ provide: Router, useValue: { navigate } }] });
  });

  afterEach(() => localStorage.clear());

  it('is signed out when the stored user is not valid JSON', () => {
    localStorage.setItem(HOST_ACCESS_TOKEN_KEY, jwt({ roles: ['OPS'] }));
    localStorage.setItem(HOST_USER_KEY, '{broken');
    const auth = create();
    expect(auth.currentUser).toBeNull();
    expect(auth.isAuthenticated()).toBe(false);
  });

  it('is signed out with a token but no stored user, or a user but no token', () => {
    localStorage.setItem(HOST_ACCESS_TOKEN_KEY, jwt({ roles: ['OPS'] }));
    expect(create().currentUser).toBeNull();
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({ providers: [{ provide: Router, useValue: { navigate } }] });
    localStorage.clear();
    localStorage.setItem(HOST_USER_KEY, JSON.stringify({ id: 'u' }));
    expect(create().currentUser).toBeNull();
  });

  it('takes id and email from the token when the stored user lacks them', () => {
    localStorage.setItem(HOST_ACCESS_TOKEN_KEY, jwt({ sub: 'sub-1', email: 'tok@x.com', roles: ['AGENT'] }));
    localStorage.setItem(HOST_USER_KEY, JSON.stringify({}));
    const user = create().currentUser;
    expect(user?.userId).toBe('sub-1');
    expect(user?.email).toBe('tok@x.com');
  });

  it('has empty ids and no roles when neither the token nor the user say anything', () => {
    localStorage.setItem(HOST_ACCESS_TOKEN_KEY, 'not-a-jwt');
    localStorage.setItem(HOST_USER_KEY, JSON.stringify({}));
    const auth = create();
    expect(auth.currentUser).toEqual({ userId: '', email: '', roles: [] });
    expect(auth.hasRole('OPS')).toBe(false);
    expect(auth.hasRole('AGENT')).toBe(false);
  });

  it('adds the portal roles for UAM roles case-insensitively, without duplicating them', () => {
    localStorage.setItem(HOST_ACCESS_TOKEN_KEY, jwt({ roles: ['super_admin', 'agent'] }));
    localStorage.setItem(HOST_USER_KEY, JSON.stringify({ id: 'u' }));
    const roles = create().currentUser?.roles ?? [];
    expect(roles).toEqual(expect.arrayContaining(['super_admin', 'agent']));
    expect(roles.length).toBe(4);
    expect(new Set(roles).size).toBe(4);
  });

  it('does not duplicate a portal role the token already carries', () => {
    localStorage.setItem(HOST_ACCESS_TOKEN_KEY, jwt({ roles: ['OPS', 'AGENT'] }));
    localStorage.setItem(HOST_USER_KEY, JSON.stringify({ id: 'u' }));
    const roles = create().currentUser?.roles ?? [];
    expect(roles.filter((r) => r === 'OPS')).toHaveLength(1);
    expect(roles.filter((r) => r === 'AGENT')).toHaveLength(1);
  });

  it('emits to subscribers when another tab changes the host session', () => {
    const auth = create();
    const seen: Array<string | undefined> = [];
    auth.user$.subscribe((u) => seen.push(u?.userId));
    localStorage.setItem(HOST_ACCESS_TOKEN_KEY, jwt({ roles: ['OPS'] }));
    localStorage.setItem(HOST_USER_KEY, JSON.stringify({ id: 'u9' }));
    window.dispatchEvent(new StorageEvent('storage', { key: HOST_USER_KEY }));
    expect(seen).toEqual([undefined, 'u9']);
    window.dispatchEvent(new StorageEvent('storage', { key: 'unrelated' }));
    window.dispatchEvent(new StorageEvent('storage', { key: HOST_ACCESS_TOKEN_KEY }));
    window.dispatchEvent(new StorageEvent('storage', { key: null }));
    expect(seen).toEqual([undefined, 'u9']);
  });

  it('signOut also drops the refresh token and goes to the sign-in route', () => {
    localStorage.setItem(HOST_ACCESS_TOKEN_KEY, jwt({ roles: ['OPS'] }));
    localStorage.setItem(HOST_USER_KEY, JSON.stringify({ id: 'u' }));
    localStorage.setItem(HOST_REFRESH_TOKEN_KEY, 'refresh');
    create().signOut();
    expect(localStorage.getItem(HOST_REFRESH_TOKEN_KEY)).toBeNull();
    expect(localStorage.getItem(HOST_ACCESS_TOKEN_KEY)).toBeNull();
    expect(navigate).toHaveBeenCalledWith(['/auth/login']);
  });

  it('sends the user to a configured session-ended route', () => {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        { provide: Router, useValue: { navigate } },
        { provide: SESSION_ENDED_ROUTE, useValue: '/session-required' },
      ],
    });
    create().expireSession();
    expect(navigate).toHaveBeenCalledWith(['/session-required']);
  });
});
