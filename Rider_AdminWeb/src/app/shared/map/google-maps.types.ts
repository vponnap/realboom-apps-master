/**
 * The small part of the Google Maps JavaScript API that the admin maps use. Declared here, instead of adding the full
 * type package, so the code that talks to Google is easy to fake in tests and the build has no extra dependency.
 */

export interface GoogleLatLngLiteral {
  lat: number;
  lng: number;
}

export interface GoogleLatLng {
  lat(): number;
  lng(): number;
}

export interface GoogleMapMouseEvent {
  latLng: GoogleLatLng | null;
}

export interface GoogleListener {
  remove(): void;
}

export interface GoogleMapsEventTarget {
  addListener(eventName: string, handler: (event: GoogleMapMouseEvent) => void): GoogleListener;
}

export interface GoogleViewBounds {
  getNorthEast(): GoogleLatLng;
  getSouthWest(): GoogleLatLng;
}

export interface GoogleMapInstance extends GoogleMapsEventTarget {
  setCenter(center: GoogleLatLngLiteral): void;
  setZoom(zoom: number): void;
  getZoom(): number | undefined;
  getBounds(): GoogleViewBounds | undefined;
  fitBounds(bounds: GoogleLatLngBounds, padding?: number): void;
}

export interface GoogleLatLngBounds {
  extend(point: GoogleLatLngLiteral): void;
}

export interface GoogleShape extends GoogleMapsEventTarget {
  setMap(map: GoogleMapInstance | null): void;
}

export interface GoogleMarkerSymbol {
  path: unknown;
  scale: number;
  fillColor?: string;
  fillOpacity?: number;
  strokeColor?: string;
  strokeWeight?: number;
  labelOrigin?: unknown;
}

export interface GoogleMarkerOptions {
  position: GoogleLatLngLiteral;
  map: GoogleMapInstance;
  icon: GoogleMarkerSymbol;
  label?: { text: string; color?: string; fontSize?: string };
}

export interface GoogleInfoWindow {
  setContent(content: string | HTMLElement): void;
  setPosition(position: GoogleLatLngLiteral): void;
  open(options: { map: GoogleMapInstance; anchor?: GoogleShape }): void;
  close(): void;
}

export interface GoogleMapsApi {
  maps: {
    Map: new (host: HTMLElement, options: Record<string, unknown>) => GoogleMapInstance;
    LatLngBounds: new () => GoogleLatLngBounds;
    Marker: new (options: GoogleMarkerOptions) => GoogleShape;
    Polygon: new (options: Record<string, unknown>) => GoogleShape;
    Circle: new (options: Record<string, unknown>) => GoogleShape;
    InfoWindow: new (options?: Record<string, unknown>) => GoogleInfoWindow;
    Point: new (x: number, y: number) => unknown;
    SymbolPath: { CIRCLE: unknown };
    event: {
      addListenerOnce(target: GoogleMapInstance, eventName: string, handler: () => void): GoogleListener;
      clearInstanceListeners(target: GoogleMapInstance): void;
      trigger(target: GoogleMapInstance, eventName: string): void;
    };
    importLibrary?(name: string): Promise<unknown>;
  };
}
