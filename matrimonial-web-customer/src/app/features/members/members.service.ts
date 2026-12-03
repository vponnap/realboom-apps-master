import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { Paged } from '../../core/models/paged.models';
import { ApiService } from '../../core/services/api.service';
import { toSearchParams } from './members.helpers';
import { ReportReason } from './members.constants';
import { MatchResult, OtherProfile, SearchFilters, SearchResult } from './members.models';

/** Finding other members: the suggested profiles, the search, and another member's page. */
@Injectable({ providedIn: 'root' })
export class MembersService {
  private readonly api = inject(ApiService);

  /** Profiles the platform suggests for the member (best match first). */
  suggestions(): Observable<MatchResult[]> {
    return this.api.get<MatchResult[]>('/profiles/matches');
  }

  /** "Not interested": drops the profile from the member's suggestions (private, the other member is not told). */
  dismiss(profileId: string): Observable<void> {
    return this.api.post<void>(`/profiles/matches/${encodeURIComponent(profileId)}/dismiss`);
  }

  search(filters: SearchFilters, page: number, size: number): Observable<Paged<SearchResult>> {
    return this.api.get<Paged<SearchResult>>('/profiles/search', toSearchParams(filters, page, size));
  }

  /** Reports a member to the moderators (they review it; the other member is not told). */
  report(profileId: string, reason: ReportReason, notes: string): Observable<void> {
    return this.api.post<void>('/reports', { reportedProfileId: profileId, reason, notes: notes || undefined });
  }

  /** Another member's profile, limited by their privacy settings. */
  member(profileId: string): Observable<OtherProfile> {
    return this.api.get<OtherProfile>(`/profiles/${encodeURIComponent(profileId)}`);
  }
}
