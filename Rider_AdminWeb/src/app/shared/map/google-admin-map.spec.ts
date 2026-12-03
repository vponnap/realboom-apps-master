import { vi } from 'vitest';
import { GoogleAdminMap } from './google-admin-map';
import { GoogleMapMouseEvent, GoogleMapsApi } from './google-maps.types';

type Listener = (event: GoogleMapMouseEvent) => void;

/** A stand-in for the Google Maps classes that records what the adapter asked of them. */
function fakeGoogle() {
  const created = {
    maps: [] as FakeMap[],
    markers: [] as FakeShape[],
    polygons: [] as FakeShape[],
    circles: [] as FakeShape[],
    infoWindows: [] as FakeInfoWindow[],
    bounds: [] as Array<{ extend: ReturnType<typeof vi.fn> }>,
  };
  class FakeShape {
    listeners = new Map<string, Listener>();
    setMap = vi.fn();
    constructor(public options: Record<string, unknown>) {}
    addListener(name: string, handler: Listener) {
      this.listeners.set(name, handler);
      return { remove: vi.fn() };
    }
  }
  class FakeMap extends FakeShape {
    zoom = 8;
    bounds: unknown = undefined;
    getBounds = vi.fn(() => this.bounds);
    setCenter = vi.fn();
    setZoom = vi.fn((z: number) => {
      this.zoom = z;
    });
    getZoom = vi.fn(() => this.zoom);
    fitBounds = vi.fn();
    constructor(
      public host: HTMLElement,
      options: Record<string, unknown>,
    ) {
      super(options);
      created.maps.push(this);
    }
  }
  class FakeInfoWindow {
    content: unknown;
    position: unknown;
    setContent = vi.fn((c: unknown) => (this.content = c));
    setPosition = vi.fn((p: unknown) => (this.position = p));
    open = vi.fn();
    close = vi.fn();
    constructor() {
      created.infoWindows.push(this);
    }
  }
  const idleHandlers: Array<() => void> = [];
  const api = {
    maps: {
      Map: FakeMap,
      LatLngBounds: class {
        extend = vi.fn();
        constructor() {
          created.bounds.push(this);
        }
      },
      Marker: class extends FakeShape {
        constructor(options: Record<string, unknown>) {
          super(options);
          created.markers.push(this);
        }
      },
      Polygon: class extends FakeShape {
        constructor(options: Record<string, unknown>) {
          super(options);
          created.polygons.push(this);
        }
      },
      Circle: class extends FakeShape {
        constructor(options: Record<string, unknown>) {
          super(options);
          created.circles.push(this);
        }
      },
      InfoWindow: FakeInfoWindow,
      Point: class {
        constructor(
          public x: number,
          public y: number,
        ) {}
      },
      SymbolPath: { CIRCLE: 0 },
      event: {
        addListenerOnce: vi.fn((_target: unknown, _name: string, handler: () => void) => {
          idleHandlers.push(handler);
          return { remove: vi.fn() };
        }),
        clearInstanceListeners: vi.fn(),
        trigger: vi.fn(),
      },
    },
  } as unknown as GoogleMapsApi;
  return { api, created, idleHandlers };
}

const HOST = document.createElement('div');
const OPTIONS = { center: [20, 78] as const, zoom: 5 };
const clickAt = (lat: number, lng: number): GoogleMapMouseEvent => ({ latLng: { lat: () => lat, lng: () => lng } });

