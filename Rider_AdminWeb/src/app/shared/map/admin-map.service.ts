import { Injectable, InjectionToken, inject } from '@angular/core';
import { environment } from '../../../environments/environment';
import { MAP_PROVIDER_GOOGLE, MAP_PROVIDER_OSM } from './admin-map.constants';
import { AdminMap, AdminMapConfig, AdminMapOptions } from './admin-map.models';
import { GoogleAdminMap } from './google-admin-map';
import { GoogleMapsApi } from './google-maps.types';
import { loadGoogleMaps } from './google-maps-loader';

/** The map settings of this build. Replaced in tests. */
export const ADMIN_MAP_CONFIG = new InjectionToken<AdminMapConfig>('ADMIN_MAP_CONFIG', {
  providedIn: 'root',
  factory: () => environment.map as AdminMapConfig,
});

/** Loads the Google Maps script. Replaced in tests, so no script is fetched. */
export const GOOGLE_MAPS_LOADER = new InjectionToken<(apiKey: string) => Promise<GoogleMapsApi>>('GOOGLE_MAPS_LOADER', {
  providedIn: 'root',
  factory: () => loadGoogleMaps,
});

/** Draws an OpenStreetMap (Leaflet) map; the Leaflet code is loaded on first use. */
export type LeafletMapFactory = (host: HTMLElement, options: AdminMapOptions) => Promise<AdminMap>;

/**
 * Loads Leaflet only when the first OpenStreetMap map is drawn, so screens that only reference the service (and
 * their tests) do not pull it in. Replaced in tests.
 */
export const LEAFLET_MAP_FACTORY = new InjectionToken<LeafletMapFactory>('LEAFLET_MAP_FACTORY', {
  providedIn: 'root',
  factory: () => async (host, options) => {
    const { LeafletAdminMap } = await import('./leaflet-admin-map');
    return new LeafletAdminMap(host, options);
  },
});

/**
 * Creates the maps of the admin screens with the library the environment asks for: OpenStreetMap for development,
 * Google Maps where `map.provider` is 'google' and a key is set. If Google cannot be used (no key, blocked, offline) the
 * OpenStreetMap map is drawn instead and the reason is logged, so a screen never opens with a blank map.
 */
@Injectable({ providedIn: 'root' })
export class AdminMapService {
  private readonly config = inject(ADMIN_MAP_CONFIG);
  private readonly loadGoogle = inject(GOOGLE_MAPS_LOADER);
  private readonly drawLeaflet = inject(LEAFLET_MAP_FACTORY);

  async create(host: HTMLElement, options: AdminMapOptions): Promise<AdminMap> {
    if (this.config.provider === MAP_PROVIDER_GOOGLE) {
      try {
        const api = await this.loadGoogle(this.config.googleMapsApiKey);
        return new GoogleAdminMap(api, host, options);
      } catch (error) {
        console.warn(`Google Maps is not available, using ${MAP_PROVIDER_OSM} instead:`, error instanceof Error ? error.message : error);
      }
    }
    return this.drawLeaflet(host, options);
  }
}
