import { Injectable } from '@angular/core';
import { ROU_PERMISSION_PRIVILEGES, RouPrivilegeAccessService } from 'rou-shared-lib';
import { BehaviorSubject, Observable, catchError, of, tap } from 'rxjs';

import { AnalyticsSummary, BadgeKey } from '../models/models';
import { MATRIMONY_ROUTE_PERMISSIONS } from '../guards/access.constants';
import { ApiService } from './api-service';
import { AuthService } from './auth-service';

export type PendingCounts = Record<BadgeKey, number>;

const EMPTY: PendingCounts = {
  pendingReviewProfiles: 0,
  pendingReports: 0,
  pendingSuccessStories: 0,
};

/** Don't re-hit the (fairly heavy) analytics summary more than this often. */
const MIN_REFRESH_INTERVAL_MS = 30_000;

/**
 * Backs the "N waiting" badges in the sidebar. There is no dedicated
 * pending-counts endpoint on the API, so this reuses `/ops/analytics/summary`
 * — the same call the dashboard makes — and keeps the result in one place so
 * navigating between screens doesn't re-fetch it every time. A failure is
 * silent: a missing badge is a far better outcome than an error toast on
 * every page load, and the number is only ever a hint.
 */
@Injectable({ providedIn: 'root' })
export class PendingCountsService {
  private readonly counts$ = new BehaviorSubject<PendingCounts>(EMPTY);
  private lastFetchedAt = 0;
  private inFlight = false;

  constructor(
    private readonly api: ApiService,
    private readonly auth: AuthService,
    private readonly access: RouPrivilegeAccessService,
  ) {
    // Signing out must drop the numbers with the session - the next ops user
    // on this tab should never see the previous one's queue depths.
    auth.user$.subscribe((user) => {
      if (!user) this.reset();
    });
  }

  get counts(): Observable<PendingCounts> {
    return this.counts$.asObservable();
  }

  get snapshot(): PendingCounts {
    return this.counts$.value;
  }

  /** Fetches at most once per MIN_REFRESH_INTERVAL_MS unless `force` is set. */
  refresh(force = false): void {
    // The analytics summary needs the dashboard's privilege - someone without it (an agent) has no queues to badge.
    if (!this.access.can(ROU_PERMISSION_PRIVILEGES[MATRIMONY_ROUTE_PERMISSIONS.dashboard])) return;
    const now = Date.now();
    if (this.inFlight) return;
    if (!force && now - this.lastFetchedAt < MIN_REFRESH_INTERVAL_MS) return;

    this.inFlight = true;
    this.api
      .get<AnalyticsSummary>('/ops/analytics/summary')
      .pipe(
        tap(() => (this.lastFetchedAt = Date.now())),
        catchError(() => of(null)),
      )
      .subscribe((summary) => {
        this.inFlight = false;
        if (!summary) return;
        this.counts$.next({
          pendingReviewProfiles: summary.pendingReviewProfiles ?? 0,
          pendingReports: summary.pendingReports ?? 0,
          pendingSuccessStories: summary.pendingSuccessStories ?? 0,
        });
      });
  }

  /** Called on logout so a different ops user never sees stale numbers. */
  reset(): void {
    this.lastFetchedAt = 0;
    this.counts$.next(EMPTY);
  }
}
