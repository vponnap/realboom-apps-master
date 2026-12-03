import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, NavigationEnd, Router } from '@angular/router';
import { Subject } from 'rxjs';
import { vi } from 'vitest';
import {
  SCREEN_VIEW_BATCH_SIZE,
  SCREEN_VIEW_MAX_BUFFERED,
  SCREEN_VIEW_RATE_LIMIT_PAUSE_MS,
  SCREEN_VIEW_UNLOAD_BATCH_SIZE,
} from '../constants/screen-view.constants';
import { ScreenViewService, resolveScreenKey, sanitizePathToKey } from './screen-view.service';

function route(path: string | undefined, data?: Record<string, unknown>, child: ActivatedRouteSnapshot | null = null): ActivatedRouteSnapshot {
  return { routeConfig: path === undefined ? null : { path, data }, firstChild: child } as unknown as ActivatedRouteSnapshot;
}

describe('sanitizePathToKey', () => {
  it('lower-cases, dots the segments and replaces ids', () => {
    expect(sanitizePathToKey('/Foo/Bar/123456')).toBe('foo.bar.id');
    expect(sanitizePathToKey('/a/3f2a9c1e-0000-4000-8000-123456789abc')).toBe('a.id');
    expect(sanitizePathToKey('/a/b?x=1#h')).toBe('a.b');
  });
  it('maps the root and keys that do not start with a letter', () => {
    expect(sanitizePathToKey('/')).toBe('root');
    expect(sanitizePathToKey('/_x')).toBe('screen._x');
  });
  it('replaces unsafe characters and caps the length without a trailing dot', () => {
    expect(sanitizePathToKey('/a b/c$d')).toBe('a_b.c_d');
    const key = sanitizePathToKey('/' + 'a'.repeat(99) + '/b');
    expect(key.length).toBeLessThanOrEqual(100);
    expect(key.endsWith('.')).toBe(false);
  });
});

describe('resolveScreenKey', () => {
  it('uses the deepest declared key and keeps an outer key when a deeper route has none', () => {
    const deep = route('', undefined, route('x', { screenKey: 'admin.wallet.x' }, route('y')));
    expect(resolveScreenKey(deep, '/x/y')).toBe('admin.wallet.x');
  });
  it('ignores a declared key that does not match the server pattern', () => {
    expect(resolveScreenKey(route('login', { screenKey: 'Bad Key' }), '/login')).toBe('auth.login');
  });
  it('falls back to the route table and then to the URL', () => {
    expect(resolveScreenKey(route('login'), '/login')).toBe('auth.login');
    expect(resolveScreenKey(route('nowhere'), '/nowhere/42')).toBe('nowhere.id');
    expect(resolveScreenKey(null, '/a/12345')).toBe('a.id');
  });
});

