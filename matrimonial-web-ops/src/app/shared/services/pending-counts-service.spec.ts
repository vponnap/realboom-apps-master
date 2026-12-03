import { BehaviorSubject, Subject, of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { PendingCountsService } from './pending-counts-service';

describe('PendingCountsService', () => {
  let get: ReturnType<typeof vi.fn>;
  let canSeeQueues: boolean;
  let user$: BehaviorSubject<unknown>;
  let service: PendingCountsService;

  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date('2026-01-01T00:00:00Z'));
    canSeeQueues = true;
    user$ = new BehaviorSubject<unknown>({ userId: 'u' });
    get = vi.fn().mockReturnValue(of({ pendingReviewProfiles: 3, pendingReports: 2 }));
    service = new PendingCountsService({ get } as never, { user$ } as never, { can: () => canSeeQueues } as never);
  });

  afterEach(() => vi.useRealTimers());

  it('starts at zero', () => {
    expect(service.snapshot).toEqual({ pendingReviewProfiles: 0, pendingReports: 0, pendingSuccessStories: 0 });
  });

  it('loads the analytics summary and defaults missing counts to zero', () => {
    let seen: unknown;
    service.counts.subscribe((c) => (seen = c));
    service.refresh();
    expect(get).toHaveBeenCalledWith('/ops/analytics/summary');
    expect(seen).toEqual({ pendingReviewProfiles: 3, pendingReports: 2, pendingSuccessStories: 0 });
  });

  it('does nothing for a user without the dashboard privilege (an agent)', () => {
    canSeeQueues = false;
    service.refresh(true);
    expect(get).not.toHaveBeenCalled();
  });

  it('throttles refreshes inside 30 seconds unless forced', () => {
    service.refresh();
    service.refresh();
    expect(get).toHaveBeenCalledTimes(1);
    vi.setSystemTime(new Date('2026-01-01T00:00:31Z'));
    service.refresh();
    expect(get).toHaveBeenCalledTimes(2);
    service.refresh(true);
    expect(get).toHaveBeenCalledTimes(3);
  });

  it('skips a refresh while one is in flight', () => {
    const never = new Subject<unknown>();
    get.mockReturnValue(never);
    service.refresh();
    service.refresh(true);
    expect(get).toHaveBeenCalledTimes(1);
    never.next({ pendingReports: 9 });
    expect(service.snapshot.pendingReports).toBe(9);
    service.refresh(true);
    expect(get).toHaveBeenCalledTimes(2);
  });

  it('keeps the old numbers silently when the call fails', () => {
    service.refresh();
    get.mockReturnValue(throwError(() => new Error('down')));
    service.refresh(true);
    expect(service.snapshot.pendingReviewProfiles).toBe(3);
  });

  it('keeps the old numbers when the summary is empty', () => {
    get.mockReturnValue(of(null));
    service.refresh();
    expect(service.snapshot.pendingReports).toBe(0);
  });

  it('drops the numbers when the user signs out', () => {
    service.refresh();
    expect(service.snapshot.pendingReports).toBe(2);
    user$.next(null);
    expect(service.snapshot.pendingReports).toBe(0);
    service.refresh();
    expect(get).toHaveBeenCalledTimes(2);
  });
});
