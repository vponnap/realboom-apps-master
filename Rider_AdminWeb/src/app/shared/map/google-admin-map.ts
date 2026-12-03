import {
  GOOGLE_DASHED_STROKE_OPACITY,
  GOOGLE_DEFAULT_STROKE_WEIGHT,
  GOOGLE_LABEL_OFFSET_RADII,
  MAP_PROVIDER_GOOGLE,
} from './admin-map.constants';
import {
  AdminMap,
  AdminMapLayer,
  AdminMapMarker,
  AdminMapOptions,
  MapBounds,
  MapFitOptions,
  MapLabel,
  MapMarkerOptions,
  MapMarkerStyle,
  MapPoint,
  MapPolygonOptions,
  MapProviderName,
  MapShapeStyle,
} from './admin-map.models';
import { GoogleInfoWindow, GoogleLatLngBounds, GoogleLatLngLiteral, GoogleMapInstance, GoogleMapsApi, GoogleShape } from './google-maps.types';

function toLiteral(point: MapPoint): GoogleLatLngLiteral {
  return { lat: point[0], lng: point[1] };
}

/** The text of a label; a node is read as its text, so nothing a user typed is ever read as HTML. */
function labelText(label: MapLabel): string {
  return typeof label === 'string' ? label : (label.textContent ?? '');
}

function polygonOptions(style: MapShapeStyle): Record<string, unknown> {
  return {
    strokeColor: style.color,
    strokeWeight: style.weight ?? GOOGLE_DEFAULT_STROKE_WEIGHT,
    strokeOpacity: style.dashArray ? GOOGLE_DASHED_STROKE_OPACITY : 1,
    fillColor: style.fillColor ?? style.color,
    fillOpacity: style.fillOpacity ?? 0,
  };
}

class GoogleLayer implements AdminMapLayer {
  private shapes: GoogleShape[] = [];
  private infoWindows: GoogleInfoWindow[] = [];

  constructor(
    private readonly api: GoogleMapsApi,
    private readonly map: GoogleMapInstance,
  ) {}

  addMarker(point: MapPoint, style: MapMarkerStyle, options: MapMarkerOptions = {}): AdminMapMarker {
    const maps = this.api.maps;
    const text = options.tooltip === undefined ? undefined : labelText(options.tooltip);
    const marker = new maps.Marker({
      position: toLiteral(point),
      map: this.map,
      icon: {
        path: maps.SymbolPath.CIRCLE,
        scale: style.radius,
        fillColor: style.fillColor ?? style.color,
        fillOpacity: style.fillOpacity ?? 1,
        strokeColor: style.color,
        strokeWeight: style.weight ?? 1,
        labelOrigin: new maps.Point(0, -style.radius * GOOGLE_LABEL_OFFSET_RADII),
      },
      label: options.permanentTooltip && text ? { text, fontSize: '11px' } : undefined,
    });
    this.shapes.push(marker);

    let info: GoogleInfoWindow | null = null;
    const open = (): void => {
      if (text === undefined) return;
      if (!info) {
        info = new maps.InfoWindow({ disableAutoPan: true });
        // Always text, never markup: the content may carry a driver id typed by someone else.
        info.setContent(text);
        this.infoWindows.push(info);
      }
      info.open({ map: this.map, anchor: marker });
    };
    if (text !== undefined && !options.permanentTooltip) {
      marker.addListener('mouseover', open);
      marker.addListener('mouseout', () => info?.close());
    }
    return { openTooltip: open };
  }

  addPolygon(points: readonly MapPoint[], style: MapShapeStyle, options: MapPolygonOptions = {}): void {
    const maps = this.api.maps;
    const polygon = new maps.Polygon({ ...polygonOptions(style), paths: points.map(toLiteral), map: this.map });
    this.shapes.push(polygon);
    polygon.addListener('click', (event) => {
      options.onClick?.();
      if (options.popup !== undefined && event.latLng) {
        const info = new maps.InfoWindow();
        info.setContent(options.popup);
        info.setPosition({ lat: event.latLng.lat(), lng: event.latLng.lng() });
        info.open({ map: this.map });
        this.infoWindows.push(info);
      }
    });
  }

  addCircle(center: MapPoint, radiusMeters: number, style: MapShapeStyle): void {
    this.shapes.push(
      new this.api.maps.Circle({
        center: toLiteral(center),
        radius: radiusMeters,
        strokeWeight: 0,
        fillColor: style.fillColor ?? style.color,
        fillOpacity: style.fillOpacity ?? 0.2,
        clickable: false,
        map: this.map,
      }),
    );
  }

  clear(): void {
    this.infoWindows.forEach((info) => info.close());
    this.infoWindows = [];
    this.shapes.forEach((shape) => shape.setMap(null));
    this.shapes = [];
  }
}

/** The Google Maps side. */
export class GoogleAdminMap implements AdminMap {
  readonly provider: MapProviderName = MAP_PROVIDER_GOOGLE;
  private readonly map: GoogleMapInstance;
  private readonly layers: GoogleLayer[] = [];

  constructor(
    private readonly api: GoogleMapsApi,
    host: HTMLElement,
    options: AdminMapOptions,
  ) {
    this.map = new api.maps.Map(host, {
      center: toLiteral(options.center),
      zoom: options.zoom,
      mapTypeControl: false,
      streetViewControl: false,
      clickableIcons: false,
    });
  }

  setView(center: MapPoint, zoom: number): void {
    this.map.setCenter(toLiteral(center));
    this.map.setZoom(zoom);
  }

  getZoom(): number {
    return this.map.getZoom() ?? 0;
  }

  getBounds(): MapBounds | null {
    const bounds = this.map.getBounds();
    if (!bounds) return null;
    const northEast = bounds.getNorthEast();
    const southWest = bounds.getSouthWest();
    return { north: northEast.lat(), south: southWest.lat(), east: northEast.lng(), west: southWest.lng() };
  }

  fitBounds(points: readonly MapPoint[], options: MapFitOptions = {}): void {
    if (points.length === 0) return;
    const bounds: GoogleLatLngBounds = new this.api.maps.LatLngBounds();
    points.forEach((point) => bounds.extend(toLiteral(point)));
    this.map.fitBounds(bounds, options.padding);
    const maxZoom = options.maxZoom;
    if (maxZoom !== undefined) {
      // Google has no "do not zoom past" setting for fitBounds; correct it once the map has settled.
      this.api.maps.event.addListenerOnce(this.map, 'idle', () => {
        if ((this.map.getZoom() ?? 0) > maxZoom) this.map.setZoom(maxZoom);
      });
    }
  }

  createLayer(): AdminMapLayer {
    const layer = new GoogleLayer(this.api, this.map);
    this.layers.push(layer);
    return layer;
  }

  onClick(handler: (point: MapPoint) => void): void {
    this.map.addListener('click', (event) => {
      if (event.latLng) handler([event.latLng.lat(), event.latLng.lng()]);
    });
  }

  resize(): void {
    this.api.maps.event.trigger(this.map, 'resize');
  }

  destroy(): void {
    this.layers.forEach((layer) => layer.clear());
    this.layers.length = 0;
    this.api.maps.event.clearInstanceListeners(this.map);
  }
}
