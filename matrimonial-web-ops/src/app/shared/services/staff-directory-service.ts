import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable, map } from 'rxjs';

import { environment } from '../../../environments/environment';
import { StaffMember } from '../models/models';
import { UamEnvelope, unwrapUamEnvelope } from '../utils/uam-envelope';

const DIRECTORY_PATH = '/directory/users';
const LOOKUP_FAILED = 'The staff list could not be loaded';

/**
 * Looks up staff in UAM's narrow user directory (id, name and email of active users holding a role). Accounts, roles
 * and who may do what live in UAM; this app only asks "who holds this role" to fill a picker.
 */
@Injectable({ providedIn: 'root' })
export class StaffDirectoryService {
  constructor(private readonly http: HttpClient) {}

  /** Active users holding `roleCode`, optionally narrowed by a free-text `query`; UAM returns at most 100. */
  byRole(roleCode: string, query: string | null, limit: number): Observable<StaffMember[]> {
    let params = new HttpParams().set('roleCode', roleCode).set('limit', limit);
    if (query && query.trim()) {
      params = params.set('q', query.trim());
    }
    return this.http
      .get<UamEnvelope<StaffMember[]>>(`${environment.uamApiUrl}${DIRECTORY_PATH}`, { params })
      .pipe(map((response) => unwrapUamEnvelope(response, LOOKUP_FAILED)));
  }
}
