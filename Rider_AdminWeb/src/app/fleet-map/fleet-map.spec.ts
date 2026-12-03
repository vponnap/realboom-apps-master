import { ChangeDetectorRef, ElementRef } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { AdminMapService } from '../shared/map/admin-map.service';
import { ApiErrorService } from '../shared/services/api-error.service';
import { FLEET_MAP_POLL_MS, FLEET_MAP_STALE_MARKER_STYLE } from './fleet-map.constants';
import { FleetMap } from './fleet-map';
import { LiveDriver, LiveDriversPage } from './fleet-map.models';
import { FleetMapService } from './fleet-map.service';

// The map library needs a real browser surface; the map the component draws on is a fake that records what it was asked.
interface DrawnMarker {
  point: readonly [number, number];
  style: Record<string, unknown>;
  tooltip: unknown;
  openTooltip: ReturnType<typeof vi.fn>;
}

const drawn: DrawnMarker[] = [];
const layer = {
  addMarker: vi.fn((point: readonly [number, number], style: Record<string, unknown>, options?: { tooltip?: unknown }) => {
    const marker = { point, style, tooltip: options?.tooltip, openTooltip: vi.fn() };
    drawn.push(marker);
    return marker;
  }),
  addPolygon: vi.fn(),
  addCircle: vi.fn(),
  clear: vi.fn(),
};
const fakeMap = {
  provider: 'osm' as const,
  setView: vi.fn(),
  getZoom: vi.fn(() => 5),
  fitBounds: vi.fn(),
  createLayer: vi.fn(() => layer),
  onClick: vi.fn(),
  resize: vi.fn(),
  destroy: vi.fn(),
};

const NOW = 1_700_000_000_000;

function driver(id: string, over: Partial<LiveDriver> = {}): LiveDriver {
  return { driverId: id, latitude: 12.97, longitude: 77.59, lastSeenMs: NOW - 5_000, ...over };
}

function page(items: LiveDriver[]): LiveDriversPage {
  return { items, page: 0, size: 200, total: items.length, activeWithinSeconds: 120, generatedAtMs: NOW };
}

