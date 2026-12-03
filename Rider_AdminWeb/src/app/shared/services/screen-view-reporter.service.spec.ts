import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { Subject } from 'rxjs';
import { NavigationEnd } from '@angular/router';
import { sanitiseScreenKey, ScreenViewReporter } from './screen-view-reporter.service';
import { ADMIN_SCREEN_KEYS, withScreenKeys } from '../constants/screen-keys';

describe('sanitiseScreenKey', () => {
  it('treats a missing url as empty', () => {
    expect(sanitiseScreenKey(undefined as unknown as string)).toBeNull();
  });

  it('produces valid dotted keys and replaces id-like segments', () => {
    expect(sanitiseScreenKey('/rides/12345/details?x=1#top')).toBe('admin.rides.id.details');
    expect(sanitiseScreenKey('/Some Page/Sub_Page')).toBe('admin.some-page.sub_page');
    expect(sanitiseScreenKey('/drivers/3f2b8c1e-1234-4abc-9def-0123456789ab')).toBe('admin.drivers.id');
  });

  it('returns null for empty paths and caps the length', () => {
    expect(sanitiseScreenKey('/')).toBeNull();
    const long = sanitiseScreenKey('/' + 'a'.repeat(300));
    expect(long!.length).toBeLessThanOrEqual(100);
    expect(long).toMatch(/^[a-z][a-z0-9_-]*(\.[a-z0-9_-]+)*$/);
  });
});

describe('withScreenKeys', () => {
  it('adds screenKey to known paths and keeps other data', () => {
    const [a, b] = withScreenKeys([
      { path: 'audit-events', data: { permission: 'audit_events' } },
      { path: 'unknown' },
    ]);
    expect(a.data).toEqual({ permission: 'audit_events', screenKey: ADMIN_SCREEN_KEYS['audit-events'] });
    expect(b.data).toBeUndefined();
  });

  it('keeps every key valid for the backend format', () => {
    for (const key of Object.values(ADMIN_SCREEN_KEYS)) {
      expect(key).toMatch(/^[a-z][a-z0-9_-]*(\.[a-z0-9_-]+)*$/);
      expect(key.length).toBeLessThanOrEqual(100);
    }
  });
});

