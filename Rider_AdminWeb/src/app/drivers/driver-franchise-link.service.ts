import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { FRANCHISE_URL } from '../franchise-admin/franchise-admin.constants';
import { EnvelopeHttpService } from '../shared/services/envelope-http.service';
import { driverFranchiseDriversPath } from './drivers.constants';

/** What the franchise service answers when a driver is linked; `created` is false when the driver already was in that franchise. */
export interface DriverFranchiseLinkResult {
  memberId: string;
  franchiseId: string;
  userId: string;
  created: boolean;
}

/** The driver's details stored on the membership; all optional (the franchise service uses the user id as name when none is given). */
export interface DriverFranchiseLinkDetails {
  name?: string;
  phone?: string;
  email?: string;
}

/**
 * Links an existing driver to a franchise of the session's organization and removes them again (Rider_FranchiseService
 * FRANCHISE_ADMIN_DRIVER_CREATE / FRANCHISE_ADMIN_DRIVER_DELETE). The organization comes from the sign-in token, never the body.
 */
@Injectable({ providedIn: 'root' })
export class DriverFranchiseLinkService {
  private readonly http = inject(EnvelopeHttpService);

  link(franchiseId: string, userId: string, details: DriverFranchiseLinkDetails = {}): Observable<DriverFranchiseLinkResult> {
    return this.http.post<DriverFranchiseLinkResult>('config', `${FRANCHISE_URL}${driverFranchiseDriversPath(franchiseId)}`, {
      userId,
      name: details.name || undefined,
      phone: details.phone || undefined,
      email: details.email || undefined,
    });
  }

  unlink(franchiseId: string, userId: string): Observable<void> {
    return this.http.delete<void>('config', `${FRANCHISE_URL}${driverFranchiseDriversPath(franchiseId)}/${encodeURIComponent(userId)}`);
  }
}