describe('FleetMap', () => {
  let service: { liveDrivers: ReturnType<typeof vi.fn> };
  let errors: { messageFor: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    vi.useFakeTimers();
    drawn.length = 0;
    [layer.addMarker, layer.clear, fakeMap.setView, fakeMap.fitBounds, fakeMap.createLayer, fakeMap.destroy].forEach((fn) => fn.mockClear());
    service = { liveDrivers: vi.fn(() => of(page([driver('d1'), driver('d2')]))) };
    errors = { messageFor: vi.fn(() => 'load failed') };
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: FleetMapService, useValue: service },
        { provide: ApiErrorService, useValue: errors },
        { provide: AdminMapService, useValue: { create: vi.fn(() => Promise.resolve(fakeMap)) } },
        { provide: ChangeDetectorRef, useValue: { markForCheck: vi.fn() } },
      ],
    });
  });

  afterEach(() => vi.useRealTimers());

  /** The component with its map host in place, started the way Angular starts it. */
  async function create(): Promise<FleetMap> {
    const c = TestBed.runInInjectionContext(() => new FleetMap());
    (c as unknown as { mapHost: ElementRef<HTMLElement> }).mapHost = new ElementRef(document.createElement('div'));
    c.ngOnInit();
    c.ngAfterViewInit();
    await flushMap();
    return c;
  }

  /** Lets the map the component asked for arrive (it is created asynchronously). */
  async function flushMap(): Promise<void> {
    await Promise.resolve();
    await Promise.resolve();
  }

  it('asks for the first page (zero-based) with the default window', async () => {
    const c = await create();

    expect(service.liveDrivers).toHaveBeenCalledWith(0, 200, 120);
    expect(c.drivers).toHaveLength(2);
    expect(c.total).toBe(2);
    c.ngOnDestroy();
  });

  it('draws one marker per driver and fits the map once, not on every refresh', async () => {
    const c = await create();

    expect(drawn).toHaveLength(2);
    expect(fakeMap.fitBounds).toHaveBeenCalledTimes(1);

    vi.advanceTimersByTime(FLEET_MAP_POLL_MS);
    expect(service.liveDrivers).toHaveBeenCalledTimes(2);
    expect(fakeMap.fitBounds).toHaveBeenCalledTimes(1);
    c.ngOnDestroy();
  });

  it('fits again after the admin changes the filter', async () => {
    const c = await create();

    c.activeWithin = 300;
    c.onFilter();

    expect(service.liveDrivers).toHaveBeenLastCalledWith(0, 200, 300);
    expect(fakeMap.fitBounds).toHaveBeenCalledTimes(2);
    c.ngOnDestroy();
  });

  it('does not draw a driver with impossible coordinates', async () => {
    service.liveDrivers.mockReturnValue(of(page([driver('ok'), driver('bad', { latitude: 123 }), driver('nan', { longitude: NaN })])));

    const c = await create();

    expect(c.drivers.map((d) => d.driverId)).toEqual(['ok']);
    expect(drawn).toHaveLength(1);
    c.ngOnDestroy();
  });

  it('draws a driver that has not reported for a while as stale', async () => {
    service.liveDrivers.mockReturnValue(of(page([driver('fresh'), driver('old', { lastSeenMs: NOW - 120_000 })])));

    const c = await create();

    expect(drawn[0].style['fillColor']).not.toBe(FLEET_MAP_STALE_MARKER_STYLE.fillColor);
    expect(drawn[1].style['fillColor']).toBe(FLEET_MAP_STALE_MARKER_STYLE.fillColor);
    c.ngOnDestroy();
  });

  it('shows a driver id as plain text so it can never be read as HTML', async () => {
    service.liveDrivers.mockReturnValue(of(page([driver('<img src=x onerror=alert(1)>')])));

    const c = await create();

    const tooltip = drawn[0].tooltip as HTMLElement;
    expect(tooltip).toBeInstanceOf(HTMLElement);
    expect(tooltip.querySelector('img')).toBeNull();
    expect(tooltip.textContent).toContain('<img src=x onerror=alert(1)>');
    c.ngOnDestroy();
  });

  it('keeps the drivers on screen and reports a failed refresh', async () => {
    const c = await create();
    service.liveDrivers.mockReturnValue(throwError(() => new Error('down')));

    c.load(true);

    expect(c.errorMessage).toBe('load failed');
    expect(c.drivers).toHaveLength(2);
    c.ngOnDestroy();
  });

  it('centres on a driver chosen from the list and opens its label', async () => {
    const c = await create();

    c.focus(c.drivers[1]);

    expect(fakeMap.setView).toHaveBeenLastCalledWith([12.97, 77.59], expect.any(Number));
    expect(drawn[1].openTooltip).toHaveBeenCalledTimes(1);
    c.ngOnDestroy();
  });

  it('pages and resizes, fitting the map again', async () => {
    const c = await create();
    c.onPage(2);
    expect(service.liveDrivers).toHaveBeenLastCalledWith(1, 200, 120);
    expect(fakeMap.fitBounds).toHaveBeenCalledTimes(2);
    c.onPageSize(500);
    expect(c.page).toBe(1);
    expect(service.liveDrivers).toHaveBeenLastCalledWith(0, 500, 120);
    expect(fakeMap.fitBounds).toHaveBeenCalledTimes(3);
    c.ngOnDestroy();
  });

  it('does not fit the map when there are no drivers', async () => {
    service.liveDrivers.mockReturnValue(of(page([])));
    const c = await create();
    expect(fakeMap.fitBounds).not.toHaveBeenCalled();
    expect(c.total).toBe(0);
    c.ngOnDestroy();
  });

  it('names window options and computes how long ago a driver was seen', async () => {
    const c = await create();
    expect(c.windowKey(120)).toBe('adminFleetMap.window.120');
    expect(c.seenAgo(driver('d1'))).toBe(5);
    expect(c.stale(driver('d1'))).toBe(false);
    expect(c.stale(driver('old', { lastSeenMs: NOW - 300_000 }))).toBe(true);
    c.ngOnDestroy();
  });

  it('renders the position and last-seen cells, and leaves plain fields to the table', async () => {
    const c = await create();
    const col = (key: string) => c.columns.find((x) => x.key === key)!;
    expect(col('latitude').render!(driver('d1'))).toBe('12.9700, 77.5900');
    expect(col('lastSeenMs').render!(driver('d1'))).toBe('adminFleetMap.seenAgo');
    expect(col('lastSeenMs').render!(driver('old', { lastSeenMs: NOW - 300_000 }))).toBe('adminFleetMap.seenAgo · adminFleetMap.stale');
    expect(col('driverId').render).toBeUndefined();
    c.ngOnDestroy();
  });

  it('rebuilds the columns when the language changes', async () => {
    const c = await create();
    const before = c.columns;
    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('xx', {});
    translate.use('xx');
    expect(c.columns).not.toBe(before);
    expect(c.columns).toHaveLength(before.length);
    c.ngOnDestroy();
  });

  it('ignores focus for an unknown driver or before the map exists', async () => {
    const c = await create();
    c.focus(driver('unknown'));
    expect(fakeMap.setView).not.toHaveBeenCalled();
    c.ngOnDestroy();
    c.focus(driver('d1'));
    expect(drawn[0].openTooltip).not.toHaveBeenCalled();
  });

  it('loads drivers without drawing when the map is not ready yet', async () => {
    const c = TestBed.runInInjectionContext(() => new FleetMap());
    c.ngOnInit();
    expect(c.drivers).toHaveLength(2);
    expect(drawn).toHaveLength(0);
    c.ngOnDestroy();
  });

  it('removes the map and stops refreshing when the screen is closed', async () => {
    const c = await create();

    c.ngOnDestroy();
    vi.advanceTimersByTime(FLEET_MAP_POLL_MS * 4);

    expect(fakeMap.destroy).toHaveBeenCalledTimes(1);
    expect(service.liveDrivers).toHaveBeenCalledTimes(1);
  });

  it('releases a map that arrives after the screen was already closed', async () => {
    const c = TestBed.runInInjectionContext(() => new FleetMap());
    (c as unknown as { mapHost: ElementRef<HTMLElement> }).mapHost = new ElementRef(document.createElement('div'));
    c.ngOnInit();
    c.ngAfterViewInit();
    c.ngOnDestroy();

    await flushMap();

    expect(fakeMap.destroy).toHaveBeenCalledTimes(1);
    expect(layer.addMarker).not.toHaveBeenCalled();
  });
});
