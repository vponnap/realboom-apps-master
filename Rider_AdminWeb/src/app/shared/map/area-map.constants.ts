import { MapMarkerStyle, MapPoint, MapShapeStyle } from './admin-map.models';

/** Decimals kept for a coordinate (the services store numeric(9,6)). */
export const COORDINATE_DECIMALS = 6;
/** Kilometres per degree of latitude (used only to fit the view around a circle). */
export const KM_PER_DEGREE_LATITUDE = 111.32;
export const METERS_PER_KM = 1000;

/** First view of an area map before anything is drawn (Hyderabad, like the fare-engine map). */
export const AREA_MAP_DEFAULT_CENTER: MapPoint = [17.385, 78.4867];
export const AREA_MAP_DEFAULT_ZOOM = 11;
export const AREA_MAP_DEFAULT_HEIGHT_PX = 420;
export const AREA_MAP_FIT_PADDING = 40;
export const AREA_MAP_FIT_MAX_ZOOM = 14;
/** The map re-measures itself this long after creation (its panel has just been shown). */
export const AREA_MAP_RESIZE_DELAY_MS = 80;

/** Area being edited: orange like the fare-engine draft zone. */
export const AREA_DRAFT_POLYGON_STYLE: MapShapeStyle = { color: '#f97316', weight: 2, dashArray: '6 6', fillColor: '#f97316', fillOpacity: 0.12 };
export const AREA_DRAFT_POINT_STYLE: MapMarkerStyle = { radius: 4, color: '#fff', weight: 2, fillColor: '#f97316', fillOpacity: 1 };
/** Other areas shown for context. */
export const AREA_OTHER_POLYGON_STYLE: MapShapeStyle = { color: '#64748b', weight: 1, fillColor: '#94a3b8', fillOpacity: 0.08 };
/** A live service area. */
export const AREA_LIVE_POLYGON_STYLE: MapShapeStyle = { color: '#0B6E4F', weight: 2, fillColor: '#0B6E4F', fillOpacity: 0.12 };
/** Fallback circle (centre + radius). */
export const AREA_CIRCLE_STYLE: MapShapeStyle = { color: '#2563eb', weight: 2, dashArray: '4 6', fillColor: '#2563eb', fillOpacity: 0.06 };
export const AREA_CENTER_MARKER_STYLE: MapMarkerStyle = { radius: 6, color: '#fff', weight: 2, fillColor: '#2563eb', fillOpacity: 1 };
/** A point the user picked (serviceability pickup / drop). */
export const AREA_PICKUP_MARKER_STYLE: MapMarkerStyle = { radius: 7, color: '#fff', weight: 2, fillColor: '#16a34a', fillOpacity: 1 };
export const AREA_DROP_MARKER_STYLE: MapMarkerStyle = { radius: 7, color: '#fff', weight: 2, fillColor: '#dc2626', fillOpacity: 1 };
