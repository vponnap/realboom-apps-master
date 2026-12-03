import { TestBed } from '@angular/core/testing';
import { vi } from 'vitest';
import { LEAFLET_MAP_FACTORY } from './admin-map.service';
import { LeafletAdminMap } from './leaflet-admin-map';

// Leaflet needs a real browser surface; replace it with spies that record what the adapter asked of it.
const leaflet = vi.hoisted(() => {
  const clickHandlers: Array<(event: { latlng: { lat: number; lng: number } }) => void> = [];
  const map = {
    setView: vi.fn(),
    getZoom: vi.fn(() => 7),
    getBounds: vi.fn(() => ({ getNorth: () => 4, getSouth: () => 1, getEast: () => 3, getWest: () => 2 })),
    fitBounds: vi.fn(),
    invalidateSize: vi.fn(),
    remove: vi.fn(),
    on: vi.fn((_name: string, handler: (event: { latlng: { lat: number; lng: number } }) => void) => clickHandlers.push(handler)),
  };
  map.setView.mockReturnValue(map);
  const group = { addTo: vi.fn(), clearLayers: vi.fn() };
  group.addTo.mockReturnValue(group);
  const shape = () => {
    const s: Record<string, ReturnType<typeof vi.fn>> = {};
    s['bindTooltip'] = vi.fn(() => s);
    s['bindPopup'] = vi.fn(() => s);
    s['on'] = vi.fn(() => s);
    s['addTo'] = vi.fn(() => s);
    s['openTooltip'] = vi.fn();
    return s;
  };
  return {
    map,
    group,
    clickHandlers,
    shapes: [] as Array<Record<string, ReturnType<typeof vi.fn>>>,
    shape,
    api: {
      map: vi.fn(() => map),
      tileLayer: vi.fn(() => ({ addTo: vi.fn() })),
      layerGroup: vi.fn(() => group),
      latLngBounds: vi.fn((points: unknown) => ({ points })),
      circleMarker: vi.fn(),
      polygon: vi.fn(),
      circle: vi.fn(),
    },
  };
});

vi.mock('leaflet', () => leaflet.api);

const HOST = document.createElement('div');
const OPTIONS = { center: [20, 78] as const, zoom: 5 };

