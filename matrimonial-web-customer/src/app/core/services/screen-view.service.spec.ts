import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, NavigationEnd, NavigationStart, Router } from '@angular/router';
import { Subject } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { environment } from '../../../environments/environment';
import {
  SCREEN_VIEW_BATCH_SIZE,
  SCREEN_VIEW_FLUSH_INTERVAL_MS,
  SCREEN_VIEW_MAX_BUFFERED,
  SCREEN_VIEW_RATE_LIMIT_PAUSE_MS,
} from '../constants/screen-view.constants';
import { ScreenViewService, resolveScreenKey, sanitizePathToKey, screenFeature } from './screen-view.service';
import { SessionStore } from './session-store.service';

function route(path: string | undefined, data?: Record<string, unknown>, child?: ActivatedRouteSnapshot): ActivatedRouteSnapshot {
  return { routeConfig: path === undefined ? null : { path, data }, firstChild: child ?? null } as unknown as ActivatedRouteSnapshot;
}

describe('screen key helpers', () => {
  it('sanitises a path into a dotted key and collapses ids', () => {
    expect(sanitizePathToKey('/Members/Detail/123456?x=1#top')).toBe('members.detail.id');
    expect(sanitizePathToKey('/a/3f2c9a1b-aaaa')).toBe('a.id');
    expect(sanitizePathToKey('/')).toBe('root');
    expect(sanitizePathToKey('/we ird/pa$th')).toBe('we_ird.pa_th');
  });

  it('prefixes a key that does not start with a letter and caps its length', () => {
    expect(sanitizePathToKey('/_x')).toBe('screen._x');
    const long = sanitizePathToKey('/' + 'a'.repeat(150));
    expect(long.length).toBe(100);
    expect(sanitizePathToKey('/' + 'a'.repeat(99) + '/b')).toBe('a'.repeat(99));
  });

  it('prefers the deepest explicit screenKey', () => {
    const tree = route('p', { screenKey: 'outer.key' }, route('c', { screenKey: 'inner.key' }));
    expect(resolveScreenKey(tree, '/p/c')).toBe('inner.key');
  });

  it('keeps an outer key when a deeper route declares none, and ignores an invalid key', () => {
    expect(resolveScreenKey(route('p', { screenKey: 'outer.key' }, route('c')), '/p/c')).toBe('outer.key');
    expect(resolveScreenKey(route('p', { screenKey: 'Bad Key' }), '/p')).toBe('p');
  });

  it('maps known route templates, then falls back to the url', () => {
    expect(resolveScreenKey(route('home'), '/home')).toBe('home.dashboard');
    expect(resolveScreenKey(route('login'), '/login')).toBe('auth.login');
    expect(resolveScreenKey(null, '/foo/bar')).toBe('foo.bar');
    expect(resolveScreenKey(route(undefined), '/zed')).toBe('zed');
  });

  it('takes the feature from the first segment, or two for admin keys', () => {
    expect(screenFeature('home.dashboard')).toBe('home');
    expect(screenFeature('admin.users.list')).toBe('admin.users');
  });
});

