import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { AnalyticsSummary } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { Dashboard } from './dashboard';
import { DASHBOARD_I18N } from './dashboard.constants';

const SUMMARY = {
  netCollected: { code: 'INR', value: 42000 },
  grossCollected: { code: 'INR', value: 50000 },
  totalRefunded: { code: 'INR', value: 8000 },
  succeededPayments: 10,
  pendingPayments: 2,
  failedPayments: 1,
  refundedPayments: 3,
  activeSubscriptions: 7,
  totalUsers: 100,
  totalProfiles: 80,
  totalInterests: 50,
  totalMessages: 400,
  totalReferrals: 5,
  activeUsers: 90,
  deactivatedUsers: 6,
  deletedUsers: 4,
  pendingReviewProfiles: 11,
  approvedProfiles: 60,
  rejectedProfiles: 9,
  pendingInterests: 1,
  acceptedInterests: 2,
  declinedInterests: 3,
  pendingReports: 4,
  actionedReports: 5,
  dismissedReports: 6,
  pendingSuccessStories: 7,
  approvedSuccessStories: 8,
  rejectedSuccessStories: 9,
} as AnalyticsSummary;

describe('Dashboard', () => {
  let get: ReturnType<typeof vi.fn>;

  function create(): Dashboard {
    TestBed.configureTestingModule({
      declarations: [Dashboard],
      imports: [TranslateModule.forRoot()],
      providers: [{ provide: ApiService, useValue: { get } }],
      schemas: [NO_ERRORS_SCHEMA],
    });
    const fixture = TestBed.createComponent(Dashboard);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  beforeEach(() => {
    get = vi.fn().mockReturnValue(of(SUMMARY));
  });

  it('loads the analytics summary', () => {
    const page = create();
    expect(get).toHaveBeenCalledWith('/ops/analytics/summary');
    expect(page.summary).toEqual(SUMMARY);
    expect(page.loading).toBe(false);
    expect(page.errorMessage).toBeNull();
  });

  it('reports a translated error when the summary cannot be loaded', () => {
    get.mockReturnValue(throwError(() => new Error('x')));
    const page = create();
    expect(page.summary).toBeNull();
    expect(page.errorMessage).toBe(`${DASHBOARD_I18N}errors.load`);
    expect(page.loading).toBe(false);
  });

  it('has no tiles, bars or groups before data arrives', () => {
    get.mockReturnValue(throwError(() => new Error('x')));
    const page = create();
    expect(page.revenueTiles).toEqual([]);
    expect(page.overviewBars).toEqual([]);
    expect(page.donutGroups).toEqual([]);
  });

  it('builds money tiles showing gross, net and refunds with the currency', () => {
    const tiles = create().revenueTiles;
    expect(tiles.map((t) => t.value)).toEqual(['₹42,000.00', '10', '3', '7']);
    expect(tiles[0].hintParams).toEqual({ gross: '₹50,000.00', refunded: '₹8,000.00' });
    expect(tiles[1].hintParams).toEqual({ pending: 2, failed: 1 });
    expect(tiles[2].hintParams).toEqual({ amount: '₹8,000.00' });
    expect(tiles[3].hintParams).toBeUndefined();
  });

  it('builds overview bars from the totals', () => {
    const bars = create().overviewBars;
    expect(bars.map((b) => b.value)).toEqual([100, 80, 50, 400, 5]);
    expect(bars[0].label).toBe(`${DASHBOARD_I18N}bars.users`);
  });

  it('builds a donut per queue with the counts as segments', () => {
    const groups = create().donutGroups;
    expect(groups.map((g) => g.titleKey.split('.').pop())).toEqual(['users', 'profiles', 'interests', 'reports', 'successStories']);
    expect(groups[0].segments.map((s) => s.value)).toEqual([90, 6, 4]);
    expect(groups[1].segments.map((s) => s.value)).toEqual([11, 60, 9]);
    expect(groups[2].segments.map((s) => s.value)).toEqual([1, 2, 3]);
    expect(groups[3].segments.map((s) => s.value)).toEqual([4, 5, 6]);
    expect(groups[4].segments.map((s) => s.value)).toEqual([7, 8, 9]);
  });

  it('reloads on demand', () => {
    const page = create();
    page.load();
    expect(get).toHaveBeenCalledTimes(2);
  });
});
