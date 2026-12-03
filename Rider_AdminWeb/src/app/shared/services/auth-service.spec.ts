import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { of, throwError } from 'rxjs';
import { RouPrivilegeAccessService, RouTimezoneService } from 'rou-shared-lib';
import { vi } from 'vitest';
import { LoginResponse } from '../models/models';
import { ApiService } from './api-service';
import { AuthService } from './auth-service';

describe('AuthService', () => {
  let api: { post: ReturnType<typeof vi.fn> };
  let navigate: ReturnType<typeof vi.fn>;
  let reset: ReturnType<typeof vi.fn>;
  let canOpen: ReturnType<typeof vi.fn>;

  const login: LoginResponse = {
    userId: 'u1', accessToken: 'tok', refreshToken: 'r', role: 'ADMIN', email: 'a@b.c', fullName: 'Asha', forcePasswordChange: true,
  };

  function create(): AuthService {
    TestBed.configureTestingModule({
      providers: [
        { provide: ApiService, useValue: api },
        { provide: Router, useValue: { navigate } },
        { provide: RouTimezoneService, useValue: { reset } },
        { provide: RouPrivilegeAccessService, useValue: { canOpen } },
      ],
    });
    return TestBed.inject(AuthService);
  }

  beforeEach(() => {
    localStorage.clear();
    api = { post: vi.fn(() => of({})) };
    navigate = vi.fn();
    reset = vi.fn();
    canOpen = vi.fn(() => true);
  });
  afterEach(() => localStorage.clear());

  it('starts signed out without a stored session', () => {
    const auth = create();
    expect(auth.currentUser).toBeNull();
    expect(auth.isAuthenticated()).toBe(false);
  });

  it('restores a stored session', () => {
    localStorage.setItem('access_token', 't');
    localStorage.setItem('user_data', JSON.stringify({ id: 'u9', role: 'ADMIN' }));
    const auth = create();
    expect(auth.currentUser?.id).toBe('u9');
    expect(auth.isAuthenticated()).toBe(true);
  });

  it('ignores a corrupt stored session', () => {
    localStorage.setItem('access_token', 't');
    localStorage.setItem('user_data', '{bad');
    const auth = create();
    expect(auth.currentUser).toBeNull();
  });

  it('stores the session on login and maps the response to a user', () => {
    api.post.mockReturnValue(of(login));
    const auth = create();
    let user = null as unknown;
    auth.user$.subscribe((u) => (user = u));

    auth.login({ email: 'a@b.c', password: 'p' }).subscribe();

    expect(api.post).toHaveBeenCalledWith('/auth/login', { email: 'a@b.c', password: 'p' });
    expect(localStorage.getItem('access_token')).toBe('tok');
    expect(user).toEqual({ id: 'u1', email: 'a@b.c', name: 'Asha', role: 'ADMIN', mustChangePassword: true, totpEnabled: false });
    expect(auth.isAuthenticated()).toBe(true);
  });

  it('does not store anything when login fails', () => {
    api.post.mockReturnValue(throwError(() => new Error('bad')));
    const auth = create();
    let failed = false;
    auth.login({ email: 'a', password: 'b' }).subscribe({ error: () => (failed = true) });
    expect(failed).toBe(true);
    expect(localStorage.getItem('access_token')).toBeNull();
  });

  it('logs out: clears storage, resets the timezone and goes to login, even if the call fails', () => {
    localStorage.setItem('access_token', 't');
    localStorage.setItem('user_data', JSON.stringify({ id: 'u9', role: 'ADMIN' }));
    api.post.mockReturnValue(throwError(() => new Error('down')));
    const auth = create();

    auth.logout();

    expect(api.post).toHaveBeenCalledWith('/auth/logout');
    expect(localStorage.getItem('access_token')).toBeNull();
    expect(reset).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith(['/auth/login']);
    expect(auth.currentUser).toBeNull();
  });

  it('sees a sign-out or a different user made by the host through storage', () => {
    localStorage.setItem('access_token', 't');
    localStorage.setItem('user_data', JSON.stringify({ id: 'u1', role: 'ADMIN' }));
    const auth = create();
    expect(auth.currentUser?.id).toBe('u1');

    localStorage.setItem('user_data', JSON.stringify({ id: 'u2', role: 'ADMIN' }));
    expect(auth.currentUser?.id).toBe('u2');

    localStorage.setItem('user_data', JSON.stringify({ id: 'u2', role: 'OPS' }));
    expect(auth.currentUser?.role).toBe('OPS');

    localStorage.removeItem('access_token');
    expect(auth.currentUser).toBeNull();
    expect(auth.currentUser).toBeNull();
  });

  it('keeps the current user when the stored one is unreadable', () => {
    localStorage.setItem('access_token', 't');
    localStorage.setItem('user_data', JSON.stringify({ id: 'u1', role: 'ADMIN' }));
    const auth = create();
    localStorage.setItem('user_data', '{bad');
    expect(auth.currentUser?.id).toBe('u1');
  });

  it('decides screen access by privileges, never granting when the map says nothing', () => {
    const auth = create();
    canOpen.mockReturnValueOnce(true).mockReturnValueOnce(false).mockReturnValueOnce(null);
    expect(auth.canAccess('view_x')).toBe(true);
    expect(auth.canAccess('view_x')).toBe(false);
    expect(auth.canAccess('view_x')).toBe(false);
  });

  it('checks roles of the current user', () => {
    localStorage.setItem('access_token', 't');
    localStorage.setItem('user_data', JSON.stringify({ id: 'u1', role: 'ADMIN' }));
    const auth = create();
    expect(auth.hasRole('OPS', 'ADMIN')).toBe(true);
    expect(auth.hasRole('OPS')).toBe(false);
  });

  it('has no role when signed out', () => {
    const auth = create();
    expect(auth.hasRole('ADMIN')).toBe(false);
  });
});