describe('LeafletAdminMap', () => {
  beforeEach(() => {
    leaflet.shapes.length = 0;
    leaflet.clickHandlers.length = 0;
    Object.values(leaflet.api).forEach((fn) => fn.mockClear());
    Object.values(leaflet.map).forEach((fn) => fn.mockClear());
    leaflet.group.clearLayers.mockClear();
    const next = (): Record<string, ReturnType<typeof vi.fn>> => {
      const s = leaflet.shape();
      leaflet.shapes.push(s);
      return s;
    };
    leaflet.api.circleMarker.mockImplementation(next);
    leaflet.api.polygon.mockImplementation(next);
    leaflet.api.circle.mockImplementation(next);
  });

  it('is what the map service draws by default for OpenStreetMap, loaded on first use', async () => {
    const draw = TestBed.inject(LEAFLET_MAP_FACTORY);

    const map = await draw(HOST, OPTIONS);

    expect(map).toBeInstanceOf(LeafletAdminMap);
    expect(map.provider).toBe('osm');
    expect(leaflet.api.map).toHaveBeenCalledWith(HOST, expect.anything());
  });

  it('opens at the given view with the standard OpenStreetMap tiles by default', () => {
    const map = new LeafletAdminMap(HOST, OPTIONS);

    expect(map.provider).toBe('osm');
    expect(leaflet.api.map).toHaveBeenCalledWith(HOST, expect.objectContaining({ zoomControl: true }));
    expect(leaflet.map.setView).toHaveBeenCalledWith([20, 78], 5);
    expect(leaflet.api.tileLayer).toHaveBeenCalledWith(
      'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
      expect.objectContaining({ maxZoom: 19, subdomains: 'abc' }),
    );
  });

  it('uses the tiles a screen asks for', () => {
    new LeafletAdminMap(HOST, { ...OPTIONS, tiles: { url: 'https://t/{z}', attribution: 'a', maxZoom: 12, subdomains: 'xy' } });

    expect(leaflet.api.tileLayer).toHaveBeenCalledWith('https://t/{z}', { maxZoom: 12, attribution: 'a', subdomains: 'xy' });
  });

  it('moves, zooms and reports the zoom', () => {
    const map = new LeafletAdminMap(HOST, OPTIONS);
    leaflet.map.setView.mockClear();

    map.setView([1, 2], 9);

    expect(leaflet.map.setView).toHaveBeenCalledWith([1, 2], 9);
    expect(map.getZoom()).toBe(7);
  });

  it('fits the points with padding and a zoom limit, and ignores an empty list', () => {
    const map = new LeafletAdminMap(HOST, OPTIONS);

    map.fitBounds([[1, 2], [3, 4]], { padding: 30, maxZoom: 15 });
    map.fitBounds([]);

    expect(leaflet.map.fitBounds).toHaveBeenCalledTimes(1);
    expect(leaflet.map.fitBounds).toHaveBeenCalledWith(expect.anything(), { padding: [30, 30], maxZoom: 15 });
  });

  it('draws a marker with its tooltip and opens it on request', () => {
    const layer = new LeafletAdminMap(HOST, OPTIONS).createLayer();

    const marker = layer.addMarker([1, 2], { radius: 7, color: '#fff', fillColor: '#00f' }, { tooltip: 'D1' });
    marker.openTooltip();

    expect(leaflet.api.circleMarker).toHaveBeenCalledWith([1, 2], expect.objectContaining({ radius: 7, fillColor: '#00f' }));
    expect(leaflet.shapes[0]['bindTooltip']).toHaveBeenCalledWith('D1', undefined);
    expect(leaflet.shapes[0]['openTooltip']).toHaveBeenCalledTimes(1);
  });

  it('keeps a permanent tooltip open above the marker', () => {
    const layer = new LeafletAdminMap(HOST, OPTIONS).createLayer();

    layer.addMarker([1, 2], { radius: 4, color: '#fff' }, { tooltip: '1', permanentTooltip: true });

    expect(leaflet.shapes[0]['bindTooltip']).toHaveBeenCalledWith('1', { permanent: true, direction: 'top' });
  });

  it('gives a tooltip the style class it asks for', () => {
    const layer = new LeafletAdminMap(HOST, OPTIONS).createLayer();

    layer.addMarker([1, 2], { radius: 4, color: '#fff' }, { tooltip: '1', permanentTooltip: true, tooltipClassName: 'draft-point-label' });
    layer.addMarker([3, 4], { radius: 4, color: '#fff' }, { tooltip: '2', tooltipClassName: 'plain' });

    expect(leaflet.shapes[0]['bindTooltip']).toHaveBeenCalledWith('1', { permanent: true, direction: 'top', className: 'draft-point-label' });
    expect(leaflet.shapes[1]['bindTooltip']).toHaveBeenCalledWith('2', { className: 'plain' });
  });

  it('reports the visible part of the map', () => {
    expect(new LeafletAdminMap(HOST, OPTIONS).getBounds()).toEqual({ north: 4, south: 1, east: 3, west: 2 });
  });

  it('binds no tooltip when the marker has none', () => {
    const layer = new LeafletAdminMap(HOST, OPTIONS).createLayer();

    layer.addMarker([1, 2], { radius: 4, color: '#fff' });

    expect(leaflet.shapes[0]['bindTooltip']).not.toHaveBeenCalled();
  });

  it('draws a polygon with its popup and click handler', () => {
    const layer = new LeafletAdminMap(HOST, OPTIONS).createLayer();
    const onClick = vi.fn();
    const popup = document.createElement('b');

    layer.addPolygon([[1, 2], [3, 4], [5, 6]], { color: '#0f0', weight: 2, dashArray: '6 6' }, { popup, onClick });

    expect(leaflet.api.polygon).toHaveBeenCalledWith(
      [[1, 2], [3, 4], [5, 6]],
      expect.objectContaining({ color: '#0f0', weight: 2, dashArray: '6 6' }),
    );
    expect(leaflet.shapes[0]['bindPopup']).toHaveBeenCalledWith(popup);
    expect(leaflet.shapes[0]['on']).toHaveBeenCalledWith('click', onClick);
  });

  it('draws a plain polygon without a popup or handler', () => {
    new LeafletAdminMap(HOST, OPTIONS).createLayer().addPolygon([[1, 2], [3, 4], [5, 6]], { color: '#0f0' });

    expect(leaflet.shapes[0]['bindPopup']).not.toHaveBeenCalled();
    expect(leaflet.shapes[0]['on']).not.toHaveBeenCalled();
  });

  it('draws a circle in metres that does not react to the pointer', () => {
    new LeafletAdminMap(HOST, OPTIONS).createLayer().addCircle([1, 2], 2500, { color: '#f00', fillOpacity: 0.1 });

    expect(leaflet.api.circle).toHaveBeenCalledWith([1, 2], expect.objectContaining({ radius: 2500, interactive: false }));
  });

  it('clears a layer without touching the rest of the map', () => {
    const layer = new LeafletAdminMap(HOST, OPTIONS).createLayer();

    layer.clear();

    expect(leaflet.group.clearLayers).toHaveBeenCalledTimes(1);
    expect(leaflet.map.remove).not.toHaveBeenCalled();
  });

  it('reports the position of a click as [lat, lng]', () => {
    const map = new LeafletAdminMap(HOST, OPTIONS);
    const handler = vi.fn();

    map.onClick(handler);
    leaflet.clickHandlers[0]({ latlng: { lat: 12.5, lng: 77.5 } });

    expect(handler).toHaveBeenCalledWith([12.5, 77.5]);
  });

  it('tells the map its container changed size', () => {
    new LeafletAdminMap(HOST, OPTIONS).resize();

    expect(leaflet.map.invalidateSize).toHaveBeenCalledTimes(1);
  });

  it('removes the map and empties its layers when destroyed', () => {
    const map = new LeafletAdminMap(HOST, OPTIONS);
    map.createLayer();

    map.destroy();

    expect(leaflet.group.clearLayers).toHaveBeenCalledTimes(1);
    expect(leaflet.map.remove).toHaveBeenCalledTimes(1);
  });
});
