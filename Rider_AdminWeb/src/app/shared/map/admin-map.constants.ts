import { MapTileSource } from './admin-map.models';

export const MAP_PROVIDER_OSM = 'osm';
export const MAP_PROVIDER_GOOGLE = 'google';

/** OpenStreetMap standard tiles, no API key. Usage policy: https://operations.osmfoundation.org/policies/tiles/ */
export const OSM_TILE_SOURCE: MapTileSource = {
  url: 'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
  attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
  maxZoom: 19,
};

/** Light grey tiles used by the analytics and fare-engine maps. */
export const CARTO_LIGHT_TILE_SOURCE: MapTileSource = {
  url: 'https://{s}.basemaps.cartocdn.com/light_all/{z}/{x}/{y}{r}.png',
  attribution:
    '&copy; <a href="https://openstreetmap.org/copyright">OpenStreetMap</a> &copy; <a href="https://carto.com/attributions">CARTO</a>',
  maxZoom: 19,
  subdomains: 'abcd',
};

/** Maps JavaScript API of Google Maps Platform. */
export const GOOGLE_MAPS_SCRIPT_URL = 'https://maps.googleapis.com/maps/api/js';
/** Name of the global function Google calls when its loader is ready. */
export const GOOGLE_MAPS_READY_CALLBACK = '__riderGoogleMapsReady';
/** How long to wait for the Google script before the OpenStreetMap map is used instead. */
export const GOOGLE_MAPS_LOAD_TIMEOUT_MS = 15000;

/** Used by the Google side: a faded outline stands in for a dash pattern, which polygons do not support. */
export const GOOGLE_DASHED_STROKE_OPACITY = 0.6;
export const GOOGLE_DEFAULT_STROKE_WEIGHT = 3;
/** The tooltip of a permanent label sits this many marker radii above the marker. */
export const GOOGLE_LABEL_OFFSET_RADII = 2.4;
