/**
 * What a screen can ask of a map, independent of the library drawing it. The same calls are served by
 * OpenStreetMap (Leaflet) and by Google Maps, chosen per environment (see AdminMapService), so a screen never imports either.
 */

/** Which map library draws the maps of this environment. */
export type MapProviderName = 'osm' | 'google';

/** A position as [latitude, longitude]. */
export type MapPoint = readonly [number, number];

/** Settings of the map of an environment (the `map` block of the environment files). */
export interface AdminMapConfig {
  provider: MapProviderName;
  /** Browser key of Google Maps Platform, restricted to this site's address in Google Cloud. Empty keeps OpenStreetMap. */
  googleMapsApiKey: string;
}

/** Outline and fill of a shape. Colours are CSS colours, `weight` is the outline width in pixels. */
export interface MapShapeStyle {
  color: string;
  weight?: number;
  fillColor?: string;
  fillOpacity?: number;
  /** Leaflet-style dash pattern, for example "6 6". Google draws a lighter outline instead of a dash. */
  dashArray?: string;
}

/** A round marker; `radius` is in pixels. */
export interface MapMarkerStyle extends MapShapeStyle {
  radius: number;
}

/** Text shown next to a marker: plain text or a DOM node (use a node for anything that came from a user). */
export type MapLabel = string | HTMLElement;

export interface MapMarkerOptions {
  /** Shown while the pointer is over the marker, and when openTooltip() is called. */
  tooltip?: MapLabel;
  /** Draw the tooltip text next to the marker all the time. Only text is shown, a node is read as its text. */
  permanentTooltip?: boolean;
  /** CSS class of the tooltip, for styling it in the stylesheet (OpenStreetMap side only). */
  tooltipClassName?: string;
}

export interface MapPolygonOptions {
  /** Opened when the polygon is clicked. */
  popup?: MapLabel;
  onClick?: () => void;
}

export interface MapFitOptions {
  /** Space kept free around the points, in pixels. */
  padding?: number;
  /** The map is not zoomed in further than this. */
  maxZoom?: number;
}

export interface AdminMapMarker {
  openTooltip(): void;
}

/** A set of shapes that is drawn and removed together, so a screen can redraw without touching the rest of the map. */
export interface AdminMapLayer {
  addMarker(point: MapPoint, style: MapMarkerStyle, options?: MapMarkerOptions): AdminMapMarker;
  addPolygon(points: readonly MapPoint[], style: MapShapeStyle, options?: MapPolygonOptions): void;
  /** A circle with a radius in metres (it scales with the zoom). */
  addCircle(center: MapPoint, radiusMeters: number, style: MapShapeStyle): void;
  /** Removes every shape of this layer from the map. The layer stays usable. */
  clear(): void;
}

/** The visible part of the map. */
export interface MapBounds {
  north: number;
  south: number;
  east: number;
  west: number;
}

export interface AdminMap {
  readonly provider: MapProviderName;
  setView(center: MapPoint, zoom: number): void;
  getZoom(): number;
  /** The part of the world on screen now, or null while the map has not been laid out yet. */
  getBounds(): MapBounds | null;
  fitBounds(points: readonly MapPoint[], options?: MapFitOptions): void;
  createLayer(): AdminMapLayer;
  /** Called with the position the user clicked. */
  onClick(handler: (point: MapPoint) => void): void;
  /** Tells the map its container changed size (a tab that was hidden is shown). */
  resize(): void;
  /** Releases the map and everything drawn on it. */
  destroy(): void;
}

/** Raster tiles of the OpenStreetMap side. Google draws its own map and ignores this. */
export interface MapTileSource {
  url: string;
  attribution: string;
  maxZoom: number;
  subdomains?: string;
}

export interface AdminMapOptions {
  center: MapPoint;
  zoom: number;
  /** Tiles for the OpenStreetMap side. Default: the standard OpenStreetMap tiles. */
  tiles?: MapTileSource;
  /** Repeat the world horizontally (OpenStreetMap side only). */
  worldCopyJump?: boolean;
}
