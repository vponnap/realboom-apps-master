import { Injectable } from '@angular/core';
import { BehaviorSubject, Observable } from 'rxjs';
import {
  ACCESS_TOKEN_STORAGE_KEY,
  REFRESH_TOKEN_STORAGE_KEY,
  USER_DATA_STORAGE_KEY,
} from '../constants/auth.constants';
import { User } from '../models/auth.models';

/**
 * The signed-in session (tokens + user) in localStorage, under the same keys as Rider_Web. Kept apart from
 * AuthService so the privilege and access services can read who is signed in without depending on it
 * (AuthService itself depends on them). Never throws: storage failures behave like an empty session.
 */
@Injectable({ providedIn: 'root' })
export class SessionStore {
  private readonly userSubject = new BehaviorSubject<User | null>(null);
  readonly user$: Observable<User | null> = this.userSubject.asObservable();

  constructor() {
    if (this.accessToken) {
      this.userSubject.next(this.readUser());
    }
  }

  get currentUser(): User | null {
    return this.userSubject.value;
  }

  get accessToken(): string | null {
    return this.read(ACCESS_TOKEN_STORAGE_KEY);
  }

  get refreshToken(): string | null {
    return this.read(REFRESH_TOKEN_STORAGE_KEY);
  }

  isAuthenticated(): boolean {
    return !!this.userSubject.value && !!this.accessToken;
  }

  /** Stores a new session (sign-in or token refresh) and announces the user. */
  save(accessToken: string, refreshToken: string | undefined, user: User): void {
    this.write(ACCESS_TOKEN_STORAGE_KEY, accessToken);
    if (refreshToken) {
      this.write(REFRESH_TOKEN_STORAGE_KEY, refreshToken);
    }
    this.write(USER_DATA_STORAGE_KEY, JSON.stringify(user));
    this.userSubject.next(user);
  }

  /** The member chose their own password: the "must change" flag is cleared for this session and the next page load. */
  markPasswordChanged(): void {
    const user = this.userSubject.value;
    if (!user) return;
    const updated: User = { ...user, mustChangePassword: false };
    this.write(USER_DATA_STORAGE_KEY, JSON.stringify(updated));
    this.userSubject.next(updated);
  }

  clear(): void {
    for (const key of [ACCESS_TOKEN_STORAGE_KEY, REFRESH_TOKEN_STORAGE_KEY, USER_DATA_STORAGE_KEY]) {
      try {
        localStorage.removeItem(key);
      } catch {
        /* storage unavailable */
      }
    }
    this.userSubject.next(null);
  }

  private readUser(): User | null {
    try {
      const raw = this.read(USER_DATA_STORAGE_KEY);
      return raw ? (JSON.parse(raw) as User) : null;
    } catch {
      return null;
    }
  }

  private read(key: string): string | null {
    try {
      return localStorage.getItem(key);
    } catch {
      return null;
    }
  }

  private write(key: string, value: string): void {
    try {
      localStorage.setItem(key, value);
    } catch {
      /* storage unavailable: the in-memory user still works for this tab */
    }
  }
}
