import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  ACCESS_TOKEN_STORAGE_KEY,
  REFRESH_TOKEN_STORAGE_KEY,
  USER_DATA_STORAGE_KEY,
} from '../constants/auth.constants';
import { User } from '../models/auth.models';
import { currentUserId } from '../utils/current-user-id';
import { SessionStore } from './session-store.service';

const USER: User = { id: 'u1', role: 'CUSTOMER', mustChangePassword: false };

describe('SessionStore', () => {
  beforeEach(() => {
    localStorage.clear();
    TestBed.resetTestingModule();
  });
  afterEach(() => vi.restoreAllMocks());

  it('starts empty when nothing is stored', () => {
    const store = TestBed.inject(SessionStore);
    expect(store.currentUser).toBeNull();
    expect(store.isAuthenticated()).toBe(false);
  });

  it('restores the stored user when a token exists', () => {
    localStorage.setItem(ACCESS_TOKEN_STORAGE_KEY, 'at');
    localStorage.setItem(USER_DATA_STORAGE_KEY, JSON.stringify(USER));
    const store = TestBed.inject(SessionStore);
    expect(store.currentUser).toEqual(USER);
    expect(store.isAuthenticated()).toBe(true);
  });

  it('treats corrupt stored user data as no user', () => {
    localStorage.setItem(ACCESS_TOKEN_STORAGE_KEY, 'at');
    localStorage.setItem(USER_DATA_STORAGE_KEY, '{not json');
    const store = TestBed.inject(SessionStore);
    expect(store.currentUser).toBeNull();
    expect(store.isAuthenticated()).toBe(false);
  });

  it('has no user when a token exists but the user record is missing', () => {
    localStorage.setItem(ACCESS_TOKEN_STORAGE_KEY, 'at');
    expect(TestBed.inject(SessionStore).currentUser).toBeNull();
  });

  it('saves tokens and user, announcing the user', () => {
    const store = TestBed.inject(SessionStore);
    const seen: (User | null)[] = [];
    store.user$.subscribe((u) => seen.push(u));
    store.save('at', 'rt', USER);
    expect(store.accessToken).toBe('at');
    expect(store.refreshToken).toBe('rt');
    expect(JSON.parse(localStorage.getItem(USER_DATA_STORAGE_KEY) as string)).toEqual(USER);
    expect(seen).toEqual([null, USER]);
  });

  it('keeps the old refresh token when a save carries none', () => {
    const store = TestBed.inject(SessionStore);
    store.save('at', 'rt', USER);
    store.save('at2', undefined, USER);
    expect(store.accessToken).toBe('at2');
    expect(store.refreshToken).toBe('rt');
  });

  it('clear forgets everything', () => {
    const store = TestBed.inject(SessionStore);
    store.save('at', 'rt', USER);
    store.clear();
    expect(localStorage.getItem(ACCESS_TOKEN_STORAGE_KEY)).toBeNull();
    expect(localStorage.getItem(REFRESH_TOKEN_STORAGE_KEY)).toBeNull();
    expect(store.currentUser).toBeNull();
    expect(store.isAuthenticated()).toBe(false);
  });

  it('behaves like an empty session when storage throws', () => {
    const store = TestBed.inject(SessionStore);
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    vi.spyOn(Storage.prototype, 'removeItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    expect(store.accessToken).toBeNull();
    store.save('at', 'rt', USER);
    expect(store.currentUser).toEqual(USER);
    expect(() => store.clear()).not.toThrow();
    expect(store.currentUser).toBeNull();
  });
});

describe('currentUserId', () => {
  beforeEach(() => localStorage.clear());
  afterEach(() => vi.restoreAllMocks());

  it('reads the id from the stored user', () => {
    localStorage.setItem(USER_DATA_STORAGE_KEY, JSON.stringify(USER));
    expect(currentUserId()).toBe('u1');
  });

  it('is null with no session, no id, or unreadable data', () => {
    expect(currentUserId()).toBeNull();
    localStorage.setItem(USER_DATA_STORAGE_KEY, '{}');
    expect(currentUserId()).toBeNull();
    localStorage.setItem(USER_DATA_STORAGE_KEY, 'oops');
    expect(currentUserId()).toBeNull();
  });

  it('clears the must-change flag for the session and for the next page load', () => {
    const store = TestBed.inject(SessionStore);
    store.save('at', 'rt', { ...USER, mustChangePassword: true });

    store.markPasswordChanged();

    expect(store.currentUser?.mustChangePassword).toBe(false);
    expect(JSON.parse(localStorage.getItem(USER_DATA_STORAGE_KEY) ?? '{}').mustChangePassword).toBe(false);
  });

  it('markPasswordChanged does nothing without a signed-in member', () => {
    const store = TestBed.inject(SessionStore);
    store.markPasswordChanged();
    expect(store.currentUser).toBeNull();
  });
});
