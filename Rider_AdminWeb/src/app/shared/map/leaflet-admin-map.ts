import * as L from 'leaflet';
import { MAP_PROVIDER_OSM, OSM_TILE_SOURCE } from './admin-map.constants';
import {
  AdminMap,
  AdminMapLayer,
  AdminMapMarker,
  AdminMapOptions,
  MapBounds,
  MapFitOptions,
  MapMarkerOptions,
  MapMarkerStyle,
  MapPoint,
  MapPolygonOptions,
  MapProviderName,
  MapShapeStyle,
} from './admin-map.models';

function toPathOptions(style: MapShapeStyle): L.PathOptions {
  return {
    color: style.color,
    weight: style.weight,
    fillColor: style.fillColor,
    fillOpacity: style.fillOpacity,
    dashArray: style.dashArray,
  };
}

function toLatLng(point: MapPoint): L.LatLngTuple {
  return [point[0], point[1]];
}

class LeafletLayer implements AdminMapLayer {
  private readonly group: L.LayerGroup;

  constructor(map: L.Map) {
    this.group = L.layerGroup().addTo(map);
  }

  addMarker(point: MapPoint, style: MapMarkerStyle, options: MapMarkerOptions = {}): AdminMapMarker {
    const marker = L.circleMarker(toLatLng(point), { ...toPathOptions(style), radius: style.radius });
    if (options.tooltip !== undefined) {
      const tooltipOptions: L.TooltipOptions = {
        ...(options.permanentTooltip ? { permanent: true, direction: 'top' as const } : {}),
        ...(options.tooltipClassName ? { className: options.tooltipClassName } : {}),
      };
      marker.bindTooltip(options.tooltip, Object.keys(tooltipOptions).length > 0 ? tooltipOptions : undefined);
    }
    marker.addTo(this.group);
    return { openTooltip: () => marker.openTooltip() };
  }

  addPolygon(points: readonly MapPoint[], style: MapShapeStyle, options: MapPolygonOptions = {}): void {
    const polygon = L.polygon(points.map(toLatLng), toPathOptions(style));
    if (options.popup !== undefined) {
      polygon.bindPopup(options.popup);
    }
    if (options.onClick) {
      polygon.on('click', options.onClick);
    }
    polygon.addTo(this.group);
  }

  addCircle(center: MapPoint, radiusMeters: number, style: MapShapeStyle): void {
    L.circle(toLatLng(center), { ...toPathOptions(style), radius: radiusMeters, interactive: false }).addTo(this.group);
  }

  clear(): void {
    this.group.clearLayers();
  }
}

/** The OpenStreetMap side: a Leaflet map with raster tiles. */
export class LeafletAdminMap implements AdminMap {
  readonly provider: MapProviderName = MAP_PROVIDER_OSM;
  private readonly map: L.Map;
  private readonly layers: LeafletLayer[] = [];

  constructor(host: HTMLElement, options: AdminMapOptions) {
    this.map = L.map(host, { zoomControl: true, worldCopyJump: options.worldCopyJump }).setView(toLatLng(options.center), options.zoom);
    const tiles = options.tiles ?? OSM_TILE_SOURCE;
    L.tileLayer(tiles.url, { maxZoom: tiles.maxZoom, attribution: tiles.attribution, subdomains: tiles.subdomains ?? 'abc' }).addTo(this.map);
  }

  setView(center: MapPoint, zoom: number): void {
    this.map.setView(toLatLng(center), zoom);
  }

  getZoom(): number {
    return this.map.getZoom();
  }

  getBounds(): MapBounds | null {
    const bounds = this.map.getBounds();
    return { north: bounds.getNorth(), south: bounds.getSouth(), east: bounds.getEast(), west: bounds.getWest() };
  }

  fitBounds(points: readonly MapPoint[], options: MapFitOptions = {}): void {
    if (points.length === 0) return;
    const padding = options.padding ?? 0;
    this.map.fitBounds(L.latLngBounds(points.map(toLatLng)), { padding: [padding, padding], maxZoom: options.maxZoom });
  }

  createLayer(): AdminMapLayer {
    const layer = new LeafletLayer(this.map);
    this.layers.push(layer);
    return layer;
  }

  onClick(handler: (point: MapPoint) => void): void {
    this.map.on('click', (event: L.LeafletMouseEvent) => handler([event.latlng.lat, event.latlng.lng]));
  }

  resize(): void {
    this.map.invalidateSize();
  }

  destroy(): void {
    this.layers.forEach((layer) => layer.clear());
    this.layers.length = 0;
    this.map.remove();
  }
}
