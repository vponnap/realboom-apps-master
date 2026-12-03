import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { UNREAD_POLL_MS } from './notifications.constants';
import { NotificationsService } from './notifications.service';

describe('NotificationsService', () => {
  const api = { get: vi.fn(), patch: vi.fn() };
  let signedIn: boolean;
  let service: NotificationsService;
  let count: number;

  beforeEach(() => {
    vi.useFakeTimers();
    signedIn = true;
    api.get.mockReset();
    api.patch.mockReset();
    api.get.mockReturnValue(of({ unreadCount: 4 }));
    api.patch.mockReturnValue(of(undefined));
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        { provide: ApiService, useValue: api },
        { provide: AuthService, useValue: { isAuthenticated: () => signedIn } },
      ],
    });
    service = TestBed.inject(NotificationsService);
    count = -1;
    service.unread$.subscribe((c) => (count = c));
  });
  afterEach(() => {
    service.stop();
    vi.useRealTimers();
  });

  it('starts at zero', () => {
    expect(count).toBe(0);
  });

  it('fetches the count at once and then every minute, once however often it is started', () => {
    service.start();
    service.start();
    vi.advanceTimersByTime(0);
    expect(count).toBe(4);
    expect(api.get).toHaveBeenCalledTimes(1);
    expect(api.get).toHaveBeenCalledWith('/in-app/notifications/unread-count', undefined, 'nms');
    api.get.mockReturnValue(of({ unreadCount: 9 }));
    vi.advanceTimersByTime(UNREAD_POLL_MS);
    expect(count).toBe(9);
  });

  it('does not ask while signed out', () => {
    signedIn = false;
    service.start();
    expect(api.get).not.toHaveBeenCalled();
    expect(count).toBe(0);
  });

  it('keeps the last known count when a refresh fails', () => {
    service.start();
    vi.advanceTimersByTime(0);
    api.get.mockReturnValue(throwError(() => new Error('down')));
    vi.advanceTimersByTime(UNREAD_POLL_MS);
    expect(count).toBe(4);
  });

  it('stop resets the count and polling', () => {
    service.start();
    service.stop();
    expect(count).toBe(0);
    api.get.mockClear();
    vi.advanceTimersByTime(UNREAD_POLL_MS * 2);
    expect(api.get).not.toHaveBeenCalled();
  });

  it('ngOnDestroy stops polling', () => {
    service.start();
    service.ngOnDestroy();
    expect(count).toBe(0);
  });

  it('loads an inbox page from NMS', () => {
    service.page(2).subscribe();
    expect(api.get).toHaveBeenCalledWith('/in-app/notifications', { page: 2, size: 20 }, 'nms');
  });

  it('lowers the badge by one when a notification is read, never below zero', () => {
    service.start();
    vi.advanceTimersByTime(0);
    service.markRead('n/1').subscribe();
    expect(api.patch).toHaveBeenCalledWith('/in-app/notifications/n%2F1/read', {}, 'nms');
    expect(count).toBe(3);
    service.stop();
    service.markRead('n2').subscribe();
    expect(count).toBe(0);
  });

  it('clears the badge when everything is read', () => {
    service.start();
    service.markAllRead().subscribe();
    expect(api.patch).toHaveBeenCalledWith('/in-app/notifications/read-all', {}, 'nms');
    expect(count).toBe(0);
  });
});
