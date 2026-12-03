import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, NavigationEnd, Router } from '@angular/router';
import { Subject } from 'rxjs';
import { vi } from 'vitest';
import { environment } from '../../../environments/environment';
import { SCREEN_VIEWS_PATH } from '../constants/screen-view.constants';
import { ScreenViewService, resolveScreenKey, screenFeature } from './screen-view.service';

function chain(...segments: Array<string | { path: string; data: Record<string, unknown> }>): ActivatedRouteSnapshot {
  let child: ActivatedRouteSnapshot | null = null;
  for (const seg of [...segments].reverse()) {
    const cfg = typeof seg === 'string' ? { path: seg } : seg;
    child = { routeConfig: cfg, firstChild: child } as unknown as ActivatedRouteSnapshot;
  }
  return { routeConfig: null, firstChild: child } as unknown as ActivatedRouteSnapshot;
}

describe('screenFeature', () => {
  it('uses the first two segments for admin keys and the first one otherwise', () => {
    expect(screenFeature('admin.wallet.journals')).toBe('admin.wallet');
    expect(screenFeature('admin.wallet')).toBe('admin.wallet');
    expect(screenFeature('agent.wallet.load')).toBe('agent');
    expect(screenFeature('agent')).toBe('agent');
    expect(screenFeature('administrator.x')).toBe('administrator');
  });

  it('resolves a route-declared key', () => {
    const root = chain('admin', { path: 'journals', data: { screenKey: 'admin.wallet.journals' } });
    expect(resolveScreenKey(root, '/admin/journals')).toBe('admin.wallet.journals');
  });
});

describe('ScreenViewService', () => {
  let events$: Subject<unknown>;
  let snapshotRoot: ActivatedRouteSnapshot;
  let service: ScreenViewService;
  let fetchMock: ReturnType<typeof vi.fn>;

  const nav = (url: string) => events$.next(new NavigationEnd(1, url, url));
  const flushMicrotasks = () => Promise.resolve().then(() => Promise.resolve());

  beforeEach(() => {
    vi.useFakeTimers();
    localStorage.setItem('access_token', 'tkn');
    events$ = new Subject<unknown>();
    snapshotRoot = chain('admin', { path: 'journals', data: { screenKey: 'admin.wallet.journals' } });
    fetchMock = vi.fn().mockResolvedValue({ status: 200 });
    vi.stubGlobal('fetch', fetchMock);
    TestBed.configureTestingModule({
      providers: [
        { provide: Router, useValue: { events: events$, routerState: { snapshot: { get root() { return snapshotRoot; } } } } },
      ],
    });
    service = TestBed.inject(ScreenViewService);
    service.start();
  });

  afterEach(() => {
    service.ngOnDestroy();
    localStorage.clear();
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it('sends events under the WALLET_WEB channel with the admin feature', async () => {
    nav('/admin/journals');
    snapshotRoot = chain({ path: 'agent', data: { screenKey: 'agent.wallet' } });
    nav('/agent');
    vi.advanceTimersByTime(15_000);
    await flushMicrotasks();

    expect(fetchMock).toHaveBeenCalledTimes(1);
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe(`${environment.gatewayUrl}${SCREEN_VIEWS_PATH}`);
    expect(init.headers['Authorization']).toBe('Bearer tkn');
    const events = JSON.parse(init.body).events as Array<Record<string, unknown>>;
    expect(events.map((e) => [e['screenKey'], e['appChannel'], e['feature']])).toEqual([
      ['admin.wallet.journals', 'WALLET_WEB', 'admin.wallet'],
      ['agent.wallet', 'WALLET_WEB', 'agent'],
    ]);
    expect(events[1]['details']).toEqual({ platform: 'web', previousScreenKey: 'admin.wallet.journals' });
  });

  it('records nothing while signed out', async () => {
    localStorage.removeItem('access_token');
    nav('/login');
    expect(service.pendingCount).toBe(0);
    vi.advanceTimersByTime(15_000);
    await flushMicrotasks();
    expect(fetchMock).not.toHaveBeenCalled();
  });
});
