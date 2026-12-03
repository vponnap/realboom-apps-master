import { Injectable, InjectionToken, inject } from '@angular/core';
import { Router } from '@angular/router';
import { BehaviorSubject } from 'rxjs';

import { HostStoredUser, OpsSessionUser } from '../models/host-session.models';
import { decodeJwtPayload } from './jwt';
import {
  HOST_ACCESS_TOKEN_KEY,
  HOST_LOGIN_ROUTE,
  HOST_REFRESH_TOKEN_KEY,
  HOST_USER_KEY,
  PORTAL_AGENT_ROLE,
  PORTAL_OPS_ROLE,
  UAM_AGENT_ROLE,
  UAM_OPS_ROLES,
} from './host-session.constants';

export type { OpsSessionUser } from '../models/host-session.models';

/** Where the user is sent when the session ends. The host's login by default; standalone dev overrides it. */
export const SESSION_ENDED_ROUTE = new InjectionToken<string>('SESSION_ENDED_ROUTE', {
  providedIn: 'root',
  factory: () => HOST_LOGIN_ROUTE,
});

/**
 * Read-only view of the session Rider_Web owns. The portal has no sign-in of its own: the access
 * token (a UAM JWT) and the user record sit in localStorage under the host's keys, and this
 * service re-reads them whenever it is asked, so a sign-out, a refreshed token or a different
 * user in the host is seen here too (also across tabs, via the `storage` event).
 * matrimonial-api accepts that UAM access token as the Bearer token.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly router = inject(Router);
  private readonly sessionEndedRoute = inject(SESSION_ENDED_ROUTE);

  private readonly userSubject = new BehaviorSubject<OpsSessionUser | null>(null);
  readonly user$ = this.userSubject.asObservable();

  constructor() {
    this.syncWithStorage();
    // Lives as long as the root injector, i.e. the page: nothing to unsubscribe from.
    window.addEventListener('storage', (event) => {
      if (event.key === null || event.key === HOST_ACCESS_TOKEN_KEY || event.key === HOST_USER_KEY) {
        this.syncWithStorage();
      }
    });
  }

  get currentUser(): OpsSessionUser | null {
    this.syncWithStorage();
    return this.userSubject.value;
  }

  /** The host's current UAM access token, or null when nobody is signed in. */
  getToken(): string | null {
    return localStorage.getItem(HOST_ACCESS_TOKEN_KEY);
  }

  isAuthenticated(): boolean {
    return !!this.currentUser && !!this.getToken();
  }

  hasRole(role: string): boolean {
    return this.currentUser?.roles.includes(role) ?? false;
  }

  /**
   * The matrimony API refused the host's token (401). Clears the session the way Rider_AdminWeb does
   * and sends the user to sign in again - the host owns sign-in, so this never tries to refresh.
   */
  expireSession(): void {
    localStorage.removeItem(HOST_ACCESS_TOKEN_KEY);
    localStorage.removeItem(HOST_USER_KEY);
    this.syncWithStorage();
    void this.router.navigate([this.sessionEndedRoute]);
  }

  /** Standalone local development only (the host has its own sign-out): drops every stored credential. */
  signOut(): void {
    localStorage.removeItem(HOST_REFRESH_TOKEN_KEY);
    this.expireSession();
  }

  private syncWithStorage(): void {
    const user = this.readUser();
    const current = this.userSubject.value;
    const unchanged =
      user?.userId === current?.userId &&
      user?.email === current?.email &&
      user?.roles.join(',') === current?.roles.join(',');
    if (!unchanged) this.userSubject.next(user);
  }

  private readUser(): OpsSessionUser | null {
    const token = this.getToken();
    const raw = localStorage.getItem(HOST_USER_KEY);
    if (!token || !raw) return null;
    try {
      const stored = JSON.parse(raw) as HostStoredUser;
      const claims = decodeJwtPayload(token);
      const uamRoles = claims?.roles?.length ? claims.roles : stored.role ? [stored.role] : [];
      return {
        userId: stored.id ?? claims?.sub ?? '',
        email: stored.email ?? claims?.email ?? '',
        roles: this.withPortalRoles(uamRoles),
      };
    } catch {
      return null;
    }
  }

  private withPortalRoles(uamRoles: string[]): string[] {
    const roles = [...uamRoles];
    const upper = uamRoles.map((role) => role.toUpperCase());
    if (UAM_OPS_ROLES.some((role) => upper.includes(role)) && !roles.includes(PORTAL_OPS_ROLE)) {
      roles.push(PORTAL_OPS_ROLE);
    }
    if (upper.includes(UAM_AGENT_ROLE) && !roles.includes(PORTAL_AGENT_ROLE)) {
      roles.push(PORTAL_AGENT_ROLE);
    }
    return roles;
  }
}