describe('ScreenViewService', () => {
  let events: Subject<unknown>;
  let token: string | null;
  let service: ScreenViewService;
  let fetchMock: ReturnType<typeof vi.fn>;
  let snapshotRoot: ActivatedRouteSnapshot | null;

  beforeEach(() => {
    vi.useFakeTimers();
    events = new Subject();
    token = 'tok';
    snapshotRoot = route('home');
    fetchMock = vi.fn().mockResolvedValue({ status: 200 });
    vi.stubGlobal('fetch', fetchMock);
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        { provide: Router, useValue: { events, get routerState() { return { snapshot: { root: snapshotRoot } }; } } },
        { provide: SessionStore, useValue: { get accessToken() { return token; } } },
      ],
    });
    service = TestBed.inject(ScreenViewService);
  });
  afterEach(() => {
    service.ngOnDestroy();
    vi.useRealTimers();
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  const body = (call = 0) => JSON.parse(fetchMock.mock.calls[call][1].body).events;

  it('records a navigation as a CUSTOMER_APP screen view, linking the previous screen', async () => {
    service.start();
    events.next(new NavigationEnd(1, '/home', '/home'));
    snapshotRoot = route('login');
    events.next(new NavigationEnd(2, '/login', '/login'));
    expect(service.pendingCount).toBe(2);
    service.flush(false);
    await vi.waitFor(() => expect(fetchMock).toHaveBeenCalled());
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe(`${environment.gatewayUrl}/v1/audit/screen-views`);
    expect(init.headers.Authorization).toBe('Bearer tok');
    expect(init.keepalive).toBe(true);
    const sent = body();
    expect(sent.map((e: { screenKey: string }) => e.screenKey)).toEqual(['home.dashboard', 'auth.login']);
    expect(sent[0]).toMatchObject({ appChannel: 'CUSTOMER_APP', feature: 'home', details: { platform: 'web' } });
    expect(sent[1].details.previousScreenKey).toBe('home.dashboard');
  });

  it('ignores non-navigation-end events and repeats of the same url', () => {
    service.start();
    events.next(new NavigationStart(1, '/home'));
    events.next(new NavigationEnd(1, '/home', '/home'));
    events.next(new NavigationEnd(2, '/home', '/home'));
    expect(service.pendingCount).toBe(1);
  });

  it('start is idempotent', () => {
    service.start();
    service.start();
    events.next(new NavigationEnd(1, '/home', '/home'));
    expect(service.pendingCount).toBe(1);
  });

  it('drops pre-login screens and sends nothing while signed out', () => {
    token = null;
    service.record('/login');
    expect(service.pendingCount).toBe(0);
    service.flush(false);
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('clears the buffer when the member signs out before a flush', () => {
    service.record('/a');
    token = null;
    service.flush(false);
    expect(service.pendingCount).toBe(0);
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('flushes automatically when a batch is full', async () => {
    for (let i = 0; i < SCREEN_VIEW_BATCH_SIZE; i++) service.record(`/p${i}`);
    await vi.waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(1));
    expect(body()).toHaveLength(SCREEN_VIEW_BATCH_SIZE);
    expect(service.pendingCount).toBe(0);
  });

  it('caps the buffer, dropping the oldest events', () => {
    fetchMock.mockReturnValue(new Promise(() => undefined));
    const offline = vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false);
    for (let i = 0; i < SCREEN_VIEW_MAX_BUFFERED + 30; i++) service.record(`/p${i}`);
    expect(service.pendingCount).toBe(SCREEN_VIEW_MAX_BUFFERED);
    offline.mockRestore();
  });

  it('keeps events while offline', () => {
    vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false);
    service.record('/a');
    service.flush(false);
    expect(service.pendingCount).toBe(1);
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('does nothing when the buffer is empty', () => {
    service.flush(false);
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('flushes on the timer', async () => {
    service.start();
    service.record('/a');
    await vi.advanceTimersByTimeAsync(SCREEN_VIEW_FLUSH_INTERVAL_MS);
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it('flushes everything when the tab is hidden, and on pagehide', async () => {
    service.start();
    service.record('/a');
    vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('hidden');
    document.dispatchEvent(new Event('visibilitychange'));
    await vi.waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(1));
    service.record('/b');
    window.dispatchEvent(new Event('pagehide'));
    await vi.waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2));
  });

  it('does not flush on a visibility change to visible', () => {
    service.start();
    service.record('/a');
    vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('visible');
    document.dispatchEvent(new Event('visibilitychange'));
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('pauses sending for a while after a 429', async () => {
    fetchMock.mockResolvedValueOnce({ status: 429 });
    service.record('/a');
    service.flush(false);
    await vi.waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(1));
    await vi.advanceTimersByTimeAsync(0);
    service.record('/b');
    service.flush(false);
    expect(fetchMock).toHaveBeenCalledTimes(1);
    vi.advanceTimersByTime(SCREEN_VIEW_RATE_LIMIT_PAUSE_MS + 1);
    service.flush(false);
    await vi.waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2));
  });

  it('drops a batch silently when the network fails', async () => {
    fetchMock.mockRejectedValueOnce(new Error('offline'));
    service.record('/a');
    service.flush(false);
    await vi.waitFor(() => expect(fetchMock).toHaveBeenCalled());
    await vi.advanceTimersByTimeAsync(0);
    expect(service.pendingCount).toBe(0);
  });

  it('does not start a second flush while one is in flight, but an unload flush may', async () => {
    let release: (v: unknown) => void = () => undefined;
    fetchMock.mockReturnValueOnce(new Promise((r) => (release = r)));
    service.record('/a');
    service.flush(false);
    service.record('/b');
    service.flush(false);
    expect(fetchMock).toHaveBeenCalledTimes(1);
    service.flush(true);
    expect(fetchMock).toHaveBeenCalledTimes(2);
    release({ status: 200 });
    await vi.advanceTimersByTimeAsync(0);
  });

  it('sends the rest in batches when a flush leaves a full batch behind', async () => {
    fetchMock.mockReturnValue(new Promise((r) => setTimeout(() => r({ status: 200 }), 10)));
    service.record('/first');
    service.flush(false);
    for (let i = 0; i < SCREEN_VIEW_BATCH_SIZE; i++) service.record(`/q${i}`);
    await vi.advanceTimersByTimeAsync(20);
    expect(fetchMock.mock.calls.length).toBeGreaterThanOrEqual(2);
  });

  it('falls back to a generated id when crypto.randomUUID is unavailable', () => {
    vi.spyOn(crypto, 'randomUUID').mockImplementation(() => {
      throw new Error('insecure context');
    });
    service.record('/a');
    service.flush(false);
    const headers = fetchMock.mock.calls[0][1].headers;
    expect(headers['X-Correlation-Id']).toMatch(/^[0-9a-z]+-[0-9a-z]+-[0-9a-z]+$/);
  });

  it('stops listening and clears the buffer on destroy', () => {
    service.start();
    service.record('/a');
    service.ngOnDestroy();
    expect(service.pendingCount).toBe(0);
    events.next(new NavigationEnd(9, '/z', '/z'));
    expect(service.pendingCount).toBe(0);
  });

  it('never throws when the router state is unavailable', () => {
    const router = TestBed.inject(Router) as unknown as { events: unknown };
    Object.defineProperty(router, 'routerState', { get: () => { throw new Error('boom'); } });
    expect(() => service.record('/a')).not.toThrow();
  });
});
