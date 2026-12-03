import { MapMarkerStyle, MapPoint, MapShapeStyle } from './admin-map.models';

/** A polygon drawn on an area map; `label` is plain text (never read as HTML). */
export interface AreaMapPolygon {
  kind: 'polygon';
  points: readonly MapPoint[];
  style: MapShapeStyle;
  label?: string;
}

/** A circle with its radius in kilometres. */
export interface AreaMapCircle {
  kind: 'circle';
  center: MapPoint;
  radiusKm: number;
  style: MapShapeStyle;
}

/** A round marker; `label` is plain text, shown on hover or always when `permanent`. */
export interface AreaMapMarker {
  kind: 'marker';
  point: MapPoint;
  style: MapMarkerStyle;
  label?: string;
  permanent?: boolean;
}

/** Anything an area map can draw. */
export type AreaMapShape = AreaMapPolygon | AreaMapCircle | AreaMapMarker;
