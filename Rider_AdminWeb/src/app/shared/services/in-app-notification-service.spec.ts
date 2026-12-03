import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Client, StompSubscription } from '@stomp/stompjs';
import { BehaviorSubject } from 'rxjs';
import { vi } from 'vitest';
import { environment } from '../../../environments/environment';
import { InAppNotification } from '../models/models';
import { AuthService } from './auth-service';
import { InAppNotificationService } from './in-app-notification-service';

interface TestClient {
  beforeConnect?: () => Promise<void>;
  webSocketFactory?: () => { close: () => void; url?: string };
  onConnect?: () => void;
  connectHeaders: Record<string, string>;
  subscribe: (dest: string, cb: (msg: { body: string }) => void) => StompSubscription;
}

function jwt(expSecondsFromNow: number | null): string {
  const payload = expSecondsFromNow === null ? {} : { exp: Math.floor(Date.now() / 1000) + expSecondsFromNow };
  return `h.${btoa(JSON.stringify(payload))}.s`;
}

describe('InAppNotificationService', () => {
  let user$: BehaviorSubject<{ id: string } | null>;
  let http: HttpTestingController;
  let activate: unknown;
  let deactivate: unknown;
  const base = `${environment.nmsBaseUrl}/in-app/notifications`;

  function create(): InAppNotificationService {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), { provide: AuthService, useValue: { user$ } }],
    });
    http = TestBed.inject(HttpTestingController);
    return TestBed.inject(InAppNotificationService);
  }

  function client(service: InAppNotificationService): TestClient {
    return (service as unknown as { stompClient: TestClient }).stompClient;
  }

  function flushInit(unread: number, content: unknown[] = []): void {
    http.expectOne(`${base}/unread-count`).flush({ responseObject: { unreadCount: unread } });
    http.expectOne((r) => r.url === base && r.params.get('size') === '10').flush({ responseObject: { content, totalElements: content.length } });
  }

  beforeEach(() => {
    localStorage.clear();
    user$ = new BehaviorSubject<{ id: string } | null>(null);
    activate = vi.spyOn(Client.prototype, 'activate').mockImplementation(() => undefined);
    deactivate = vi.spyOn(Client.prototype, 'deactivate').mockImplementation(() => Promise.resolve());
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
    localStorage.clear();
  });

  it('stays idle while nobody is signed in', () => {
    const s = create();
    expect(s.unreadCount$.value).toBe(0);
    expect(s.notifications$.value).toEqual([]);
    http.verify();
  });

  it('does not load anything for a user without a stored token', () => {
    const s = create();
    user$.next({ id: 'u' });
    http.verify();
    expect(activate).not.toHaveBeenCalled();
    s.ngOnDestroy();
  });

  it('loads the unread count and the recent notifications, normalised, and connects', () => {
    localStorage.setItem('access_token', jwt(600));
    const s = create();
    user$.next({ id: 'u' });
    flushInit(4, [{ id: 'n1', userId: 'u', title: 'T', message: 'M', read: false, createdAt: 'c' }, { id: 'n2', userId: 'u', type: 'RIDE', read: true }]);

    expect(s.unreadCount$.value).toBe(4);
    expect(s.notifications$.value.map((n) => [n.id, n.adminUserId, n.type])).toEqual([['n1', 'u', 'SYSTEM_ALERT'], ['n2', 'u', 'RIDE']]);
    expect(activate).toHaveBeenCalledTimes(1);
    s.ngOnDestroy();
  });

  it('does not connect again while the socket is active', () => {
    localStorage.setItem('access_token', jwt(600));
    const s = create();
    user$.next({ id: 'u' });
    flushInit(0);
    vi.spyOn(Client.prototype, 'active', 'get').mockReturnValue(true);
    user$.next({ id: 'u2' });
    flushInit(0);
    expect(activate).toHaveBeenCalledTimes(1);
    s.ngOnDestroy();
  });

  it('ignores load failures and a count without a value', () => {
    localStorage.setItem('access_token', jwt(600));
    const s = create();
    user$.next({ id: 'u' });
    http.expectOne(`${base}/unread-count`).flush('x', { status: 500, statusText: 'x' });
    http.expectOne((r) => r.url === base).flush('x', { status: 500, statusText: 'x' });
    expect(s.unreadCount$.value).toBe(0);
    expect(s.notifications$.value).toEqual([]);

    s.loadUnreadCount();
    http.expectOne(`${base}/unread-count`).flush({ responseObject: {} });
    expect(s.unreadCount$.value).toBe(0);
    s.ngOnDestroy();
  });

  it('reads a plain (unwrapped) page and defaults a missing content to an empty list', () => {
    const s = create();
    const pages: number[] = [];
    s.getNotifications(2, 5).subscribe((p) => pages.push(p.content.length));
    const req = http.expectOne((r) => r.url === base);
    expect(req.request.params.get('page')).toBe('2');
    expect(req.request.params.get('size')).toBe('5');
    req.flush({ totalElements: 0 });
    expect(pages).toEqual([0]);
  });

  it('marks one notification as read and lowers the unread count (never below zero)', () => {
    const s = create();
    s.notifications$.next([{ id: 'a', read: false } as InAppNotification, { id: 'b', read: false } as InAppNotification]);
    s.unreadCount$.next(1);

    s.markAsRead('a');
    http.expectOne(`${base}/a/read`).flush(null);
    expect(s.notifications$.value.map((n) => n.read)).toEqual([true, false]);
    expect(s.unreadCount$.value).toBe(0);

    s.markAsRead('b');
    http.expectOne(`${base}/b/read`).flush(null);
    expect(s.unreadCount$.value).toBe(0);
  });

  it('keeps state when marking as read fails', () => {
    const s = create();
    s.notifications$.next([{ id: 'a', read: false } as InAppNotification]);
    s.unreadCount$.next(1);
    s.markAsRead('a');
    http.expectOne(`${base}/a/read`).flush('x', { status: 500, statusText: 'x' });
    s.markAllAsRead();
    http.expectOne(`${base}/read-all`).flush('x', { status: 500, statusText: 'x' });
    expect(s.notifications$.value[0].read).toBe(false);
    expect(s.unreadCount$.value).toBe(1);
  });

  it('marks everything as read', () => {
    const s = create();
    s.notifications$.next([{ id: 'a', read: false } as InAppNotification, { id: 'b', read: false } as InAppNotification]);
    s.unreadCount$.next(2);
    s.markAllAsRead();
    http.expectOne(`${base}/read-all`).flush(null);
    expect(s.notifications$.value.every((n) => n.read)).toBe(true);
    expect(s.unreadCount$.value).toBe(0);
  });

  it('prepends a pushed notification and raises the unread count', () => {
    localStorage.setItem('access_token', jwt(600));
    const s = create();
    user$.next({ id: 'u' });
    flushInit(1, [{ id: 'old' }]);
    const c = client(s);
    let handler: ((msg: { body: string }) => void) | undefined;
    const unsubscribe = vi.fn();
    c.subscribe = (dest, cb) => {
      expect(dest).toBe('/user/queue/notifications');
      handler = cb;
      return { id: 's', unsubscribe } as StompSubscription;
    };
    c.onConnect!();
    handler!({ body: JSON.stringify({ id: 'new', title: 'N' }) });

    expect(s.notifications$.value.map((n) => n.id)).toEqual(['new', 'old']);
    expect(s.unreadCount$.value).toBe(2);

    user$.next(null);
    expect(unsubscribe).toHaveBeenCalled();
    expect(deactivate).toHaveBeenCalled();
    expect(s.notifications$.value).toEqual([]);
    expect(s.unreadCount$.value).toBe(0);
  });

  it('sends the current token as the bearer header once it is valid', async () => {
    vi.useFakeTimers();
    localStorage.setItem('access_token', jwt(600));
    const s = create();
    user$.next({ id: 'u' });
    flushInit(0);
    const c = client(s);
    const fresh = jwt(900);
    localStorage.setItem('access_token', fresh);

    await c.beforeConnect!();

    expect(c.connectHeaders).toEqual({ Authorization: `Bearer ${fresh}` });
    s.ngOnDestroy();
  });

  it('waits while the stored token is about to expire, then uses the refreshed one', async () => {
    vi.useFakeTimers();
    localStorage.setItem('access_token', jwt(600));
    const s = create();
    user$.next({ id: 'u' });
    flushInit(0);
    const c = client(s);
    localStorage.setItem('access_token', jwt(5));

    const pending = c.beforeConnect!();
    await vi.advanceTimersByTimeAsync(5000);
    const refreshed = jwt(900);
    localStorage.setItem('access_token', refreshed);
    await vi.advanceTimersByTimeAsync(5000);
    await pending;

    expect(c.connectHeaders).toEqual({ Authorization: `Bearer ${refreshed}` });
    s.ngOnDestroy();
  });

  it('treats a missing, unreadable or exp-less token as expired and gives up when the client was replaced', async () => {
    vi.useFakeTimers();
    const original = jwt(600);
    localStorage.setItem('access_token', original);
    const s = create();
    user$.next({ id: 'u' });
    flushInit(0);
    const c = client(s);

    localStorage.setItem('access_token', 'not-a-jwt');
    const pending = c.beforeConnect!();
    await vi.advanceTimersByTimeAsync(5000);
    localStorage.setItem('access_token', jwt(null));
    await vi.advanceTimersByTimeAsync(5000);
    localStorage.removeItem('access_token');
    user$.next(null);
    await vi.advanceTimersByTimeAsync(5000);
    await pending;
    expect(c.connectHeaders['Authorization']).toBe(`Bearer ${original}`);
  });

  it('opens the socket against the websocket url with the token in the query', () => {
    vi.useFakeTimers();
    localStorage.setItem('access_token', jwt(600));
    const s = create();
    user$.next({ id: 'u' });
    flushInit(0);
    const ws = client(s).webSocketFactory!();
    try {
      expect(String(ws.url)).toContain(environment.wsUrl);
      expect(String(ws.url)).toContain('access_token=');
    } finally {
      ws.close();
      s.ngOnDestroy();
    }
  });

  it('stops listening to the user and disconnects on destroy', () => {
    const s = create();
    s.ngOnDestroy();
    localStorage.setItem('access_token', jwt(600));
    user$.next({ id: 'u' });
    http.verify();
  });
});
