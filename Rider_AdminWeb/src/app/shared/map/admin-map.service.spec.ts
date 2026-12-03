import { TestBed } from '@angular/core/testing';
import { vi } from 'vitest';
import { ADMIN_MAP_CONFIG, AdminMapService, GOOGLE_MAPS_LOADER, LEAFLET_MAP_FACTORY } from './admin-map.service';
import { AdminMap, AdminMapConfig, AdminMapOptions } from './admin-map.models';
import { GoogleMapsApi } from './google-maps.types';

// The Leaflet map is replaced through its injection token (the Angular test system does not allow vi.mock of
// project files); how Leaflet itself draws is covered by leaflet-admin-map.spec.ts. The Google side gets a fake API
// from the loader below.
const leaflet = {
  created: vi.fn((_host: HTMLElement, _options: AdminMapOptions) => Promise.resolve({ provider: 'osm' } as AdminMap)),
};

const HOST = document.createElement('div');
const OPTIONS: AdminMapOptions = { center: [20, 78], zoom: 5 };

/** Just enough of the Google API for the Google map to be created. */
function fakeGoogleApi(): { api: GoogleMapsApi; maps: Array<{ host: HTMLElement }> } {
  const maps: Array<{ host: HTMLElement }> = [];
  class FakeMap {
    constructor(public host: HTMLElement) {
      maps.push(this);
    }
  }
  return { api: { maps: { Map: FakeMap } } as unknown as GoogleMapsApi, maps };
}

function serviceFor(config: AdminMapConfig, loader: (key: string) => Promise<GoogleMapsApi>): AdminMapService {
  TestBed.configureTestingModule({
    providers: [
      { provide: ADMIN_MAP_CONFIG, useValue: config },
      { provide: GOOGLE_MAPS_LOADER, useValue: loader },
      { provide: LEAFLET_MAP_FACTORY, useValue: leaflet.created },
    ],
  });
  return TestBed.inject(AdminMapService);
}

describe('AdminMapService', () => {
  beforeEach(() => {
    leaflet.created.mockClear();
  });

  it('draws OpenStreetMap when the profile asks for it, without contacting Google', async () => {
    const loader = vi.fn();

    const map = await serviceFor({ provider: 'osm', googleMapsApiKey: 'ignored' }, loader).create(HOST, OPTIONS);

    expect(map.provider).toBe('osm');
    expect(loader).not.toHaveBeenCalled();
    expect(leaflet.created).toHaveBeenCalledWith(HOST, OPTIONS);
  });

  it('draws Google Maps when the profile asks for it and the key works', async () => {
    const google = fakeGoogleApi();
    const loader = vi.fn(() => Promise.resolve(google.api));

    const map = await serviceFor({ provider: 'google', googleMapsApiKey: 'key-1' }, loader).create(HOST, OPTIONS);

    expect(map.provider).toBe('google');
    expect(loader).toHaveBeenCalledWith('key-1');
    expect(google.maps[0].host).toBe(HOST);
    expect(leaflet.created).not.toHaveBeenCalled();
  });

  it('falls back to OpenStreetMap, and says why, when Google cannot be used', async () => {
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => undefined);
    const loader = vi.fn(() => Promise.reject(new Error('No Google Maps key is configured')));

    const map = await serviceFor({ provider: 'google', googleMapsApiKey: '' }, loader).create(HOST, OPTIONS);

    expect(map.provider).toBe('osm');
    expect(warn).toHaveBeenCalledWith(expect.stringContaining('using osm instead'), 'No Google Maps key is configured');
    warn.mockRestore();
  });

  it('also falls back when the failure is not an Error', async () => {
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => undefined);
    const loader = vi.fn(() => Promise.reject('blocked'));

    const map = await serviceFor({ provider: 'google', googleMapsApiKey: 'k' }, loader).create(HOST, OPTIONS);

    expect(map.provider).toBe('osm');
    expect(warn).toHaveBeenCalledWith(expect.any(String), 'blocked');
    warn.mockRestore();
  });
});
