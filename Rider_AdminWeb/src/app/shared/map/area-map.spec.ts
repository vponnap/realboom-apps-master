import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MapPoint } from './admin-map.models';
import { AdminMapService } from './admin-map.service';
import { AREA_DRAFT_POLYGON_STYLE, AREA_PICKUP_MARKER_STYLE, METERS_PER_KM } from './area-map.constants';
import { AreaMap } from './area-map';
import { AreaMapShape } from './area-map.models';

function fakeMap() {
  let click: (p: MapPoint) => void = () => undefined;
  const layer = {
    addMarker: vi.fn((_p: unknown, _s: unknown, _o?: unknown) => ({ openTooltip: vi.fn() })),
    addPolygon: vi.fn((_p: unknown, _s: unknown, _o?: unknown) => undefined),
    addCircle: vi.fn((_c: unknown, _r: number, _s: unknown) => undefined),
    clear: vi.fn(),
  };
  const map = {
    provider: 'osm' as const,
    setView: vi.fn(),
    getZoom: vi.fn(() => 11),
    getBounds: vi.fn(() => null),
    fitBounds: vi.fn(),
    createLayer: vi.fn(() => layer),
    onClick: vi.fn((h: (p: MapPoint) => void) => (click = h)),
    resize: vi.fn(),
    destroy: vi.fn(),
  };
  return { map, layer, click: (p: MapPoint) => click(p) };
}

@Component({
  standalone: true,
  imports: [AreaMap],
  template: `<app-area-map [shapes]="shapes" [fitPoints]="fit" ariaLabel="Map" (pointClick)="clicked = $event"></app-area-map>`,
})
class Host {
  shapes: AreaMapShape[] = [];
  fit: MapPoint[] = [];
  clicked: MapPoint | null = null;
}

describe('AreaMap', () => {
  const create = vi.fn();

  beforeEach(() => {
    vi.useFakeTimers();
    create.mockReset();
    TestBed.configureTestingModule({ imports: [Host], providers: [{ provide: AdminMapService, useValue: { create } }] });
  });

  afterEach(() => vi.useRealTimers());

  it('draws shapes as plain-text labels, fits the view and reports clicks', async () => {
    const fake = fakeMap();
    create.mockResolvedValue(fake.map);
    const fixture = TestBed.createComponent(Host);
    fixture.componentInstance.shapes = [
      { kind: 'polygon', points: [[1, 1], [1, 2], [2, 2]], style: AREA_DRAFT_POLYGON_STYLE, label: '<b>x</b>' },
      { kind: 'polygon', points: [[1, 1]], style: AREA_DRAFT_POLYGON_STYLE },
      { kind: 'polygon', points: [[1, 1], [1, 2], [2, 2]], style: AREA_DRAFT_POLYGON_STYLE },
      { kind: 'circle', center: [1, 1], radiusKm: 2, style: AREA_DRAFT_POLYGON_STYLE },
      { kind: 'circle', center: [1, 1], radiusKm: 0, style: AREA_DRAFT_POLYGON_STYLE },
      { kind: 'marker', point: [1, 1], style: AREA_PICKUP_MARKER_STYLE, label: 'P', permanent: true },
      { kind: 'marker', point: [2, 2], style: AREA_PICKUP_MARKER_STYLE },
    ];
    fixture.componentInstance.fit = [[1, 1], [2, 2]];
    fixture.detectChanges();
    await vi.advanceTimersByTimeAsync(100);

    expect(fake.layer.addPolygon).toHaveBeenCalledTimes(2);
    const popup = fake.layer.addPolygon.mock.calls[0][2] as { popup: HTMLElement };
    expect(popup.popup.textContent).toBe('<b>x</b>');
    expect(popup.popup.querySelector('b')).toBeNull();
    expect(fake.layer.addCircle).toHaveBeenCalledWith([1, 1], 2 * METERS_PER_KM, AREA_DRAFT_POLYGON_STYLE);
    expect(fake.layer.addCircle).toHaveBeenCalledTimes(1);
    expect(fake.layer.addMarker).toHaveBeenCalledTimes(2);
    expect((fake.layer.addMarker.mock.calls[0][2] as { permanentTooltip: boolean }).permanentTooltip).toBe(true);
    expect(fake.map.fitBounds).toHaveBeenCalledTimes(1);
    expect(fake.map.resize).toHaveBeenCalled();

    fake.click([5, 6]);
    expect(fixture.componentInstance.clicked).toEqual([5, 6]);

    // new inputs redraw and refit; an empty fit list leaves the view alone
    fixture.componentInstance.shapes = [];
    fixture.componentInstance.fit = [];
    fixture.detectChanges();
    expect(fake.layer.clear).toHaveBeenCalledTimes(2);
    expect(fake.map.fitBounds).toHaveBeenCalledTimes(1);

    fixture.destroy();
    expect(fake.map.destroy).toHaveBeenCalled();
  });

  it('ignores input changes before the map exists and releases a map that arrives after destroy', async () => {
    const fake = fakeMap();
    let resolve: (m: typeof fake.map) => void = () => undefined;
    create.mockReturnValue(new Promise((r) => (resolve = r)));
    const fixture = TestBed.createComponent(Host);
    fixture.componentInstance.shapes = [{ kind: 'marker', point: [1, 1], style: AREA_PICKUP_MARKER_STYLE }];
    fixture.detectChanges();
    const child = fixture.debugElement.children[0].componentInstance as AreaMap;
    expect(child.ready).toBe(false);
    fixture.destroy();
    resolve(fake.map);
    await vi.advanceTimersByTimeAsync(10);
    expect(fake.map.destroy).toHaveBeenCalled();
    expect(fake.layer.addMarker).not.toHaveBeenCalled();
  });
});