describe('GoogleAdminMap', () => {
  it('opens at the given view without the controls an admin map does not need', () => {
    const g = fakeGoogle();

    const map = new GoogleAdminMap(g.api, HOST, OPTIONS);

    expect(map.provider).toBe('google');
    expect(g.created.maps[0].host).toBe(HOST);
    expect(g.created.maps[0].options).toMatchObject({
      center: { lat: 20, lng: 78 },
      zoom: 5,
      mapTypeControl: false,
      streetViewControl: false,
    });
  });

  it('moves, zooms and reports the zoom', () => {
    const g = fakeGoogle();
    const map = new GoogleAdminMap(g.api, HOST, OPTIONS);

    map.setView([1, 2], 11);

    expect(g.created.maps[0].setCenter).toHaveBeenCalledWith({ lat: 1, lng: 2 });
    expect(g.created.maps[0].setZoom).toHaveBeenCalledWith(11);
    expect(map.getZoom()).toBe(11);
  });

  it('reports the visible part of the map, or nothing before it is laid out', () => {
    const g = fakeGoogle();
    const map = new GoogleAdminMap(g.api, HOST, OPTIONS);

    expect(map.getBounds()).toBeNull();

    g.created.maps[0].bounds = {
      getNorthEast: () => ({ lat: () => 4, lng: () => 3 }),
      getSouthWest: () => ({ lat: () => 1, lng: () => 2 }),
    };
    expect(map.getBounds()).toEqual({ north: 4, south: 1, east: 3, west: 2 });
  });

  it('fits the points with the padding and ignores an empty list', () => {
    const g = fakeGoogle();
    const map = new GoogleAdminMap(g.api, HOST, OPTIONS);

    map.fitBounds([]);
    map.fitBounds([[1, 2], [3, 4]], { padding: 40 });

    expect(g.created.bounds).toHaveLength(1);
    expect(g.created.bounds[0].extend).toHaveBeenCalledWith({ lat: 3, lng: 4 });
    expect(g.created.maps[0].fitBounds).toHaveBeenCalledWith(g.created.bounds[0], 40);
  });

  it('pulls the zoom back to the limit once the map settles, and leaves a lower zoom alone', () => {
    const g = fakeGoogle();
    const map = new GoogleAdminMap(g.api, HOST, OPTIONS);

    map.fitBounds([[1, 2]], { maxZoom: 6 });
    g.created.maps[0].zoom = 17;
    g.idleHandlers[0]();
    expect(g.created.maps[0].setZoom).toHaveBeenLastCalledWith(6);

    map.fitBounds([[1, 2]], { maxZoom: 15 });
    g.created.maps[0].zoom = 10;
    g.created.maps[0].setZoom.mockClear();
    g.idleHandlers[1]();
    expect(g.created.maps[0].setZoom).not.toHaveBeenCalled();
  });

  it('draws a round marker with the style given', () => {
    const g = fakeGoogle();
    const layer = new GoogleAdminMap(g.api, HOST, OPTIONS).createLayer();

    layer.addMarker([1, 2], { radius: 7, color: '#fff', weight: 2, fillColor: '#00f', fillOpacity: 0.9 });

    expect(g.created.markers[0].options).toMatchObject({
      position: { lat: 1, lng: 2 },
      icon: { scale: 7, fillColor: '#00f', fillOpacity: 0.9, strokeColor: '#fff', strokeWeight: 2 },
    });
    expect(g.created.markers[0].options['label']).toBeUndefined();
  });

  it('shows the tooltip while the pointer is over the marker, and hides it afterwards', () => {
    const g = fakeGoogle();
    const layer = new GoogleAdminMap(g.api, HOST, OPTIONS).createLayer();

    layer.addMarker([1, 2], { radius: 7, color: '#fff' }, { tooltip: 'D1' });
    g.created.markers[0].listeners.get('mouseover')!({ latLng: null });

    expect(g.created.infoWindows[0].setContent).toHaveBeenCalledWith('D1');
    expect(g.created.infoWindows[0].open).toHaveBeenCalledTimes(1);

    g.created.markers[0].listeners.get('mouseout')!({ latLng: null });
    expect(g.created.infoWindows[0].close).toHaveBeenCalledTimes(1);
  });

  it('opens the tooltip of a marker on request, once per window', () => {
    const g = fakeGoogle();
    const layer = new GoogleAdminMap(g.api, HOST, OPTIONS).createLayer();

    const marker = layer.addMarker([1, 2], { radius: 7, color: '#fff' }, { tooltip: 'D1' });
    marker.openTooltip();
    marker.openTooltip();

    expect(g.created.infoWindows).toHaveLength(1);
    expect(g.created.infoWindows[0].open).toHaveBeenCalledTimes(2);
  });

  it('reads a tooltip node as text, so nothing typed by a person is read as HTML', () => {
    const g = fakeGoogle();
    const layer = new GoogleAdminMap(g.api, HOST, OPTIONS).createLayer();
    const node = document.createElement('span');
    node.textContent = '<img src=x onerror=alert(1)>';

    layer.addMarker([1, 2], { radius: 7, color: '#fff' }, { tooltip: node }).openTooltip();

    expect(g.created.infoWindows[0].content).toBe('<img src=x onerror=alert(1)>');
  });

  it('writes a permanent tooltip on the marker and has no hover window', () => {
    const g = fakeGoogle();
    const layer = new GoogleAdminMap(g.api, HOST, OPTIONS).createLayer();

    layer.addMarker([1, 2], { radius: 4, color: '#fff' }, { tooltip: '3', permanentTooltip: true });

    expect(g.created.markers[0].options['label']).toMatchObject({ text: '3' });
    expect(g.created.markers[0].listeners.has('mouseover')).toBe(false);
  });

  it('does nothing when a marker without a tooltip is asked to open one', () => {
    const g = fakeGoogle();
    const layer = new GoogleAdminMap(g.api, HOST, OPTIONS).createLayer();

    layer.addMarker([1, 2], { radius: 7, color: '#fff' }).openTooltip();

    expect(g.created.infoWindows).toHaveLength(0);
  });

  it('draws a polygon and softens the outline for a dashed style', () => {
    const g = fakeGoogle();
    const layer = new GoogleAdminMap(g.api, HOST, OPTIONS).createLayer();

    layer.addPolygon([[1, 2], [3, 4], [5, 6]], { color: '#f97316', weight: 2, dashArray: '6 6', fillOpacity: 0.12 });
    layer.addPolygon([[1, 2], [3, 4], [5, 6]], { color: '#0B6E4F' });

    expect(g.created.polygons[0].options).toMatchObject({
      paths: [{ lat: 1, lng: 2 }, { lat: 3, lng: 4 }, { lat: 5, lng: 6 }],
      strokeColor: '#f97316',
      strokeOpacity: 0.6,
      fillOpacity: 0.12,
    });
    expect(g.created.polygons[1].options).toMatchObject({ strokeOpacity: 1, fillColor: '#0B6E4F', fillOpacity: 0, strokeWeight: 3 });
  });

  it('runs the click handler and opens the popup where the polygon was clicked', () => {
    const g = fakeGoogle();
    const layer = new GoogleAdminMap(g.api, HOST, OPTIONS).createLayer();
    const onClick = vi.fn();
    const popup = document.createElement('b');

    layer.addPolygon([[1, 2], [3, 4], [5, 6]], { color: '#0f0' }, { popup, onClick });
    g.created.polygons[0].listeners.get('click')!(clickAt(9, 8));

    expect(onClick).toHaveBeenCalledTimes(1);
    expect(g.created.infoWindows[0].setContent).toHaveBeenCalledWith(popup);
    expect(g.created.infoWindows[0].setPosition).toHaveBeenCalledWith({ lat: 9, lng: 8 });
  });

  it('opens no popup for a polygon without one', () => {
    const g = fakeGoogle();
    const layer = new GoogleAdminMap(g.api, HOST, OPTIONS).createLayer();

    layer.addPolygon([[1, 2], [3, 4], [5, 6]], { color: '#0f0' });
    g.created.polygons[0].listeners.get('click')!(clickAt(9, 8));

    expect(g.created.infoWindows).toHaveLength(0);
  });

  it('draws a circle in metres that cannot be clicked', () => {
    const g = fakeGoogle();
    const layer = new GoogleAdminMap(g.api, HOST, OPTIONS).createLayer();

    layer.addCircle([1, 2], 2500, { color: '#f00', fillOpacity: 0.1 });

    expect(g.created.circles[0].options).toMatchObject({
      center: { lat: 1, lng: 2 },
      radius: 2500,
      fillColor: '#f00',
      fillOpacity: 0.1,
      clickable: false,
    });
  });

  it('clears the shapes and windows of a layer and leaves the map in place', () => {
    const g = fakeGoogle();
    const layer = new GoogleAdminMap(g.api, HOST, OPTIONS).createLayer();
    layer.addMarker([1, 2], { radius: 7, color: '#fff' }, { tooltip: 'D1' }).openTooltip();
    layer.addCircle([1, 2], 100, { color: '#f00' });

    layer.clear();

    expect(g.created.markers[0].setMap).toHaveBeenCalledWith(null);
    expect(g.created.circles[0].setMap).toHaveBeenCalledWith(null);
    expect(g.created.infoWindows[0].close).toHaveBeenCalled();
    expect(g.api.maps.event.clearInstanceListeners).not.toHaveBeenCalled();
  });

  it('reports the position of a click, and ignores a click without a position', () => {
    const g = fakeGoogle();
    const map = new GoogleAdminMap(g.api, HOST, OPTIONS);
    const handler = vi.fn();

    map.onClick(handler);
    g.created.maps[0].listeners.get('click')!(clickAt(12.5, 77.5));
    g.created.maps[0].listeners.get('click')!({ latLng: null });

    expect(handler).toHaveBeenCalledTimes(1);
    expect(handler).toHaveBeenCalledWith([12.5, 77.5]);
  });

  it('tells the map its container changed size', () => {
    const g = fakeGoogle();

    new GoogleAdminMap(g.api, HOST, OPTIONS).resize();

    expect(g.api.maps.event.trigger).toHaveBeenCalledWith(g.created.maps[0], 'resize');
  });

  it('removes its layers and listeners when destroyed', () => {
    const g = fakeGoogle();
    const map = new GoogleAdminMap(g.api, HOST, OPTIONS);
    map.createLayer().addCircle([1, 2], 100, { color: '#f00' });

    map.destroy();

    expect(g.created.circles[0].setMap).toHaveBeenCalledWith(null);
    expect(g.api.maps.event.clearInstanceListeners).toHaveBeenCalledWith(g.created.maps[0]);
  });
});
