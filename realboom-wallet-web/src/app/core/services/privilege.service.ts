import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, of } from 'rxjs';
import { catchError, map, tap } from 'rxjs/operators';
import {
  ROU_PERMISSION_PRIVILEGES,
  ROU_PRIVILEGES_CHANGED_EVENT,
  ROU_PRIVILEGES_STORAGE_KEY,
} from 'rou-shared-lib';
import { environment } from '../../../environments/environment';
import { MY_PRIVILEGES_PATH } from '../constants/privilege.constants';
import { MyPrivileges, PrivilegeStatus, UamEnvelope } from '../models/auth.models';
import { SessionStore } from './session-store.service';

/**
 * The signed-in user's privileges, used to show or hide screens (ported from Rider_Web PrivilegeService).
 * The snapshot is kept in memory and in localStorage (so a reload decides at once), then refreshed from UAM.
 * If UAM cannot be reached the status is 'failed' and callers fall back to the role-based hints.
 * A UI hint only: the gateway checks every API call.
 */
@Injectable({ providedIn: 'root' })
export class PrivilegeService {
  private readonly http = inject(HttpClient);
  private readonly session = inject(SessionStore);

  private granted: ReadonlySet<string> | null = null;
  private currentStatus: PrivilegeStatus = 'idle';

  get status(): PrivilegeStatus {
    return this.currentStatus;
  }

  /** True when a privilege snapshot is available to decide visibility. */
  get isLoaded(): boolean {
    return this.currentStatus === 'loaded';
  }

  /** True while there is no answer yet, so gated items should stay hidden rather than flash. */
  get isPending(): boolean {
    return this.currentStatus === 'idle' || this.currentStatus === 'loading';
  }

  /** True when UAM could not say and no earlier snapshot exists: callers use the role hints. */
  get isFailed(): boolean {
    return this.currentStatus === 'failed';
  }

  /** Uses the snapshot saved by an earlier page load, if any, until the fresh answer arrives. */
  restore(): void {
    const stored = this.readStored();
    if (stored) {
      this.granted = new Set(stored.permissions);
      this.currentStatus = 'loaded';
    }
  }

  /** Fetches the caller's privileges from UAM. Never errors: on failure the status becomes 'failed'. */
  load(): Observable<void> {
    if (!this.isLoaded) {
      this.currentStatus = 'loading';
    }
    return this.http.get<UamEnvelope<MyPrivileges>>(`${environment.uamApiUrl}${MY_PRIVILEGES_PATH}`).pipe(
      map((response) => {
        if (!response.success || !response.responseObject) {
          throw new Error('Privileges response was not successful');
        }
        return response.responseObject;
      }),
      tap((privileges) => this.apply(privileges)),
      map(() => undefined),
      catchError(() => {
        // Keep an older snapshot if there is one; otherwise callers fall back to role hints.
        if (!this.isLoaded) {
          this.currentStatus = 'failed';
        }
        return of(undefined);
      }),
    );
  }

  /** Completes once the privileges are known (fetching them if needed); route guards wait on this. */
  ensureLoaded(): Observable<void> {
    return this.isPending && this.session.isAuthenticated() ? this.load() : of(undefined);
  }

  /** Forgets everything (sign-out). */
  clear(): void {
    this.granted = null;
    this.currentStatus = 'idle';
    try {
      localStorage.removeItem(ROU_PRIVILEGES_STORAGE_KEY);
    } catch {
      /* storage unavailable */
    }
    this.announceChange();
  }

  /** True when the user holds at least one of {@code codes}. Only meaningful once {@link isLoaded}. */
  hasAny(codes: readonly string[]): boolean {
    const granted = this.granted;
    return !!granted && codes.some((code) => granted.has(code));
  }

  /**
   * Whether the user may open the screen guarded by {@code permissionKey} (Rider_Web AuthService.canAccess):
   * decided only by the privileges when the key has a privilege mapping (denied while they are loading or could
   * not be loaded), never by fixed role names. A key with no privilege mapping is open to every signed-in user.
   */
  canAccess(permissionKey: string): boolean {
    if (!permissionKey) return true;
    const required = ROU_PERMISSION_PRIVILEGES[permissionKey];
    return required ? this.hasAny(required) : true;
  }

  private apply(privileges: MyPrivileges): void {
    this.granted = new Set(privileges.permissions ?? []);
    this.currentStatus = 'loaded';
    try {
      localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify(privileges));
    } catch {
      /* storage unavailable: the in-memory snapshot still works */
    }
    this.announceChange();
  }

  /** Tells views (`*rouHasPrivilege`) to re-check what the user may do. */
  private announceChange(): void {
    window.dispatchEvent(new Event(ROU_PRIVILEGES_CHANGED_EVENT));
  }

  private readStored(): MyPrivileges | null {
    try {
      const raw = localStorage.getItem(ROU_PRIVILEGES_STORAGE_KEY);
      const parsed = raw ? (JSON.parse(raw) as Partial<MyPrivileges>) : null;
      return parsed && Array.isArray(parsed.permissions) ? (parsed as MyPrivileges) : null;
    } catch {
      return null;
    }
  }
}
