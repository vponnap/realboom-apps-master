import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { Paged } from '../../core/models/paged.models';
import { ApiService } from '../../core/services/api.service';
import { CONNECTION_PATHS, CONNECTIONS_PAGE_SIZE, FAVORITES_LOOKUP_SIZE } from './connections.constants';
import { BlockedRow, ConnectionItem, ConnectionKind, FavoriteRow, ReferralRow, ViewerRow } from './connections.models';

/** The people around the member: saved favourites, who viewed their profile, who they blocked, who they referred. */
@Injectable({ providedIn: 'root' })
export class ConnectionsService {
  private readonly api = inject(ApiService);

  list(kind: ConnectionKind, page: number, size = CONNECTIONS_PAGE_SIZE): Observable<Paged<ConnectionItem>> {
    return this.api.get<Paged<unknown>>(CONNECTION_PATHS[kind], { page, size }).pipe(
      map((result) => ({ ...result, content: result.content.map((row) => toItem(kind, row)) })),
    );
  }

  /** True when the profile is among the member's favourites (looks at up to the first 200). */
  isFavorite(profileId: string): Observable<boolean> {
    return this.list('favorites', 0, FAVORITES_LOOKUP_SIZE).pipe(map((page) => page.content.some((item) => item.profileId === profileId)));
  }

  /** Saves a profile to the member's favourites. */
  favorite(profileId: string): Observable<void> {
    return this.api.post<void>(`/profiles/${encodeURIComponent(profileId)}/favorite`);
  }

  unfavorite(profileId: string): Observable<void> {
    return this.api.delete<void>(`/profiles/${encodeURIComponent(profileId)}/favorite`);
  }

  /** Blocks a profile: the two stop seeing each other. */
  block(profileId: string): Observable<void> {
    return this.api.post<void>(`/profiles/${encodeURIComponent(profileId)}/block`);
  }

  unblock(profileId: string): Observable<void> {
    return this.api.delete<void>(`/profiles/${encodeURIComponent(profileId)}/block`);
  }
}

/** The one shape every list shows, from each list's own row. */
export function toItem(kind: ConnectionKind, row: unknown): ConnectionItem {
  switch (kind) {
    case 'favorites': {
      const r = row as FavoriteRow;
      return { profileId: r.profileId, fullName: r.fullName, photoId: r.primaryPhotoId ?? null, when: r.favoritedAt, rewardCredits: null };
    }
    case 'viewers': {
      const r = row as ViewerRow;
      return { profileId: r.profileId, fullName: r.fullName, photoId: r.primaryPhotoId ?? null, when: r.viewedAt, rewardCredits: null };
    }
    case 'blocked': {
      const r = row as BlockedRow;
      return { profileId: r.profileId, fullName: r.fullName, photoId: null, when: r.blockedAt, rewardCredits: null };
    }
    case 'referrals': {
      const r = row as ReferralRow;
      return { profileId: r.referredProfileId, fullName: r.referredProfileFullName, photoId: null, when: r.createdAt, rewardCredits: r.rewardCredits ?? null };
    }
  }
}