describe('ScreenViewService batching and delivery', () => {
  let events$: Subject<unknown>;
  let service: ScreenViewService;
  let fetchMock: ReturnType<typeof vi.fn>;
  let rootSnapshot: ActivatedRouteSnapshot | null;

  const flushMicrotasks = async () => {
    for (let i = 0; i < 5; i++) await Promise.resolve();
  };
  const record = (n: number) => {
    for (let i = 0; i < n; i++) service.record(`/page${i}-${Math.random()}`);
  };

  beforeEach(() => {
    vi.useFakeTimers();
    localStorage.setItem('access_token', 'tkn');
    events$ = new Subject();
    rootSnapshot = null;
    fetchMock = vi.fn().mockResolvedValue({ status: 200 });
    vi.stubGlobal('fetch', fetchMock);
    TestBed.configureTestingModule({
      providers: [{ provide: Router, useValue: { events: events$, routerState: { snapshot: { get root() { return rootSnapshot; } } } } }],
    });
    service = TestBed.inject(ScreenViewService);
  });
  afterEach(() => {
    service.ngOnDestroy();
    localStorage.clear();
    vi.useRealTimers();
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
    TestBed.resetTestingModule();
  });

  it('starts once and ignores events that are not navigation ends', () => {
    service.start();
    service.start();
    events$.next({ not: 'a navigation' });
    expect(service.pendingCount).toBe(0);
    events$.next(new NavigationEnd(1, '/a', '/redirected'));
    expect(service.pendingCount).toBe(1);
  });

  it('records a repeated url once', () => {
    service.record('/a');
    service.record('/a');
    expect(service.pendingCount).toBe(1);
  });

  it('forgets earlier views when a signed-out screen is opened', () => {
    service.record('/a');
    localStorage.removeItem('access_token');
    service.record('/login');
    expect(service.pendingCount).toBe(0);
  });

  it('caps the buffer, dropping the oldest', () => {
    vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false);
    record(SCREEN_VIEW_MAX_BUFFERED + 5);
    expect(service.pendingCount).toBe(SCREEN_VIEW_MAX_BUFFERED);
  });

  it('sends a batch as soon as one is full, and the rest later', async () => {
    record(SCREEN_VIEW_BATCH_SIZE);
    await flushMicrotasks();
    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(JSON.parse(fetchMock.mock.calls[0][1].body).events).toHaveLength(SCREEN_VIEW_BATCH_SIZE);
    expect(service.pendingCount).toBe(0);
  });

  it('keeps sending while a full batch remains after a flush completes', async () => {
    vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false);
    record(SCREEN_VIEW_BATCH_SIZE * 2 - 1);
    vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(true);
    service.flush(false);
    record(2);
    await flushMicrotasks();
    expect(fetchMock.mock.calls.length).toBeGreaterThanOrEqual(2);
  });

  it('flushes everything at once when the tab is hidden, in larger batches', async () => {
    service.start();
    vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false);
    record(SCREEN_VIEW_UNLOAD_BATCH_SIZE + 3);
    vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(true);
    Object.defineProperty(document, 'visibilityState', { value: 'hidden', configurable: true });
    document.dispatchEvent(new Event('visibilitychange'));
    await flushMicrotasks();
    Reflect.deleteProperty(document, 'visibilityState');
    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(service.pendingCount).toBe(0);
  });

  it('flushes on pagehide and does not flush when the tab becomes visible', async () => {
    service.start();
    service.record('/a');
    document.dispatchEvent(new Event('visibilitychange'));
    expect(fetchMock).not.toHaveBeenCalled();
    window.dispatchEvent(new Event('pagehide'));
    await flushMicrotasks();
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it('keeps events while offline and drops them when the session ended', async () => {
    const online = vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false);
    service.record('/a');
    service.flush(false);
    expect(fetchMock).not.toHaveBeenCalled();
    expect(service.pendingCount).toBe(1);
    online.mockReturnValue(true);
    localStorage.removeItem('access_token');
    service.flush(false);
    expect(service.pendingCount).toBe(0);
  });

  it('does nothing when there is nothing to send', () => {
    service.flush(false);
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('pauses after a 429 and resumes after the pause', async () => {
    fetchMock.mockResolvedValue({ status: 429 });
    service.record('/a');
    service.flush(false);
    await flushMicrotasks();
    service.record('/b');
    service.flush(false);
    expect(fetchMock).toHaveBeenCalledTimes(1);
    vi.advanceTimersByTime(SCREEN_VIEW_RATE_LIMIT_PAUSE_MS + 1);
    service.flush(false);
    await flushMicrotasks();
    expect(fetchMock).toHaveBeenCalledTimes(2);
  });

  it('drops a batch silently when the network fails', async () => {
    fetchMock.mockRejectedValue(new Error('offline'));
    service.record('/a');
    service.flush(false);
    await flushMicrotasks();
    expect(service.pendingCount).toBe(0);
  });

  it('does not start a second flush while one is in flight', async () => {
    let release: (v: { status: number }) => void = () => undefined;
    fetchMock.mockReturnValue(new Promise((r) => (release = r)));
    service.record('/a');
    service.flush(false);
    service.record('/b');
    service.flush(false);
    expect(fetchMock).toHaveBeenCalledTimes(1);
    release({ status: 200 });
    await flushMicrotasks();
  });

  it('falls back to a generated event id when crypto.randomUUID is unavailable', () => {
    vi.stubGlobal('crypto', undefined);
    service.record('/a');
    expect(service.pendingCount).toBe(1);
  });

  it('stops listening and clears its buffer on destroy', () => {
    service.start();
    service.record('/a');
    service.ngOnDestroy();
    events$.next(new NavigationEnd(1, '/b', '/b'));
    expect(service.pendingCount).toBe(0);
  });
});
