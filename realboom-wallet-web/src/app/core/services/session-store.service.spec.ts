import { TestBed } from '@angular/core/testing';
import { vi } from 'vitest';
import { SessionStore } from './session-store.service';

describe('SessionStore', () => {
  afterEach(() => {
    localStorage.clear();
    vi.restoreAllMocks();
    TestBed.resetTestingModule();
  });

  const user = { id: 'u1', role: 'AGENT', mustChangePassword: false };

  it('starts empty when nothing is stored', () => {
    localStorage.clear();
    const store = TestBed.inject(SessionStore);
    expect(store.currentUser).toBeNull();
    expect(store.isAuthenticated()).toBe(false);
  });

  it('restores the stored user only when there is an access token', () => {
    localStorage.setItem('user_data', JSON.stringify(user));
    expect(TestBed.inject(SessionStore).currentUser).toBeNull();
    TestBed.resetTestingModule();
    localStorage.setItem('access_token', 'at');
    const store = TestBed.inject(SessionStore);
    expect(store.currentUser).toEqual(user);
    expect(store.isAuthenticated()).toBe(true);
  });

  it('treats a corrupt stored user as no user', () => {
    localStorage.setItem('access_token', 'at');
    localStorage.setItem('user_data', '{bad');
    const store = TestBed.inject(SessionStore);
    expect(store.currentUser).toBeNull();
    expect(store.isAuthenticated()).toBe(false);
  });

  it('saves a session and announces the user; a refresh keeps the old refresh token when none is sent', () => {
    const store = TestBed.inject(SessionStore);
    const seen: unknown[] = [];
    store.user$.subscribe((u) => seen.push(u));
    store.save('at', 'rt', user);
    store.save('at2', undefined, user);
    expect(store.accessToken).toBe('at2');
    expect(store.refreshToken).toBe('rt');
    expect(seen.at(-1)).toEqual(user);
  });

  it('clears the session and announces nobody', () => {
    const store = TestBed.inject(SessionStore);
    store.save('at', 'rt', user);
    store.clear();
    expect(store.accessToken).toBeNull();
    expect(store.refreshToken).toBeNull();
    expect(store.currentUser).toBeNull();
  });

  it('never throws when storage is unavailable', () => {
    const store = TestBed.inject(SessionStore);
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    vi.spyOn(Storage.prototype, 'removeItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    expect(() => store.save('at', 'rt', user)).not.toThrow();
    expect(store.currentUser).toEqual(user);
    expect(store.accessToken).toBeNull();
    expect(() => store.clear()).not.toThrow();
    expect(store.currentUser).toBeNull();
  });
});
