import { Injectable, inject } from '@angular/core';
import { Router } from '@angular/router';
import { BehaviorSubject, Observable } from 'rxjs';
import { tap } from 'rxjs/operators';
import { ApiService } from './api-service';
import { User, LoginResponse } from '../models/models';
import { ROU_PERMISSION_PRIVILEGES, RouPrivilegeAccessService, RouTimezoneService } from 'rou-shared-lib';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly privilegeAccess = inject(RouPrivilegeAccessService);
  private userSubject = new BehaviorSubject<User | null>(null);
  user$: Observable<User | null> = this.userSubject.asObservable();

  constructor(private api: ApiService, private router: Router) {
    this.restoreSession();
  }

  get currentUser(): User | null {
    this.syncWithStorage();
    return this.userSubject.value;
  }

  /**
   * When this app runs inside Rider_Web, Rider_Web owns sign-in and sign-out; this service only read the
   * session once when it was created. Re-read it so a sign-out (or a different user) is seen here too.
   */
  private syncWithStorage(): void {
    const stored = localStorage.getItem('user_data');
    if (!localStorage.getItem('access_token') || !stored) {
      if (this.userSubject.value) this.userSubject.next(null);
      return;
    }
    try {
      const user = JSON.parse(stored) as User;
      if (user?.id !== this.userSubject.value?.id || user?.role !== this.userSubject.value?.role) {
        this.userSubject.next(user);
      }
    } catch { /* keep the current value */ }
  }

  private restoreSession(): void {
    const token = localStorage.getItem('access_token');
    const raw = localStorage.getItem('user_data');
    if (token && raw) {
      try { this.userSubject.next(JSON.parse(raw)); } catch { /* ignore */ }
    }
  }

  login(credentials: { email: string; password: string; totpCode?: string }): Observable<LoginResponse> {
    return this.api.post<LoginResponse>('/auth/login', credentials).pipe(
      tap((data) => {
        localStorage.setItem('access_token', data.accessToken);
        const user: User = {
          id: data.userId,
          email: data.email,
          name: data.fullName,
          role: data.role,
          mustChangePassword: data.forcePasswordChange,
          totpEnabled: false,
        };
        localStorage.setItem('user_data', JSON.stringify(user));
        this.userSubject.next(user);
      }),
    );
  }

  logout(): void {
    this.api.post('/auth/logout').subscribe({ error: () => {} });
    localStorage.removeItem('access_token');
    localStorage.removeItem('user_data');
    this.rouTimezone.reset();
    this.userSubject.next(null);
    this.router.navigate(['/auth/login']);
  }

  isAuthenticated(): boolean {
    this.syncWithStorage();
    return !!this.userSubject.value && !!localStorage.getItem('access_token');
  }

  /**
   * Whether the user may open the screen guarded by {@code permission}: decided by the privileges the host
   * (Rider_Web) saved for the signed-in user; never by fixed role names. Without saved privileges nothing mapped
   * opens. The saved privileges are read on every call, so a sign-out or a different user is
   * never answered from a stale copy.
   */
  canAccess(permission: string): boolean {
    return this.privilegeAccess.canOpen(permission, ROU_PERMISSION_PRIVILEGES) ?? false;
  }

  hasRole(...roles: string[]): boolean {
    return roles.includes(this.currentUser?.role ?? '');
  }
}