describe('ScreenViewReporter', () => {
  let reporter: ScreenViewReporter;
  let events$: Subject<unknown>;
  let fetchMock: ReturnType<typeof vi.fn>;
  let snapshotRoot: unknown;

  const nav = (url: string) => events$.next(new NavigationEnd(1, url, url));

  beforeEach(() => {
    events$ = new Subject();
    snapshotRoot = { data: {}, firstChild: { data: { screenKey: 'admin.finance' }, firstChild: null } };
    localStorage.setItem('access_token', 'tok');
    fetchMock = vi.fn().mockResolvedValue({ ok: true });
    vi.stubGlobal('fetch', fetchMock);
    TestBed.configureTestingModule({
      providers: [
        {
          provide: Router,
          useValue: { events: events$.asObservable(), routerState: { get snapshot() { return { root: snapshotRoot }; } } },
        },
      ],
    });
    reporter = TestBed.inject(ScreenViewReporter);
  });

  afterEach(() => {
    reporter.ngOnDestroy();
    localStorage.clear();
    vi.unstubAllGlobals();
  });

  it('queues the route screenKey on NavigationEnd and falls back to the sanitised path', () => {
    reporter.start();
    nav('/finance');
    expect(reporter.pending).toBe(1);
    snapshotRoot = { data: {}, firstChild: null };
    nav('/reports/42');
    expect(reporter.pending).toBe(2);
    reporter.flush();
    const body = JSON.parse(fetchMock.mock.calls[0][1].body);
    expect(body.events.map((e: { screenKey: string }) => e.screenKey)).toEqual(['admin.finance', 'admin.reports.id']);
    expect(body.events[0]).toMatchObject({ appChannel: 'ADMIN_WEB', feature: 'admin.finance' });
    expect(body.events[1].details).toEqual({ previousScreenKey: 'admin.finance' });
  });

  it('dedupes immediate repeats of the same screen', () => {
    reporter.record('admin.finance', 1000);
    reporter.record('admin.finance', 2000);
    expect(reporter.pending).toBe(1);
    reporter.record('admin.finance', 10_000);
    expect(reporter.pending).toBe(2);
  });

  it('sends with keepalive, bearer token and the screen-views URL, then empties the queue', () => {
    reporter.record('admin.dashboard');
    reporter.flush();
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toMatch(/\/v1\/audit\/screen-views$/);
    expect(init).toMatchObject({ method: 'POST', keepalive: true });
    expect(init.headers.Authorization).toBe('Bearer tok');
    expect(reporter.pending).toBe(0);
  });

  it('splits batches at 50 events', () => {
    for (let i = 0; i < 120; i++) reporter.record(`admin.screen-${i}`);
    // 50-event threshold auto-flushes; flush the remainder
    reporter.flush();
    const sizes = fetchMock.mock.calls.map((c) => JSON.parse(c[1].body).events.length);
    expect(Math.max(...sizes)).toBeLessThanOrEqual(50);
    expect(sizes.reduce((a: number, b: number) => a + b, 0)).toBe(120);
  });

  it('drops events when offline and does nothing when signed out', () => {
    const online = vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false);
    reporter.record('admin.dashboard');
    reporter.flush();
    expect(fetchMock).not.toHaveBeenCalled();
    expect(reporter.pending).toBe(0);
    online.mockRestore();

    localStorage.removeItem('access_token');
    reporter.record('admin.settings');
    expect(reporter.pending).toBe(0);
  });

  it('never throws when fetch fails or rejects', async () => {
    fetchMock.mockRejectedValueOnce(new Error('network'));
    reporter.record('admin.dashboard');
    expect(() => reporter.flush()).not.toThrow();
    fetchMock.mockImplementationOnce(() => {
      throw new Error('sync');
    });
    reporter.record('admin.settings', Date.now() + 100_000);
    expect(() => reporter.flush()).not.toThrow();
    await Promise.resolve();
  });

  it('stops listening after destroy', () => {
    reporter.start();
    reporter.ngOnDestroy();
    nav('/finance');
    expect(reporter.pending).toBe(0);
  });
  it('start is idempotent and the timer flushes the queue every interval', () => {
    vi.useFakeTimers();
    try {
      reporter.start();
      reporter.start();
      nav('/finance');
      expect(reporter.pending).toBe(1);
      vi.advanceTimersByTime(15_000);
      expect(fetchMock).toHaveBeenCalledTimes(1);
      expect(reporter.pending).toBe(0);
    } finally {
      vi.useRealTimers();
    }
  });

  it('flushes when the page is hidden (visibilitychange and pagehide) but not while it is visible', () => {
    reporter.start();
    const state = vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('visible');
    try {
      reporter.record('admin.dashboard');
      document.dispatchEvent(new Event('visibilitychange'));
      expect(fetchMock).not.toHaveBeenCalled();
      state.mockReturnValue('hidden');
      document.dispatchEvent(new Event('visibilitychange'));
      expect(fetchMock).toHaveBeenCalledTimes(1);
      reporter.record('admin.settings', Date.now() + 100_000);
      window.dispatchEvent(new Event('pagehide'));
      expect(fetchMock).toHaveBeenCalledTimes(2);
    } finally {
      state.mockRestore();
    }
  });

  it('resolves the key from the sanitised url when the router has no snapshot', () => {
    snapshotRoot = null;
    expect(reporter.resolveScreenKey('/reports/7')).toBe('admin.reports.id');
    expect(reporter.resolveScreenKey('/')).toBeNull();
  });

  it('ignores empty keys and navigations that produce no key', () => {
    reporter.record('');
    expect(reporter.pending).toBe(0);
    reporter.start();
    snapshotRoot = { data: {}, firstChild: null };
    nav('/');
    expect(reporter.pending).toBe(0);
  });

  it('swallows a router snapshot that throws during navigation', () => {
    reporter.start();
    snapshotRoot = { get data(): never { throw new Error('boom'); }, firstChild: null };
    expect(() => nav('/finance')).not.toThrow();
    expect(reporter.pending).toBe(0);
  });

  it('treats unreadable storage as signed out', () => {
    const spy = vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('denied');
    });
    try {
      reporter.record('admin.dashboard');
      expect(reporter.pending).toBe(0);
    } finally {
      spy.mockRestore();
    }
  });

  it('drops the queue when fetch is unavailable', () => {
    reporter.record('admin.dashboard');
    vi.stubGlobal('fetch', undefined);
    reporter.flush();
    expect(reporter.pending).toBe(0);
  });

  it('clears the queue if reading connectivity throws', () => {
    reporter.record('admin.dashboard');
    const spy = vi.spyOn(navigator, 'onLine', 'get').mockImplementation(() => {
      throw new Error('x');
    });
    try {
      reporter.flush();
    } finally {
      spy.mockRestore();
    }
    expect(reporter.pending).toBe(0);
  });

  it('flush on an empty queue does nothing', () => {
    reporter.flush();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('generates an id even without crypto.randomUUID', () => {
    vi.stubGlobal('crypto', {});
    reporter.record('admin.dashboard');
    reporter.flush();
    const id = JSON.parse(fetchMock.mock.calls[0][1].body).events[0].eventId as string;
    expect(id).toMatch(/^[a-z0-9]+-[a-z0-9]+$/);
  });

  it('swallows errors while recording', () => {
    const spy = vi.spyOn(Date.prototype, 'toISOString').mockImplementation(() => {
      throw new Error('x');
    });
    try {
      expect(() => reporter.record('admin.dashboard')).not.toThrow();
    } finally {
      spy.mockRestore();
    }
    expect(reporter.pending).toBe(0);
  });
});
