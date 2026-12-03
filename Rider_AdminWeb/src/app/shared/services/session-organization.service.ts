import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, of } from 'rxjs';
import { catchError, map } from 'rxjs/operators';
import { environment } from '../../../environments/environment';
import { MY_ORGANIZATIONS_PATH, SESSION_ACCESS_TOKEN_STORAGE_KEY } from '../constants/session-organization.constants';
import { SessionOrganization, UamEnvelope } from '../models/session-organization.models';
import { sessionTenantId } from './session-organization.helpers';

/**
 * The organization the session works in (the access token's tenantId), named from UAM's list of the account's organizations.
 * Read-only: switching organization is done with Rider_Web's header switcher, which refreshes the session.
 */
@Injectable({ providedIn: 'root' })
export class SessionOrganizationService {
  private readonly http = inject(HttpClient);

  /** The session's organization, or null when it cannot be told (no token, not in the list, or UAM unreachable). */
  current(): Observable<SessionOrganization | null> {
    const tenantId = sessionTenantId(localStorage.getItem(SESSION_ACCESS_TOKEN_STORAGE_KEY));
    if (!tenantId) return of(null);
    return this.http.get<UamEnvelope<SessionOrganization[]>>(`${environment.apiUrl}${MY_ORGANIZATIONS_PATH}`).pipe(
      map((res) => (res?.success ? (res.responseObject ?? []).find((org) => org.tenantId === tenantId) ?? null : null)),
      catchError(() => of(null)),
    );
  }
}
